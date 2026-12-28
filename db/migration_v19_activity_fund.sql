USE activity_manage;
-- 独立财务流程。每个正式活动一份台账，退回重报和调整均新增版本。
CREATE TABLE IF NOT EXISTS activity_fund_application (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 application_no VARCHAR(48) NOT NULL UNIQUE,
 activity_id BIGINT NOT NULL UNIQUE,
 source_application_id BIGINT NOT NULL UNIQUE,
 organizer_org_id BIGINT NOT NULL,
 creator_id BIGINT NOT NULL,
 original_amount DECIMAL(18,2) NOT NULL,
 requested_amount DECIMAL(18,2) NOT NULL,
 approved_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
 paid_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
 used_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
 awaiting_amount DECIMAL(18,2) NOT NULL DEFAULT 0,
 funding_mode ENUM('ADVANCE','REIMBURSEMENT') NOT NULL,
 application_status VARCHAR(24) NOT NULL,
 version INT NOT NULL DEFAULT 0,
 submit_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 approve_time DATETIME,
 update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 CHECK(requested_amount>0 AND approved_amount>=paid_amount AND paid_amount>=0
       AND used_amount>=0 AND awaiting_amount>=0 AND approved_amount>=used_amount+awaiting_amount),
 FOREIGN KEY(activity_id) REFERENCES activity(id),
 FOREIGN KEY(source_application_id) REFERENCES activity_application(id),
 FOREIGN KEY(organizer_org_id) REFERENCES organization(id),
 FOREIGN KEY(creator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_fund_approval_rule (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 definition JSON NOT NULL,
 update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 每次申请或调整独立留存明细、用途、说明、原始预算版本、规则快照。
CREATE TABLE IF NOT EXISTS activity_fund_approval_instance (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 fund_id BIGINT NOT NULL,
 version INT NOT NULL,
 kind ENUM('INITIAL','INCREASE','DECREASE') NOT NULL,
 submitter_id BIGINT NOT NULL,
 before_amount DECIMAL(18,2) NOT NULL,
 change_amount DECIMAL(18,2) NOT NULL,
 target_amount DECIMAL(18,2) NOT NULL,
 decision_amount DECIMAL(18,2) NOT NULL,
 form_snapshot JSON NOT NULL,
 rule_snapshot JSON NOT NULL,
 source_revision INT NOT NULL,
 file_id BIGINT,
 current_step INT NOT NULL DEFAULT 1,
 stage VARCHAR(24) NOT NULL DEFAULT 'PENDING',
 submit_time DATETIME DEFAULT CURRENT_TIMESTAMP,
 finish_time DATETIME,
 UNIQUE(fund_id,version),
 FOREIGN KEY(fund_id) REFERENCES activity_fund_application(id),
 FOREIGN KEY(submitter_id) REFERENCES sys_user(id),
 FOREIGN KEY(file_id) REFERENCES sys_file(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 节点仅能处理一次，终态节点本身即为审批记录。
CREATE TABLE IF NOT EXISTS activity_fund_approval_node (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 instance_id BIGINT NOT NULL,
 seq INT NOT NULL,
 step_name VARCHAR(100) NOT NULL,
 organization_id BIGINT NOT NULL,
 org_name VARCHAR(100) NOT NULL,
 stage VARCHAR(24) NOT NULL DEFAULT 'WAITING',
 actor_id BIGINT,
 opinion VARCHAR(1000),
 decision_amount DECIMAL(18,2),
 handled_at DATETIME,
 UNIQUE(instance_id,seq),
 INDEX idx_finance_task(organization_id,stage),
 FOREIGN KEY(instance_id) REFERENCES activity_fund_approval_instance(id),
 FOREIGN KEY(organization_id) REFERENCES organization(id),
 FOREIGN KEY(actor_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_fund_disbursement (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 fund_id BIGINT NOT NULL,
 version INT NOT NULL,
 batch_no INT NOT NULL,
 amount DECIMAL(18,2) NOT NULL,
 paid_date DATE NOT NULL,
 method VARCHAR(64) NOT NULL,
 payee VARCHAR(150) NOT NULL,
 operator_id BIGINT NOT NULL,
 voucher VARCHAR(100) NOT NULL UNIQUE,
 remark VARCHAR(500) NOT NULL,
 create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
 CHECK(amount>0),
 UNIQUE(fund_id,batch_no),
 FOREIGN KEY(fund_id,version) REFERENCES activity_fund_approval_instance(fund_id,version),
 FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO sys_role(role_code,role_name,description)
SELECT 'FINANCE_APPROVER','财务审批人员','仅限组织授权' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_code='FINANCE_APPROVER');
INSERT INTO sys_role(role_code,role_name,description)
SELECT 'FINANCE_MANAGER','财务管理人员','仅限组织授权' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_code='FINANCE_MANAGER');
