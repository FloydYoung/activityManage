-- 仅通过 python db/migration_v45.py 库名 --apply 执行，必须先核验 v44 备份并停写。
CREATE TABLE workflow_rule (
 id bigint NOT NULL AUTO_INCREMENT COMMENT '域内规则编号，保留原始引用',
 domain varchar(10) NOT NULL COMMENT '行政或财务规则域',
 definition json NOT NULL COMMENT '唯一规则定义，含有序步骤及额外组织',
 rule_name varchar(100) AS (definition->>'$.name') VIRTUAL COMMENT '名称',
 organization_type varchar(32) AS (definition->>'$.type') VIRTUAL COMMENT '主办组织类型',
 organization_id bigint AS (nullif(definition->>'$.organizationId','null')) STORED COMMENT '指定主办组织',
 activity_type_id bigint AS (nullif(definition->>'$.activityTypeId','null')) STORED COMMENT '活动类别',
 min_budget decimal(18,2) AS (definition->>'$.min') VIRTUAL COMMENT '金额下界含',
 max_budget decimal(18,2) AS (nullif(definition->>'$.max','null')) VIRTUAL COMMENT '金额上界不含',
 enabled tinyint AS (definition->>'$.enabled'='true') VIRTUAL COMMENT '启用',
 sort_order int AS (definition->>'$.priority') VIRTUAL COMMENT '优先级',
 revision int NOT NULL DEFAULT 1 COMMENT '规则修订号，从迁移时起计',
 create_time datetime DEFAULT NULL COMMENT '原创建时间，未记录为空',
 update_time datetime DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
 PRIMARY KEY(id,domain),
 KEY ix_match(domain,enabled,organization_type,sort_order,activity_type_id,min_budget),
 FOREIGN KEY(organization_id) REFERENCES organization(id),
 FOREIGN KEY(activity_type_id) REFERENCES activity_type(id),
 CHECK(domain IN ('ADMIN','FINANCE') AND min_budget IS NOT NULL AND min_budget>=0 AND (max_budget IS NULL OR max_budget>min_budget)),
 CHECK(json_type(definition->'$.steps')='ARRAY' AND json_length(definition->'$.steps')>0 AND json_contains_path(definition,'all','$.steps','$.enabled','$.priority','$.type','$.name'))
) ENGINE=InnoDB COMMENT='统一审批规则，匹配列从定义单向派生';

CREATE TABLE workflow_fund_detail (
 fund_id bigint NOT NULL COMMENT '经费申请',
 version int NOT NULL COMMENT '经费版本，拨付引用',
 kind varchar(12) NOT NULL COMMENT '初始、追加或调减',
 before_amount decimal(18,2) NOT NULL COMMENT '调整前',
 change_amount decimal(18,2) NOT NULL COMMENT '变动额',
 target_amount decimal(18,2) NOT NULL COMMENT '申请目标',
 decision_amount decimal(18,2) NOT NULL COMMENT '当前核定结果',
 form_snapshot json NOT NULL COMMENT '申请材料快照',
 source_revision int NOT NULL COMMENT '来源立项版本',
 file_id bigint COMMENT '说明附件',
 PRIMARY KEY(fund_id,version),
 UNIQUE KEY uk_detail_type(fund_id,version,kind),
 FOREIGN KEY(fund_id) REFERENCES activity_fund_application(id),
 FOREIGN KEY(file_id) REFERENCES sys_file(id),
 CHECK(kind IN ('INITIAL','INCREASE','DECREASE'))
) ENGINE=InnoDB COMMENT='财务审批专属预算版本';

ALTER TABLE activity_expense ADD UNIQUE KEY uk_expense_type(id,kind);

