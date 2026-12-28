USE activity_manage;

-- v16 立项独立于正式活动。每次保存保留不可变版本，明细随版本保留。
CREATE TABLE IF NOT EXISTS activity_application (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  application_no VARCHAR(40) NOT NULL UNIQUE,
  activity_id BIGINT NULL UNIQUE,
  title VARCHAR(200) NOT NULL,
  activity_type_id BIGINT NULL,
  host_organization_id BIGINT NOT NULL,
  creator_id BIGINT NOT NULL,
  activity_location VARCHAR(200),
  expected_participant_count INT,
  preparation_start_time DATETIME,
  preparation_end_time DATETIME,
  estimated_start_time DATETIME,
  estimated_end_time DATETIME,
  completion_time DATETIME,
  total_budget DECIMAL(18,2) NOT NULL DEFAULT 0,
  application_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
  revision INT NOT NULL DEFAULT 1,
  submit_time DATETIME,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_app_host(host_organization_id,application_status,id),
  KEY idx_app_creator(creator_id,application_status,id),
  FOREIGN KEY(activity_id) REFERENCES activity(id),
  FOREIGN KEY(activity_type_id) REFERENCES activity_type(id),
  FOREIGN KEY(host_organization_id) REFERENCES organization(id),
  FOREIGN KEY(creator_id) REFERENCES sys_user(id),
  CHECK(total_budget >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_application_history (
  application_id BIGINT NOT NULL,
  revision INT NOT NULL,
  operator_id BIGINT NOT NULL,
  operation VARCHAR(24) NOT NULL,
  application_status VARCHAR(32) NOT NULL,
  snapshot JSON NOT NULL COMMENT '完整申请、结构化方案、阶段、任务、预算及附件清单',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY(application_id,revision),
  FOREIGN KEY(application_id) REFERENCES activity_application(id),
  FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_application_undertaking (
  application_id BIGINT NOT NULL,
  organization_id BIGINT NOT NULL,
  PRIMARY KEY(application_id,organization_id),
  FOREIGN KEY(application_id) REFERENCES activity_application(id),
  FOREIGN KEY(organization_id) REFERENCES organization(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_application_budget (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  application_id BIGINT NOT NULL,
  budget_item VARCHAR(200) NOT NULL,
  quantity DECIMAL(10,2) NOT NULL,
  unit VARCHAR(32) NOT NULL,
  unit_price DECIMAL(14,2) NOT NULL,
  amount DECIMAL(18,2) NOT NULL,
  purpose VARCHAR(500),
  remark VARCHAR(500),
  FOREIGN KEY(application_id) REFERENCES activity_application(id),
  CHECK(quantity > 0 AND unit_price >= 0 AND amount = ROUND(quantity * unit_price,2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_application_attachment (
  application_id BIGINT NOT NULL,
  file_id BIGINT NOT NULL UNIQUE,
  category VARCHAR(32) NOT NULL,
  active TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY(application_id,file_id),
  FOREIGN KEY(application_id) REFERENCES activity_application(id),
  FOREIGN KEY(file_id) REFERENCES sys_file(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
