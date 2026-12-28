USE activity_manage;

-- v17 立项审批。规则节点按顺序保存在 JSON 中，实例单独冻结规则和实际组织。
CREATE TABLE IF NOT EXISTS activity_approval_rule (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  rule_name VARCHAR(100) NOT NULL,
  organization_type VARCHAR(32) NOT NULL,
  activity_type_id BIGINT,
  min_budget DECIMAL(18,2) NOT NULL,
  max_budget DECIMAL(18,2),
  enabled TINYINT NOT NULL,
  sort_order INT NOT NULL,
  definition JSON NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_approval_rule(organization_type,enabled,sort_order),
  FOREIGN KEY(activity_type_id) REFERENCES activity_type(id),
  CHECK(min_budget>=0 AND (max_budget IS NULL OR max_budget>min_budget))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_approval_instance (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  application_id BIGINT NOT NULL,
  application_version INT NOT NULL,
  rule_id BIGINT NOT NULL,
  rule_snapshot JSON NOT NULL,
  allow_withdraw TINYINT NOT NULL,
  allow_global TINYINT NOT NULL,
  current_step INT,
  approval_status VARCHAR(32) NOT NULL DEFAULT 'PENDING_APPROVAL',
  submit_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  finish_time DATETIME,
  UNIQUE KEY uk_flow_version(application_id,application_version),
  UNIQUE KEY uk_open_flow((CASE WHEN approval_status='PENDING_APPROVAL' THEN application_id ELSE NULL END)),
  FOREIGN KEY(application_id,application_version) REFERENCES activity_application_history(application_id,revision),
  FOREIGN KEY(rule_id) REFERENCES activity_approval_rule(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_approval_node (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  instance_id BIGINT NOT NULL,
  organization_id BIGINT NOT NULL,
  organization_name VARCHAR(100) NOT NULL,
  node_name VARCHAR(100) NOT NULL,
  node_sequence INT NOT NULL,
  assignment_mode VARCHAR(32) NOT NULL DEFAULT 'ANY_ADMIN',
  node_status VARCHAR(32) NOT NULL,
  process_time DATETIME,
  UNIQUE KEY uk_flow_step(instance_id,node_sequence),
  KEY idx_node_inbox(organization_id,node_status),
  FOREIGN KEY(instance_id) REFERENCES activity_approval_instance(id),
  FOREIGN KEY(organization_id) REFERENCES organization(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_approval_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  node_id BIGINT NOT NULL UNIQUE,
  approver_id BIGINT NOT NULL,
  approver_name VARCHAR(100) NOT NULL,
  action VARCHAR(20) NOT NULL,
  opinion VARCHAR(1000) NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(node_id) REFERENCES activity_approval_node(id),
  FOREIGN KEY(approver_id) REFERENCES sys_user(id),
  CHECK(action IN ('APPROVE','RETURN','REJECT','WITHDRAW'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