CREATE TABLE workflow_instance (
 id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '流程主键',
 legacy_id bigint COMMENT '原行政或财务实例编号，费用取原单据编号',
 kind varchar(12) NOT NULL COMMENT '行政、初始、调增、调减、采购、报销',
 domain varchar(10) AS (if(kind='ADMIN','ADMIN','FINANCE')) STORED COMMENT '规则域',
 submitter_id bigint NOT NULL COMMENT '申请人',
 host_id bigint NOT NULL COMMENT '主办组织',
 application_id bigint COMMENT '行政立项',
 application_version int COMMENT '行政审批对应立项版本',
 fund_id bigint COMMENT '财务版本归属',
 version int COMMENT '财务版本',
 doc bigint COMMENT '采购或报销单',
 doc_kind enum('PURCHASE','CLAIM','INVOICE','CLOSE') AS (if(doc is null,null,kind)) STORED COMMENT '单据外键类型约束',
 rule_id bigint COMMENT '历史费用单据未记录规则时为空',
 rule_snapshot json COMMENT '提交时的原始规则快照',
 allow_withdraw tinyint NOT NULL DEFAULT 0 COMMENT '撤回策略',
 allow_global tinyint NOT NULL DEFAULT 0 COMMENT '行政例外',
 current_step int COMMENT '当前步骤',
 stage varchar(32) NOT NULL COMMENT '审批状态',
 submit_time datetime DEFAULT CURRENT_TIMESTAMP COMMENT '发起时间',
 finish_time datetime COMMENT '完成时间',
 revision int NOT NULL DEFAULT 1 COMMENT '并发版本',
 UNIQUE KEY uk_lane(id,kind),
 UNIQUE KEY uk_origin(kind,legacy_id),
 UNIQUE KEY uk_project(application_id,application_version),
 UNIQUE KEY uk_open_project(((case when stage='PENDING_APPROVAL' then application_id else null end))),
 UNIQUE KEY uk_finance(fund_id,version,kind),
 UNIQUE KEY uk_doc(doc,doc_kind),
 FOREIGN KEY(application_id,application_version) REFERENCES activity_application_history(application_id,revision),
 FOREIGN KEY(fund_id,version,kind) REFERENCES workflow_fund_detail(fund_id,version,kind),
 FOREIGN KEY(doc,doc_kind) REFERENCES activity_expense(id,kind),
 FOREIGN KEY(rule_id,domain) REFERENCES workflow_rule(id,domain),
 FOREIGN KEY(submitter_id) REFERENCES sys_user(id),
 FOREIGN KEY(host_id) REFERENCES organization(id),
 CHECK((application_id IS NOT NULL)+(fund_id IS NOT NULL)+(doc IS NOT NULL)=1
  AND (application_id IS NULL)=(application_version IS NULL) AND (fund_id IS NULL)=(version IS NULL)
  AND ((kind='ADMIN' AND application_id IS NOT NULL) OR (kind IN ('INITIAL','INCREASE','DECREASE') AND fund_id IS NOT NULL) OR (kind IN ('PURCHASE','CLAIM') AND doc IS NOT NULL))
  AND (kind='ADMIN' OR (allow_global=0 AND allow_withdraw=0))),
 CHECK(stage IN ('PENDING_APPROVAL','PENDING','APPROVED','REJECTED','RETURNED','WITHDRAWN'))
) ENGINE=InnoDB COMMENT='统一审批实例，三类业务外键互斥';

CREATE TABLE workflow_node (
 id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '统一节点编号',
 instance_id bigint NOT NULL COMMENT '流程实例',
 kind varchar(12) NOT NULL COMMENT '实例业务类型',
 legacy_id bigint COMMENT '原节点或单据步骤编号',
 organization_id bigint NOT NULL COMMENT '办理组织',
 organization_name varchar(100) COMMENT '冻结名称，原费用步骤未记录',
 node_name varchar(100) NOT NULL COMMENT '节点标题',
 node_sequence int NOT NULL COMMENT '顺序从一开始',
 assignment_mode varchar(32) NOT NULL DEFAULT 'ANY_ADMIN' COMMENT '办理资格',
 node_status varchar(32) NOT NULL COMMENT '节点状态',
 process_time datetime COMMENT '办理时间',
 UNIQUE KEY uk_origin(kind,legacy_id),
 UNIQUE KEY uk_sequence(instance_id,node_sequence),
 UNIQUE KEY uk_current(((case when node_status='PENDING' then instance_id else null end))),
 UNIQUE KEY uk_action(id,instance_id),
 KEY ix_inbox(organization_id,node_status,kind),
 FOREIGN KEY(instance_id,kind) REFERENCES workflow_instance(id,kind),
 FOREIGN KEY(organization_id) REFERENCES organization(id),
 CHECK(node_sequence>0 AND node_status IN ('PENDING','WAITING','CANCELLED','APPROVED','RETURNED','REJECTED','WITHDRAWN')),
 CHECK((kind='ADMIN' AND assignment_mode='ANY_ADMIN') OR (kind<>'ADMIN' AND assignment_mode='FINANCE_APPROVER'))
) ENGINE=InnoDB COMMENT='顺序审批节点，每条路线最多一个待处理节点';

