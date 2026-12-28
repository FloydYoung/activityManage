-- 停写备份后使用 mysql 批处理，禁止 --force。部分迁移禁止重放，按 baseline.json 恢复 v40。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SELECT COUNT(*) INTO @old41 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('sys_user_role','sys_user_organization_role','custom_role_assignment');
SET @upgrade=(@old41=3);
SET @sql41=IF((@@foreign_key_checks=1 AND @@collation_database='utf8mb4_0900_ai_ci' AND @old41 IN (0,3) AND @upgrade<>EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='role_assignment')),'SELECT 1','ABORT__INVALID_V41_STATE');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'SELECT NOT (EXISTS(SELECT 1 FROM sys_user_role g LEFT JOIN builtin_global_role d ON d.id=g.role_id WHERE d.id IS NULL)
   OR EXISTS(SELECT 1 FROM sys_user_organization_role g LEFT JOIN builtin_org_role d ON d.id=g.role_id
       LEFT JOIN sys_user_organization m USING(user_id,organization_id) WHERE m.id IS NULL OR d.id IS NULL)
   OR EXISTS(SELECT 1 FROM custom_role_assignment g LEFT JOIN role_directory d ON d.id=g.directory_id AND d.base_id IS NULL
     LEFT JOIN sys_user_organization m ON m.id=g.membership_id WHERE d.id IS NULL OR (d.scope=''GLOBAL'')<>(g.organization_id IS NULL)
     OR (m.id IS NOT NULL AND (m.user_id<>g.user_id OR m.organization_id<>g.organization_id)))
   OR EXISTS(SELECT 1 FROM custom_role_assignment a JOIN custom_role_assignment b ON a.id<b.id
      AND a.directory_id=b.directory_id AND a.user_id=b.user_id AND a.org_key=b.org_key
      WHERE a.revoked_at IS NULL AND b.revoked_at IS NULL AND (a.ends_at IS NULL OR b.starts_at<a.ends_at)
      AND (b.ends_at IS NULL OR a.starts_at<b.ends_at))
   OR EXISTS(SELECT 1 FROM information_schema.key_column_usage WHERE referenced_table_schema=DATABASE()
      AND referenced_table_name IN (''sys_user_role'',''sys_user_organization_role'',''custom_role_assignment'')
      AND constraint_name<>''custom_role_assignment_history_ibfk_1'')) INTO @valid41','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF((NOT @upgrade OR @valid41),'SELECT 1','ABORT__INVALID_V41_STATE');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'ALTER TABLE role_directory ADD COLUMN assignment_kind VARCHAR(16) GENERATED ALWAYS AS
 (IF(base_id IS NULL,IF(scope=''GLOBAL'',''CUSTOM_GLOBAL'',''CUSTOM_ORG''),IF(scope=''GLOBAL'',''GLOBAL'',''ORG''))) STORED, ADD UNIQUE KEY uq_directory_kind(id,assignment_kind)','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'ALTER TABLE sys_user_organization ADD UNIQUE KEY uq_membership_identity(id,user_id,organization_id)','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'CREATE TABLE role_assignment (
 id BIGINT NOT NULL AUTO_INCREMENT,
 user_id BIGINT NOT NULL,
 directory_id BIGINT NOT NULL,
 kind VARCHAR(16) NOT NULL COMMENT ''与目录生成列组成外键，防止跨作用域或自定义身份混用'',
 organization_id BIGINT NULL,
 membership_id BIGINT NULL COMMENT ''归属原始标识，重新加入不得继承旧自定义授权'',
 legacy_org_id BIGINT NULL COMMENT ''仅迁移前组织授权接口编号，自定义授权沿用原主键'',
 data_scope ENUM(''SELF'',''CURRENT_ORGANIZATION'',''ORGANIZATION_AND_DESCENDANTS'') NULL,
 starts_at DATETIME NULL,
 ends_at DATETIME NULL,
 enabled INT NOT NULL DEFAULT 1,
 revoked_at DATETIME NULL,
 remark VARCHAR(200) NOT NULL DEFAULT '''',
 operator_id BIGINT NULL,
 created_at DATETIME NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 version INT NOT NULL DEFAULT 1,
 org_key BIGINT GENERATED ALWAYS AS (IFNULL(organization_id,0)) STORED,
 live_start DATETIME GENERATED ALWAYS AS (IF(revoked_at IS NULL,IFNULL(starts_at,''1000-01-01 00:00:00''),NULL)) STORED,
 bound_member BIGINT GENERATED ALWAYS AS (IF(kind=''ORG'',membership_id,NULL)) STORED,
 required_status TINYINT GENERATED ALWAYS AS (IF(kind=''ORG'' AND enabled=1,1,NULL)) STORED,
 PRIMARY KEY(id),
 UNIQUE KEY uq_legacy_org(legacy_org_id),
 UNIQUE KEY uq_assignment_start(directory_id,user_id,org_key,live_start),
 KEY idx_assignment_user(user_id,kind,organization_id,revoked_at,ends_at),
 KEY idx_assignment_org(organization_id,directory_id,enabled,ends_at),
 CONSTRAINT fk_ra_role FOREIGN KEY(directory_id,kind) REFERENCES role_directory(id,assignment_kind),
 CONSTRAINT fk_ra_user FOREIGN KEY(user_id) REFERENCES sys_user(id),
 CONSTRAINT fk_ra_org FOREIGN KEY(organization_id) REFERENCES organization(id),
 CONSTRAINT fk_ra_actor FOREIGN KEY(operator_id) REFERENCES sys_user(id),
 CONSTRAINT fk_ra_member FOREIGN KEY(bound_member,user_id,organization_id) REFERENCES sys_user_organization(id,user_id,organization_id),
 CONSTRAINT fk_ra_active FOREIGN KEY(user_id,organization_id,required_status) REFERENCES sys_user_organization(user_id,organization_id,status),
 CONSTRAINT ck_ra_period CHECK (ends_at IS NULL OR starts_at IS NULL OR starts_at<ends_at),
 CONSTRAINT ck_ra_status CHECK (enabled IN (0,1) AND version>0 AND (legacy_org_id IS NULL OR kind=''ORG'')),
 CONSTRAINT ck_ra_scope CHECK (
   (kind IN (''GLOBAL'',''CUSTOM_GLOBAL'') AND organization_id IS NULL AND membership_id IS NULL AND data_scope IS NULL)
   OR (kind IN (''ORG'',''CUSTOM_ORG'') AND organization_id IS NOT NULL AND membership_id IS NOT NULL AND
      ((kind=''ORG'' AND data_scope IS NULL) OR (kind=''CUSTOM_ORG'' AND data_scope IS NOT NULL)))),
 CONSTRAINT ck_ra_kind CHECK (
   (kind IN (''CUSTOM_GLOBAL'',''CUSTOM_ORG'') AND starts_at IS NOT NULL AND operator_id IS NOT NULL) OR
   (kind IN (''GLOBAL'',''ORG'') AND starts_at IS NULL AND revoked_at IS NULL AND (kind=''ORG'' OR (enabled=1 AND ends_at IS NULL))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @next_id=(SELECT MAX(AUTO_INCREMENT) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('sys_user_organization_role','custom_role_assignment'));
SET @sql41=IF(@upgrade,CONCAT('ALTER TABLE role_assignment AUTO_INCREMENT=',IFNULL(@next_id,1)),'DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
START TRANSACTION;
SET @sql41=IF(@upgrade,'INSERT INTO role_assignment(id,kind,directory_id,user_id,organization_id,membership_id,data_scope,starts_at,ends_at,
    enabled,revoked_at,remark,operator_id,created_at,updated_at,version)
  SELECT id,IF(organization_id IS NULL,''CUSTOM_GLOBAL'',''CUSTOM_ORG''),directory_id,user_id,organization_id,membership_id,
    data_scope,starts_at,ends_at,enabled,revoked_at,remark,operator_id,created_at,updated_at,version FROM custom_role_assignment','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'INSERT INTO role_assignment(kind,user_id,directory_id,organization_id,membership_id,legacy_org_id,enabled,ends_at,created_at,updated_at)
  SELECT ''ORG'',g.user_id,g.role_id,g.organization_id,m.id,g.id,g.status,g.expires_at,g.create_time,g.update_time
   FROM sys_user_organization_role g JOIN sys_user_organization m USING(user_id,organization_id) ORDER BY g.id','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'INSERT INTO role_assignment(kind,user_id,directory_id,created_at,updated_at)
  SELECT ''GLOBAL'',user_id,role_id,NULL,NULL FROM sys_user_role ORDER BY user_id,role_id','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
COMMIT;
SET @sql41=IF(@upgrade,'ALTER TABLE custom_role_assignment_history DROP FOREIGN KEY custom_role_assignment_history_ibfk_1,
    ADD CONSTRAINT fk_history_assignment FOREIGN KEY(assignment_id) REFERENCES role_assignment(id)','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
CREATE OR REPLACE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW global_builtin_assignment AS
 SELECT user_id,directory_id role_id FROM role_assignment WHERE kind='GLOBAL';

CREATE OR REPLACE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW org_builtin_assignment AS
 SELECT COALESCE(legacy_org_id,id) id,user_id,organization_id,directory_id role_id,
   enabled status,created_at create_time,updated_at update_time,ends_at expires_at
 FROM role_assignment WHERE kind='ORG';

CREATE OR REPLACE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW custom_assignment AS
 SELECT id,directory_id,user_id,organization_id,membership_id,data_scope,starts_at,ends_at,enabled,
   revoked_at,remark,operator_id,created_at,updated_at,version,org_key,live_start
 FROM role_assignment WHERE kind IN ('CUSTOM_GLOBAL','CUSTOM_ORG');

CREATE OR REPLACE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `approval_staff` AS
select `m`.`organization_id` AS `organization_id`,`m`.`user_id` AS `user_id`,coalesce(nullif(`u`.`real_name`,''),`u`.`username`) AS `displayName`,`p`.`expires` AS `expires`,coalesce(`p`.`special`,0) AS `special`,(case when ((`u`.`status` <> 1) or (`m`.`status` <> 1) or (`g`.`status` <> 1) or (`o`.`status` <> 1)) then '人员或授权停用' when exists(select 1 from (`global_builtin_assignment` `ur`
 join `builtin_global_role` `sr` on((`sr`.`id` = `ur`.`role_id`)))
 where ((`ur`.`user_id` = `u`.`id`) and (`sr`.`role_code` = 'STUDENT'))) then '学生身份' when (`p`.`enabled` = 0) then '已撤销' when ((`g`.`expires_at` <= now()) or (`p`.`expires` <= now())) then '授权过期' else '有效' end) AS `validity` from (((((`sys_user_organization` `m`
 join `sys_user` `u` on((`u`.`id` = `m`.`user_id`)))
 join `organization` `o` on((`o`.`id` = `m`.`organization_id`)))
 join `org_builtin_assignment` `g` on(((`g`.`organization_id` = `o`.`id`) and (`g`.`user_id` = `u`.`id`))))
 join `builtin_org_role` `r` on(((`r`.`id` = `g`.`role_id`) and (`r`.`role_code` = 'ADMIN'))))
 left
 join `approval_person` `p` on(((`p`.`organization_id` = `o`.`id`) and (`p`.`user_id` = `u`.`id`))));

CREATE OR REPLACE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `custom_role_status` AS
select `g`.`id` AS `id`,`g`.`directory_id` AS `directory_id`,`g`.`user_id` AS `user_id`,`g`.`organization_id` AS `organization_id`,`g`.`data_scope` AS `data_scope`,`g`.`starts_at` AS `starts_at`,`g`.`ends_at` AS `ends_at`,`g`.`enabled` AS `enabled`,`g`.`revoked_at` AS `revoked_at`,`g`.`remark` AS `remark`,`g`.`operator_id` AS `operator_id`,`g`.`created_at` AS `created_at`,`g`.`updated_at` AS `updated_at`,`g`.`version` AS `version`,(case when (`g`.`revoked_at` is not null) then 'REVOKED' when (`g`.`ends_at` <= now()) then 'EXPIRED' when ((`g`.`enabled` <> 1) or (`d`.`enabled` <> 1) or (`d`.`deleted` <> 0) or (`u`.`status` <> 1) or exists(select 1 from `student` `s`
 where (`s`.`user_id` = `u`.`id`)) or exists(select 1 from (`global_builtin_assignment` `ur`
 join `builtin_global_role` `r` on((`r`.`id` = `ur`.`role_id`)))
 where ((`ur`.`user_id` = `u`.`id`) and (`r`.`role_code` = 'STUDENT'))) or ((`d`.`scope` = 'GLOBAL') and (`g`.`organization_id` is not null)) or ((`d`.`scope` = 'ORGANIZATION') and ((`m`.`id` is null) or (`o`.`status` <> 1) or (find_in_set(convert(`o`.`org_type` using utf8mb4),`d`.`types`) = 0) or ((`g`.`data_scope` = 'ORGANIZATION_AND_DESCENDANTS') and ((`o`.`org_type` not in ('SCHOOL','COLLEGE')) or (`d`.`max_data_scope` <> 'ORGANIZATION_AND_DESCENDANTS'))) or ((`g`.`data_scope` = 'CURRENT_ORGANIZATION') and (`d`.`max_data_scope` = 'SELF'))))) then 'DISABLED' when (`g`.`starts_at` > now()) then 'PENDING' when (`g`.`ends_at` <= (now() + interval 7 day)) then 'EXPIRING' else 'ACTIVE' end) AS `grant_status` from ((((`custom_assignment` `g`
 join `role_directory` `d` on(((`d`.`id` = `g`.`directory_id`) and (`d`.`base_id` is null))))
 join `sys_user` `u` on((`u`.`id` = `g`.`user_id`)))
 left
 join `organization` `o` on((`o`.`id` = `g`.`organization_id`)))
 left
 join `sys_user_organization` `m` on(((`m`.`id` = `g`.`membership_id`) and (`m`.`user_id` = `u`.`id`) and (`m`.`organization_id` = `g`.`organization_id`) and (`m`.`status` = 1))));

SET @sql41=IF(@upgrade,'SELECT NOT ((SELECT COUNT(*) FROM role_assignment)<>((SELECT COUNT(*) FROM sys_user_role)+(SELECT COUNT(*) FROM sys_user_organization_role)+(SELECT COUNT(*) FROM custom_role_assignment))
    OR EXISTS(SELECT 1 FROM sys_user_role a LEFT JOIN global_builtin_assignment b USING(user_id,role_id) WHERE b.user_id IS NULL)
    OR EXISTS(SELECT 1 FROM sys_user_organization_role a LEFT JOIN org_builtin_assignment b USING(id,user_id,role_id,organization_id,status,create_time,update_time)
              WHERE b.id IS NULL OR NOT(a.expires_at<=>b.expires_at))
    OR EXISTS(SELECT 1 FROM custom_role_assignment a LEFT JOIN custom_assignment b USING(id,user_id,directory_id,operator_id,created_at,updated_at,enabled,version,starts_at)
      WHERE b.id IS NULL OR NOT((a.organization_id,a.membership_id,a.data_scope,a.ends_at,a.revoked_at,BINARY a.remark)
       <=>(b.organization_id,b.membership_id,b.data_scope,b.ends_at,b.revoked_at,BINARY b.remark)))
    OR EXISTS(SELECT 1 FROM information_schema.view_table_usage WHERE table_schema=DATABASE()
      AND table_name IN (''sys_user_role'',''sys_user_organization_role'',''custom_role_assignment''))) INTO @valid41','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF((NOT @upgrade OR @valid41),'SELECT 1','ABORT__INVALID_V41_STATE');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
SET @sql41=IF(@upgrade,'DROP TABLE sys_user_role,sys_user_organization_role,custom_role_assignment','DO 0');
PREPARE stmt41 FROM @sql41;
EXECUTE stmt41;
DEALLOCATE PREPARE stmt41;
