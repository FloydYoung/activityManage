-- v39 -> v40。停写、完整备份、恢复库演练后，用 mysql 批处理运行，禁止 --force。
-- 中断标志：v40_role_switch 过程残留或三条旧外键仅部分存在时禁止重放。
-- DDL 不可回滚。将最后一份备份导入独立空库，核对授权及历史后以旧版本切换至恢复库。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
DELIMITER $$
CREATE PROCEDURE v40_role_switch(IN finish_phase BOOLEAN)
SQL SECURITY INVOKER
BEGIN
 DECLARE old_exists INT;
 DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;
 SELECT COUNT(*) INTO old_exists FROM information_schema.tables
 WHERE table_schema=DATABASE() AND table_name='sys_role' AND table_type='BASE TABLE';
 IF @@foreign_key_checks<>1 OR @@collation_database<>'utf8mb4_0900_ai_ci' THEN
   SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Expected v39 with foreign keys enabled';
 END IF;
 IF old_exists AND NOT finish_phase THEN
   IF (SELECT COUNT(*) FROM information_schema.key_column_usage WHERE referenced_table_schema=DATABASE()
       AND referenced_table_name='sys_role')<>3
      OR (SELECT COUNT(*) FROM information_schema.key_column_usage WHERE table_schema=DATABASE()
       AND referenced_table_name='sys_role' AND constraint_name IN ('role_directory_ibfk_1','fk_ur_role','fk_uor_role'))<>3
      OR (SELECT COUNT(*) FROM sys_role)<>5
      OR EXISTS(SELECT 1 FROM sys_role WHERE id<=0 OR role_code NOT IN ('ADMIN','STUDENT','ACTIVITY_OWNER','FINANCE_APPROVER','FINANCE_MANAGER'))
      OR EXISTS(SELECT 1 FROM role_directory WHERE id<=0)
      OR EXISTS(SELECT 1 FROM role_directory d JOIN sys_role r ON r.id=d.base_id
          WHERE BINARY d.code<>BINARY r.role_code OR d.enabled<>1 OR d.deleted<>0)
      OR EXISTS(SELECT 1 FROM role_directory WHERE scope='ORGANIZATION' AND (code='ACTIVITY_OWNER' OR name='负责人组织范围'))
      OR (SELECT COUNT(*) FROM role_directory WHERE base_id IS NOT NULL AND
         ((scope='GLOBAL' AND code IN ('ADMIN','STUDENT','ACTIVITY_OWNER')) OR
          (scope='ORGANIZATION' AND code IN ('ADMIN','FINANCE_APPROVER','FINANCE_MANAGER'))))<>6
      OR (SELECT COUNT(*) FROM role_directory WHERE base_id IS NOT NULL)<>6 THEN
     SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Invalid v39 mapping or interrupted migration';
   END IF;
   START TRANSACTION;
   INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
   SELECT 'ORGANIZATION',id,role_code,'负责人组织范围','仅限定活动负责人工作组织，不授予全局身份或新工作空间',
          'SCHOOL,COLLEGE,DEPARTMENT,FUNCTIONAL_DEPARTMENT',NOW()
   FROM sys_role WHERE role_code='ACTIVITY_OWNER';
   IF EXISTS(SELECT 1 FROM (SELECT role_id rid FROM sys_user_role UNION SELECT role_id FROM global_role_history) x
      LEFT JOIN role_directory d ON d.scope='GLOBAL' AND d.base_id=x.rid WHERE d.id IS NULL)
      OR EXISTS(SELECT 1 FROM (SELECT role_id rid FROM sys_user_organization_role UNION SELECT old_role FROM organization_role_history
           UNION SELECT new_role FROM organization_role_history) x LEFT JOIN role_directory d ON d.scope='ORGANIZATION' AND d.base_id=x.rid
           WHERE x.rid IS NOT NULL AND d.id IS NULL) THEN
     SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Unmapped grant or history';
   END IF;
   COMMIT;
   ALTER TABLE role_directory DROP FOREIGN KEY role_directory_ibfk_1;
   ALTER TABLE sys_user_role DROP FOREIGN KEY fk_ur_role;
   ALTER TABLE sys_user_organization_role DROP FOREIGN KEY fk_uor_role;
   -- 旧编号与新主键存在交叉，负值仅在事务内部作为临时命名空间。
   START TRANSACTION;
   UPDATE sys_user_role g JOIN role_directory d ON d.scope='GLOBAL' AND d.base_id=g.role_id SET g.role_id=-d.id;
   UPDATE sys_user_organization_role g JOIN role_directory d ON d.scope='ORGANIZATION' AND d.base_id=g.role_id
     SET g.role_id=-d.id,g.update_time=g.update_time;
   IF EXISTS(SELECT 1 FROM sys_user_role WHERE role_id>=0) OR EXISTS(SELECT 1 FROM sys_user_organization_role WHERE role_id>=0) THEN
     SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Incomplete mapping';
   END IF;
   UPDATE sys_user_role SET role_id=-role_id WHERE role_id<0;
   UPDATE sys_user_organization_role SET role_id=-role_id,update_time=update_time WHERE role_id<0;
   COMMIT;
   ALTER TABLE sys_user_role ADD CONSTRAINT fk_ur_directory FOREIGN KEY(role_id) REFERENCES role_directory(id);
   ALTER TABLE sys_user_organization_role ADD CONSTRAINT fk_uor_directory FOREIGN KEY(role_id) REFERENCES role_directory(id) ON DELETE RESTRICT;
 END IF;
 IF (SELECT COUNT(*) FROM information_schema.key_column_usage WHERE table_schema=DATABASE() AND referenced_table_name='role_directory'
       AND constraint_name IN ('fk_ur_directory','fk_uor_directory'))<>2
    OR EXISTS(SELECT 1 FROM sys_user_role g LEFT JOIN role_directory d ON d.scope='GLOBAL' AND d.id=g.role_id WHERE d.base_id IS NULL)
    OR EXISTS(SELECT 1 FROM sys_user_organization_role g LEFT JOIN role_directory d ON d.scope='ORGANIZATION' AND d.id=g.role_id WHERE d.base_id IS NULL) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Directory reference validation failed';
 END IF;
 IF finish_phase AND old_exists THEN
   IF EXISTS(SELECT 1 FROM information_schema.view_table_usage WHERE table_schema=DATABASE() AND table_name='sys_role')
      OR EXISTS(SELECT 1 FROM information_schema.key_column_usage WHERE referenced_table_schema=DATABASE() AND referenced_table_name='sys_role')
      OR EXISTS(SELECT 1 FROM sys_role r WHERE NOT EXISTS(SELECT 1 FROM role_directory d WHERE d.base_id=r.id AND BINARY d.code=BINARY r.role_code)) THEN
     SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='Residual dependency or missing definition';
   END IF;
   DROP TABLE sys_role;
 END IF;