CREATE TABLE workflow_record (
 id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '审批轨迹编号',
 instance_id bigint NOT NULL COMMENT '所属实例',
 node_id bigint COMMENT '提交类事件无节点',
 origin varchar(20) NOT NULL DEFAULT 'LIVE' COMMENT '原始记录、旧节点转换或新操作',
 legacy_id bigint COMMENT '原记录或旧节点编号',
 approver_id bigint NOT NULL COMMENT '操作人',
 approver_name varchar(100) COMMENT '原审批人名称快照',
 action varchar(20) NOT NULL COMMENT '操作类型',
 opinion varchar(1000) COMMENT '意见',
 amount decimal(18,2) COMMENT '单步核定金额',
 create_time datetime DEFAULT CURRENT_TIMESTAMP COMMENT '实际业务时间',
 UNIQUE KEY uk_source(origin,legacy_id),
 UNIQUE KEY uk_decision(node_id,instance_id),
 FOREIGN KEY(instance_id) REFERENCES workflow_instance(id),
 FOREIGN KEY(node_id,instance_id) REFERENCES workflow_node(id,instance_id),
 FOREIGN KEY(approver_id) REFERENCES sys_user(id),
 CHECK((node_id IS NULL AND action IN ('SUBMIT','RESUBMIT','WITHDRAW')) OR (node_id IS NOT NULL AND action IN ('APPROVE','RETURN','REJECT','WITHDRAW')))
) ENGINE=InnoDB COMMENT='审批操作历史及旧记录来源映射';
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_admin_rule AS
 SELECT id,rule_name,organization_type,activity_type_id,min_budget,max_budget,enabled,sort_order,definition,create_time,update_time,organization_id FROM workflow_rule WHERE domain='ADMIN';
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_admin_flow AS
 SELECT id,application_id,application_version,rule_id,rule_snapshot,allow_withdraw,allow_global,current_step,stage approval_status,submit_time,finish_time FROM workflow_instance WHERE kind='ADMIN';
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_admin_step AS
 SELECT id,instance_id,organization_id,organization_name,node_name,node_sequence,assignment_mode,node_status,process_time FROM workflow_node WHERE kind='ADMIN';
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_admin_decision AS
 SELECT r.id,r.node_id,r.approver_id,r.approver_name,r.action,r.opinion,r.create_time FROM workflow_record r JOIN wf_admin_step n ON r.node_id=n.id;
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_finance_rule AS
 SELECT id,definition,update_time,enabled,organization_type,organization_id,activity_type_id,min_budget,max_budget,sort_order FROM workflow_rule WHERE domain='FINANCE';
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_fund_flow AS
 SELECT i.id,d.fund_id,d.version,i.kind,i.submitter_id,d.before_amount,d.change_amount,d.target_amount,d.decision_amount,d.form_snapshot,i.rule_snapshot,d.source_revision,d.file_id,i.current_step,i.stage,i.submit_time,i.finish_time
 FROM workflow_instance i JOIN workflow_fund_detail d ON d.fund_id=i.fund_id AND d.version=i.version;
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_fund_step AS
 SELECT n.id,n.instance_id,n.node_sequence seq,n.node_name step_name,n.organization_id,n.organization_name org_name,n.node_status stage,r.approver_id actor_id,r.opinion,r.amount decision_amount,n.process_time handled_at
 FROM workflow_node n LEFT JOIN workflow_record r ON r.node_id=n.id WHERE n.kind IN ('INITIAL','INCREASE','DECREASE');
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW wf_expense_step AS
 SELECT n.id,i.doc,n.organization_id org_id,n.node_name title,n.node_status stage,r.approver_id actor,r.opinion,r.amount,n.process_time handled,n.node_sequence,n.instance_id
 FROM workflow_instance i JOIN workflow_node n ON n.instance_id=i.id LEFT JOIN workflow_record r ON r.node_id=n.id WHERE i.doc IS NOT NULL;
-- COPY
INSERT INTO workflow_rule(id,domain,definition,create_time,update_time)
 SELECT id,'ADMIN',definition,create_time,update_time FROM activity_approval_rule;
INSERT INTO workflow_rule(id,domain,definition,update_time)
 SELECT id,'FINANCE',definition,update_time FROM activity_fund_approval_rule;
INSERT INTO workflow_fund_detail
 SELECT fund_id,version,kind,before_amount,change_amount,target_amount,decision_amount,form_snapshot,source_revision,file_id FROM activity_fund_approval_instance;

INSERT INTO workflow_instance(id,legacy_id,kind,submitter_id,host_id,application_id,application_version,rule_id,rule_snapshot,allow_withdraw,allow_global,current_step,stage,submit_time,finish_time)
 SELECT i.id,i.id,'ADMIN',a.creator_id,a.host_organization_id,a.id,i.application_version,i.rule_id,i.rule_snapshot,i.allow_withdraw,i.allow_global,i.current_step,i.approval_status,i.submit_time,i.finish_time
 FROM activity_approval_instance i JOIN activity_application a ON a.id=i.application_id;
