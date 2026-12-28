-- v41 -> v42. Stop writers, use a fail-fast client without --force.
-- On interruption restore verified v41 dump into a clean database and use matching v41 jar.
SET @old42=(SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name IN ('global_role_history','organization_role_history','custom_role_assignment_history'));
SET @new42=(SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='role_assignment_history');
SET @upgrade42=(@old42=3 AND @new42=0);
SET @stmt42=IF((@upgrade42 OR (@old42=0 AND @new42=1)) AND @@foreign_key_checks=1
 AND EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='role_assignment')
 AND NOT EXISTS(SELECT 1 FROM information_schema.key_column_usage WHERE referenced_table_schema=DATABASE() AND referenced_table_name IN ('global_role_history','organization_role_history','custom_role_assignment_history'))
 AND NOT EXISTS(SELECT 1 FROM information_schema.view_table_usage WHERE table_schema=DATABASE() AND table_name IN ('global_role_history','organization_role_history','custom_role_assignment_history')),'SELECT 1','ABORT_INVALID_V42_STATE');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'SELECT NOT EXISTS(SELECT 1 FROM custom_role_assignment_history h LEFT JOIN role_assignment a ON a.id=h.assignment_id AND a.kind IN (''CUSTOM_GLOBAL'',''CUSTOM_ORG'') WHERE a.id IS NULL) INTO @mapped42','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(NOT @upgrade42 OR @mapped42=1,'SELECT 1','ABORT_INVALID_V42_STATE');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'CREATE TABLE `role_assignment_history` (
  id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY,
  kind enum(''GLOBAL'',''ORG'',''CUSTOM_GLOBAL'',''CUSTOM_ORG'') NOT NULL,
  legacy_source enum(''GLOBAL'',''ORG'',''CUSTOM'') DEFAULT NULL,
  legacy_id bigint DEFAULT NULL,
  assignment_id bigint DEFAULT NULL COMMENT ''事件发生时的统一授权ID，内置旧历史无可靠ID时留空'',
  user_id bigint NOT NULL,
  directory_id bigint DEFAULT NULL,
  organization_id bigint DEFAULT NULL,
  operator_id bigint NOT NULL,
  operation varchar(30) NOT NULL COMMENT ''原始操作编码'',
  old_role bigint DEFAULT NULL COMMENT ''内置角色原base_id'',
  new_role bigint DEFAULT NULL COMMENT ''内置角色新base_id'',
  old_status tinyint DEFAULT NULL,
  new_status tinyint DEFAULT NULL,
  old_expires_at datetime DEFAULT NULL,
  new_expires_at datetime DEFAULT NULL,
  snapshot json DEFAULT NULL COMMENT ''保留原始快照，新事件记录身份及组织名称'',
  role_name varchar(50) DEFAULT NULL,
  role_code varchar(50) DEFAULT NULL,
  before_data json DEFAULT NULL,
  after_data json DEFAULT NULL,
  remark text,
  created datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  action_type varchar(30) GENERATED ALWAYS AS (
    CASE WHEN operation IN (''GRANT'',''BATCH_GRANT'',''ASSIGN'') THEN ''GRANT''
         WHEN operation IN (''REVOKE'',''REMOVE'') THEN ''REVOKE''
         WHEN operation IN (''ENABLE'',''RESTORE'') THEN ''ENABLE''
         WHEN operation=''DISABLE'' THEN ''DISABLE''
         WHEN NOT (before_data->''$.dataScope'' <=> after_data->''$.dataScope'') THEN ''UPDATE_SCOPE''
         WHEN NOT (old_expires_at <=> new_expires_at)
           OR NOT (before_data->''$.startsAt'' <=> after_data->''$.startsAt'')
           OR NOT (before_data->''$.endsAt'' <=> after_data->''$.endsAt'') THEN ''UPDATE_VALIDITY''
         ELSE ''UPDATE'' END) VIRTUAL,
  UNIQUE KEY uq_history_origin (legacy_source,legacy_id),
  KEY idx_history_time (created,id),
  KEY idx_history_user (user_id,created,id),
  KEY idx_history_org (organization_id,created,id),
  KEY idx_history_role (directory_id,created,id),
  KEY idx_history_assignment (assignment_id,created,id),
  CONSTRAINT ck_history_origin CHECK ((legacy_source IS NULL)=(legacy_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'INSERT INTO role_assignment_history(kind,legacy_source,legacy_id,user_id,directory_id,operator_id,operation,old_role,new_role,snapshot,role_name,remark,created)
 SELECT ''GLOBAL'',''GLOBAL'',h.id,h.user_id,d.id,h.operator_id,h.operation,IF(h.operation=''GRANT'',NULL,h.role_id),IF(h.operation=''GRANT'',h.role_id,NULL),h.snapshot,h.snapshot->>''$.name'',h.snapshot->>''$.remark'',h.created
 FROM global_role_history h LEFT JOIN builtin_global_role d ON d.base_id=h.role_id','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'INSERT INTO role_assignment_history(kind,legacy_source,legacy_id,user_id,directory_id,organization_id,operator_id,operation,old_role,new_role,old_status,new_status,old_expires_at,new_expires_at,snapshot,role_name,remark,created)
 SELECT ''ORG'',''ORG'',h.id,h.user_id,d.id,h.organization_id,h.operator_id,
 CASE WHEN h.new_role IS NULL THEN ''REVOKE'' WHEN h.old_role IS NULL THEN ''GRANT''
 WHEN h.new_status<>h.old_status THEN IF(h.new_status=1,''RESTORE'',''DISABLE'') ELSE ''EDIT'' END,
 h.old_role,h.new_role,h.old_status,h.new_status,h.old_expires_at,h.new_expires_at,h.snapshot,h.snapshot->>''$.name'',h.snapshot->>''$.remark'',h.created
 FROM organization_role_history h LEFT JOIN builtin_org_role d ON d.base_id=COALESCE(h.new_role,h.old_role)','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'INSERT INTO role_assignment_history(kind,legacy_source,legacy_id,assignment_id,user_id,directory_id,organization_id,operator_id,operation,role_name,role_code,before_data,after_data,remark,created)
 SELECT a.kind,''CUSTOM'',h.id,h.assignment_id,a.user_id,a.directory_id,a.organization_id,h.operator_id,h.operation,h.role_name,h.role_code,h.before_data,h.after_data,h.remark,h.created_at
 FROM custom_role_assignment_history h JOIN role_assignment a ON a.id=h.assignment_id AND a.kind IN (''CUSTOM_GLOBAL'',''CUSTOM_ORG'')','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'SELECT (SELECT COUNT(*) FROM role_assignment_history)=(SELECT COUNT(*) FROM global_role_history)+(SELECT COUNT(*) FROM organization_role_history)+(SELECT COUNT(*) FROM custom_role_assignment_history) AND NOT EXISTS(SELECT 1 FROM global_role_history h LEFT JOIN role_assignment_history n ON n.legacy_source=''GLOBAL'' AND n.legacy_id=h.id WHERE n.id IS NULL OR NOT (BINARY h.operator_id <=> BINARY n.operator_id) OR NOT (BINARY h.user_id <=> BINARY n.user_id) OR NOT (BINARY h.operation <=> BINARY n.operation) OR NOT (BINARY h.snapshot <=> BINARY n.snapshot) OR NOT (BINARY h.created <=> BINARY n.created) OR h.role_id<>COALESCE(n.new_role,n.old_role))
 AND NOT EXISTS(SELECT 1 FROM organization_role_history h LEFT JOIN role_assignment_history n ON n.legacy_source=''ORG'' AND n.legacy_id=h.id WHERE n.id IS NULL OR NOT (BINARY h.operator_id <=> BINARY n.operator_id) OR NOT (BINARY h.user_id <=> BINARY n.user_id) OR NOT (BINARY h.organization_id <=> BINARY n.organization_id) OR NOT (BINARY h.old_role <=> BINARY n.old_role) OR NOT (BINARY h.new_role <=> BINARY n.new_role) OR NOT (BINARY h.old_status <=> BINARY n.old_status) OR NOT (BINARY h.new_status <=> BINARY n.new_status) OR NOT (BINARY h.old_expires_at <=> BINARY n.old_expires_at) OR NOT (BINARY h.new_expires_at <=> BINARY n.new_expires_at) OR NOT (BINARY h.snapshot <=> BINARY n.snapshot) OR NOT (BINARY h.created <=> BINARY n.created))
 AND NOT EXISTS(SELECT 1 FROM custom_role_assignment_history h LEFT JOIN role_assignment_history n ON n.legacy_source=''CUSTOM'' AND n.legacy_id=h.id WHERE n.id IS NULL OR NOT (BINARY h.operator_id <=> BINARY n.operator_id) OR NOT (BINARY h.assignment_id <=> BINARY n.assignment_id) OR NOT (BINARY h.operation <=> BINARY n.operation) OR NOT (BINARY h.role_name <=> BINARY n.role_name) OR NOT (BINARY h.role_code <=> BINARY n.role_code) OR NOT (BINARY h.before_data <=> BINARY n.before_data) OR NOT (BINARY h.after_data <=> BINARY n.after_data) OR NOT (BINARY h.remark <=> BINARY n.remark) OR h.created_at<>n.created OR NOT EXISTS(SELECT 1 FROM role_assignment a WHERE a.id=h.assignment_id AND a.kind=n.kind AND a.user_id=n.user_id AND a.directory_id=n.directory_id AND a.organization_id<=>n.organization_id)) INTO @ok42','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(NOT @upgrade42 OR @ok42=1,'SELECT 1','ABORT_INVALID_V42_STATE');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
SET @stmt42=IF(@upgrade42,'DROP TABLE global_role_history,organization_role_history,custom_role_assignment_history','DO 0');
PREPARE cmd42 FROM @stmt42;
EXECUTE cmd42;
DEALLOCATE PREPARE cmd42;