END$$
DELIMITER ;
CALL v40_role_switch(FALSE);
-- 仅投影有效内置角色。id 为目录主键，base_id 仅供旧 API 和历史记录使用。
CREATE OR REPLACE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW builtin_global_role AS
SELECT id,base_id,code role_code,name role_name,description FROM role_directory
WHERE scope='GLOBAL' AND base_id IS NOT NULL AND enabled=1 AND deleted=0
AND code IN ('ADMIN','STUDENT','ACTIVITY_OWNER');

CREATE OR REPLACE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW builtin_org_role AS
SELECT id,base_id,code role_code,name role_name,description FROM role_directory
WHERE scope='ORGANIZATION' AND base_id IS NOT NULL AND enabled=1 AND deleted=0
AND code IN ('ADMIN','ACTIVITY_OWNER','FINANCE_APPROVER','FINANCE_MANAGER');

CREATE OR REPLACE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `approval_staff` AS
select `m`.`organization_id` AS `organization_id`,`m`.`user_id` AS `user_id`,coalesce(nullif(`u`.`real_name`,''),`u`.`username`) AS `displayName`,`p`.`expires` AS `expires`,coalesce(`p`.`special`,0) AS `special`,(case when ((`u`.`status` <> 1) or (`m`.`status` <> 1) or (`g`.`status` <> 1) or (`o`.`status` <> 1)) then '人员或授权停用' when exists(select 1 from (`sys_user_role` `ur`
 join `builtin_global_role` `sr` on((`sr`.`id` = `ur`.`role_id`)))
 where ((`ur`.`user_id` = `u`.`id`) and (`sr`.`role_code` = 'STUDENT'))) then '学生身份' when (`p`.`enabled` = 0) then '已撤销' when ((`g`.`expires_at` <= now()) or (`p`.`expires` <= now())) then '授权过期' else '有效' end) AS `validity` from (((((`sys_user_organization` `m`
 join `sys_user` `u` on((`u`.`id` = `m`.`user_id`)))
 join `organization` `o` on((`o`.`id` = `m`.`organization_id`)))
 join `sys_user_organization_role` `g` on(((`g`.`organization_id` = `o`.`id`) and (`g`.`user_id` = `u`.`id`))))
 join `builtin_org_role` `r` on(((`r`.`id` = `g`.`role_id`) and (`r`.`role_code` = 'ADMIN'))))
 left
 join `approval_person` `p` on(((`p`.`organization_id` = `o`.`id`) and (`p`.`user_id` = `u`.`id`))));