INSERT INTO workflow_instance(legacy_id,kind,submitter_id,host_id,fund_id,version,rule_id,rule_snapshot,current_step,stage,submit_time,finish_time)
 SELECT i.id,i.kind,i.submitter_id,f.organizer_org_id,f.id,i.version,i.rule_snapshot->>'$.id',i.rule_snapshot,i.current_step,i.stage,i.submit_time,i.finish_time
 FROM activity_fund_approval_instance i JOIN activity_fund_application f ON f.id=i.fund_id ORDER BY i.id;

-- 费用步骤原实现按规则逐个插入，以同单据 WAITING ORDER BY id LIMIT 1 推进。
-- 按此旧执行顺序编号并核验已处理前缀、待审步骤、终态及处理时间。无旧规则快照不补造。
INSERT INTO workflow_instance(legacy_id,kind,submitter_id,host_id,doc,current_step,stage,submit_time,finish_time)
 SELECT d.id,d.kind,d.creator,f.organizer_org_id,d.id,s.pos,
 IF(s.stage='PENDING','PENDING',s.stage),d.created,s.handled
 FROM activity_expense d JOIN activity_fund_application f ON f.id=d.fund_id
 JOIN (SELECT doc,stage,handled,row_number() over(partition by doc order by id) pos,
 row_number() over(partition by doc order by (stage IN ('WAITING','CANCELLED')),id desc) last_active
 FROM activity_expense_step) s ON s.doc=d.id AND s.last_active=1;

INSERT INTO workflow_node(id,legacy_id,instance_id,kind,organization_id,organization_name,node_name,node_sequence,assignment_mode,node_status,process_time)
 SELECT id,id,instance_id,'ADMIN',organization_id,organization_name,node_name,node_sequence,assignment_mode,node_status,process_time FROM activity_approval_node;
INSERT INTO workflow_node(legacy_id,instance_id,kind,organization_id,organization_name,node_name,node_sequence,assignment_mode,node_status,process_time)
 SELECT n.id,i.id,i.kind,n.organization_id,n.org_name,n.step_name,n.seq,'FINANCE_APPROVER',n.stage,n.handled_at
 FROM activity_fund_approval_node n JOIN workflow_instance i ON i.fund_id IS NOT NULL AND i.legacy_id=n.instance_id ORDER BY n.id;
INSERT INTO workflow_node(legacy_id,instance_id,kind,organization_id,node_name,node_sequence,assignment_mode,node_status,process_time)
 SELECT n.id,i.id,i.kind,n.org_id,n.title,row_number() over(partition by n.doc order by n.id),'FINANCE_APPROVER',n.stage,n.handled
 FROM activity_expense_step n JOIN workflow_instance i ON i.doc=n.doc ORDER BY n.id;

INSERT INTO workflow_record(id,instance_id,node_id,origin,legacy_id,approver_id,approver_name,action,opinion,create_time)
 SELECT r.id,n.instance_id,n.id,'ADMIN_RECORD',r.id,r.approver_id,r.approver_name,r.action,r.opinion,r.create_time
 FROM activity_approval_record r JOIN wf_admin_step n ON n.id=r.node_id;
INSERT INTO workflow_record(instance_id,node_id,origin,legacy_id,approver_id,action,opinion,amount,create_time)
 SELECT n.instance_id,n.id,IF(n.kind IN ('PURCHASE','CLAIM'),'EXPENSE_STEP','FUND_NODE'),n.legacy_id,s.actor,
 CASE s.stage WHEN 'APPROVED' THEN 'APPROVE' WHEN 'RETURNED' THEN 'RETURN' WHEN 'REJECTED' THEN 'REJECT' END,s.opinion,s.amount,s.handled
 FROM workflow_node n JOIN (
 SELECT id,actor,stage,opinion,amount,handled,1 expense FROM activity_expense_step
 UNION ALL SELECT id,actor_id,stage,opinion,decision_amount,handled_at,0 FROM activity_fund_approval_node
 ) s ON s.id=n.legacy_id AND s.expense=(n.kind IN ('PURCHASE','CLAIM'))
 WHERE n.kind<>'ADMIN' AND s.actor IS NOT NULL;
-- SWITCH
ALTER TABLE tag_category ADD UNIQUE KEY uk_category_kind(id,tag_type);
ALTER TABLE tag DROP FOREIGN KEY fk_tag_category, DROP INDEX idx_tag_category_id,
 ADD CONSTRAINT fk_tag_category_type FOREIGN KEY(category_id,tag_type) REFERENCES tag_category(id,tag_type);
ALTER TABLE activity_fund_disbursement DROP FOREIGN KEY activity_fund_disbursement_ibfk_1,
 ADD CONSTRAINT fk_disbursement_version FOREIGN KEY(fund_id,version) REFERENCES workflow_fund_detail(fund_id,version);
ALTER TABLE workflow_node ADD UNIQUE KEY uk_node_lane(id,kind);
ALTER TABLE special_grant DROP FOREIGN KEY special_grant_ibfk_4, DROP INDEX approval_node,
 MODIFY approval_node bigint DEFAULT NULL COMMENT '跨组织专项授权：限定的审批节点，关联workflow_node',
 ADD approval_kind varchar(12) AS (if(approval_node is null,null,'ADMIN')) STORED COMMENT '专项授权仅限行政审批节点',
 ADD CONSTRAINT fk_grant_admin FOREIGN KEY(approval_node,approval_kind) REFERENCES workflow_node(id,kind);
CREATE OR REPLACE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `special_grant_active` AS
select `g`.`id` AS `id`,`g`.`issuer_org` AS `issuer_org`,`g`.`recipient_org` AS `recipient_org`,`g`.`kind` AS `kind`,`g`.`activity_id` AS `activity_id`,`g`.`approval_node` AS `approval_node`,`g`.`acceptance_record` AS `acceptance_record`,`g`.`starts` AS `starts`,`g`.`ends` AS `ends`,`g`.`reason` AS `reason`,`g`.`issued_by` AS `issued_by`,`g`.`created` AS `created`,`g`.`revoked` AS `revoked`,`g`.`revoked_by` AS `revoked_by`,`g`.`reminded` AS `reminded` from ((`special_grant` `g`
 join `organization` `src` on(((`src`.`id` = `g`.`issuer_org`) and (`src`.`status` = 1))))
 join `organization` `dst` on(((`dst`.`id` = `g`.`recipient_org`) and (`dst`.`status` = 1))))
 where ((`g`.`revoked` is null) and (now() >= `g`.`starts`) and (now() < `g`.`ends`) and (exists(select 1 from ((`wf_admin_step` `n`
 join `wf_admin_flow` `i` on((`i`.`id` = `n`.`instance_id`)))
 join `activity_application` `p` on(((`p`.`id` = `i`.`application_id`) and (`p`.`revision` = `i`.`application_version`))))
 where ((`n`.`id` = `g`.`approval_node`) and (`n`.`organization_id` = `g`.`issuer_org`) and (`n`.`node_sequence` = `i`.`current_step`) and (`n`.`node_status` = 'PENDING') and (`i`.`approval_status` = 'PENDING_APPROVAL') and (`p`.`application_status` = 'PENDING_APPROVAL'))) or exists(select 1 from ((`activity` `a`
 join `activity_organization` `h` on(((`h`.`activity_id` = `a`.`id`) and (`h`.`organization_role` = 'HOST'))))
 join `organization` `host` on(((`host`.`id` = `h`.`organization_id`) and (`host`.`status` = 1))))
 where ((`a`.`id` = `g`.`activity_id`) and (`a`.`status` in (2,3,4)) and (((`g`.`acceptance_record` is not null) and exists(select 1 from `activity_execution_record` `e`
 where ((`e`.`id` = `g`.`acceptance_record`) and (`e`.`activity_id` = `a`.`id`) and (`e`.`stage` = 'PENDING') and (`e`.`reviewer_org` = `g`.`issuer_org`) and exists(select 1 from `activity_execution_record` `newer`
 where ((`newer`.`activity_id` = `a`.`id`) and (`newer`.`revision` > `e`.`revision`))) is false))) or ((`g`.`acceptance_record` is null) and (`h`.`organization_id` = `g`.`issuer_org`) and ((`g`.`kind` <> 'ACTIVITY_COLLABORATE') or exists(select 1 from `activity_organization` `l`
 where ((`l`.`activity_id` = `a`.`id`) and (`l`.`organization_role` = 'UNDERTAKING') and (`l`.`organization_id` = `g`.`recipient_org`))))))))));
-- RETIRE
DROP TABLE activity_approval_record,activity_approval_node,activity_approval_instance,activity_approval_rule,activity_fund_approval_node,activity_fund_approval_instance,activity_fund_approval_rule,activity_expense_step;