CREATE OR REPLACE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `custom_role_status` AS
select `g`.`id` AS `id`,`g`.`directory_id` AS `directory_id`,`g`.`user_id` AS `user_id`,`g`.`organization_id` AS `organization_id`,`g`.`data_scope` AS `data_scope`,`g`.`starts_at` AS `starts_at`,`g`.`ends_at` AS `ends_at`,`g`.`enabled` AS `enabled`,`g`.`revoked_at` AS `revoked_at`,`g`.`remark` AS `remark`,`g`.`operator_id` AS `operator_id`,`g`.`created_at` AS `created_at`,`g`.`updated_at` AS `updated_at`,`g`.`version` AS `version`,(case when (`g`.`revoked_at` is not null) then 'REVOKED' when (`g`.`ends_at` <= now()) then 'EXPIRED' when ((`g`.`enabled` <> 1) or (`d`.`enabled` <> 1) or (`d`.`deleted` <> 0) or (`u`.`status` <> 1) or exists(select 1 from `student` `s`
 where (`s`.`user_id` = `u`.`id`)) or exists(select 1 from (`sys_user_role` `ur`
 join `builtin_global_role` `r` on((`r`.`id` = `ur`.`role_id`)))
 where ((`ur`.`user_id` = `u`.`id`) and (`r`.`role_code` = 'STUDENT'))) or ((`d`.`scope` = 'GLOBAL') and (`g`.`organization_id` is not null)) or ((`d`.`scope` = 'ORGANIZATION') and ((`m`.`id` is null) or (`o`.`status` <> 1) or (find_in_set(convert(`o`.`org_type` using utf8mb4),`d`.`types`) = 0) or ((`g`.`data_scope` = 'ORGANIZATION_AND_DESCENDANTS') and ((`o`.`org_type` not in ('SCHOOL','COLLEGE')) or (`d`.`max_data_scope` <> 'ORGANIZATION_AND_DESCENDANTS'))) or ((`g`.`data_scope` = 'CURRENT_ORGANIZATION') and (`d`.`max_data_scope` = 'SELF'))))) then 'DISABLED' when (`g`.`starts_at` > now()) then 'PENDING' when (`g`.`ends_at` <= (now() + interval 7 day)) then 'EXPIRING' else 'ACTIVE' end) AS `grant_status` from ((((`custom_role_assignment` `g`
 join `role_directory` `d` on(((`d`.`id` = `g`.`directory_id`) and (`d`.`base_id` is null))))
 join `sys_user` `u` on((`u`.`id` = `g`.`user_id`)))
 left
 join `organization` `o` on((`o`.`id` = `g`.`organization_id`)))
 left
 join `sys_user_organization` `m` on(((`m`.`id` = `g`.`membership_id`) and (`m`.`user_id` = `u`.`id`) and (`m`.`organization_id` = `g`.`organization_id`) and (`m`.`status` = 1))));

CREATE OR REPLACE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `special_grant_active` AS
select `g`.`id` AS `id`,`g`.`issuer_org` AS `issuer_org`,`g`.`recipient_org` AS `recipient_org`,`g`.`kind` AS `kind`,`g`.`activity_id` AS `activity_id`,`g`.`approval_node` AS `approval_node`,`g`.`acceptance_record` AS `acceptance_record`,`g`.`starts` AS `starts`,`g`.`ends` AS `ends`,`g`.`reason` AS `reason`,`g`.`issued_by` AS `issued_by`,`g`.`created` AS `created`,`g`.`revoked` AS `revoked`,`g`.`revoked_by` AS `revoked_by`,`g`.`reminded` AS `reminded` from ((`special_grant` `g`
 join `organization` `src` on(((`src`.`id` = `g`.`issuer_org`) and (`src`.`status` = 1))))
 join `organization` `dst` on(((`dst`.`id` = `g`.`recipient_org`) and (`dst`.`status` = 1))))
 where ((`g`.`revoked` is null) and (now() >= `g`.`starts`) and (now() < `g`.`ends`) and (exists(select 1 from ((`activity_approval_node` `n`
 join `activity_approval_instance` `i` on((`i`.`id` = `n`.`instance_id`)))
 join `activity_application` `p` on(((`p`.`id` = `i`.`application_id`) and (`p`.`revision` = `i`.`application_version`))))
 where ((`n`.`id` = `g`.`approval_node`) and (`n`.`organization_id` = `g`.`issuer_org`) and (`n`.`node_sequence` = `i`.`current_step`) and (`n`.`node_status` = 'PENDING') and (`i`.`approval_status` = 'PENDING_APPROVAL') and (`p`.`application_status` = 'PENDING_APPROVAL'))) or exists(select 1 from ((`activity` `a`
 join `activity_organization` `h` on(((`h`.`activity_id` = `a`.`id`) and (`h`.`organization_role` = 'HOST'))))
 join `organization` `host` on(((`host`.`id` = `h`.`organization_id`) and (`host`.`status` = 1))))
 where ((`a`.`id` = `g`.`activity_id`) and (`a`.`status` in (2,3,4)) and (((`g`.`acceptance_record` is not null) and exists(select 1 from `activity_execution_record` `e`
 where ((`e`.`id` = `g`.`acceptance_record`) and (`e`.`activity_id` = `a`.`id`) and (`e`.`stage` = 'PENDING') and (`e`.`reviewer_org` = `g`.`issuer_org`) and exists(select 1 from `activity_execution_record` `newer`
 where ((`newer`.`activity_id` = `a`.`id`) and (`newer`.`revision` > `e`.`revision`))) is false))) or ((`g`.`acceptance_record` is null) and (`h`.`organization_id` = `g`.`issuer_org`) and ((`g`.`kind` <> 'ACTIVITY_COLLABORATE') or exists(select 1 from `activity_organization` `l`
 where ((`l`.`activity_id` = `a`.`id`) and (`l`.`organization_role` = 'UNDERTAKING') and (`l`.`organization_id` = `g`.`recipient_org`))))))))));

CALL v40_role_switch(TRUE);
DROP PROCEDURE v40_role_switch;
