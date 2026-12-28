USE activity_manage;
CREATE TABLE IF NOT EXISTS business_exception_config (
 id INT PRIMARY KEY, approval_hours INT NULL, lead_hours INT NOT NULL DEFAULT 24,
 budget_percent INT NOT NULL DEFAULT 80, archive_hours INT NOT NULL DEFAULT 168,
 CHECK(approval_hours IS NULL OR approval_hours>0), CHECK(lead_hours>0),
 CHECK(budget_percent BETWEEN 1 AND 100), CHECK(archive_hours>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO business_exception_config(id) SELECT 1 FROM DUAL WHERE NOT EXISTS(SELECT 1 FROM business_exception_config WHERE id=1);

CREATE TABLE IF NOT EXISTS business_exception (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 exception_code VARCHAR(48) NOT NULL, business_type VARCHAR(40) NOT NULL, business_id BIGINT NOT NULL,
 activity_id BIGINT, organization_id BIGINT, responsible_user_id BIGINT, node_org BIGINT,
 allow_global TINYINT NOT NULL DEFAULT 0, severity VARCHAR(16) NOT NULL,
 exception_title VARCHAR(100) NOT NULL, subject VARCHAR(255) NOT NULL, exception_description VARCHAR(500) NOT NULL,
 deadline DATETIME, first_detected_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 last_detected_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 status ENUM('PENDING','PROCESSING','RESOLVED','IGNORED') NOT NULL DEFAULT 'PENDING',
 present TINYINT NOT NULL DEFAULT 1, marker VARCHAR(100) NOT NULL, scan_token CHAR(36) NOT NULL,
 revision INT NOT NULL DEFAULT 1, notify_due TINYINT NOT NULL DEFAULT 1,
 UNIQUE KEY uk_exception_business(exception_code,business_id),
 INDEX idx_exception_org(organization_id,status), INDEX idx_exception_node(node_org,status),
 INDEX idx_exception_user(responsible_user_id,status), INDEX idx_exception_activity(activity_id),
 INDEX idx_exception_scan(exception_code,present,scan_token), INDEX idx_exception_status(status,severity,first_detected_time),
 INDEX idx_exception_notice(notify_due,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS business_exception_history (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, exception_id BIGINT NOT NULL, actor_id BIGINT,
 action VARCHAR(32) NOT NULL, remark VARCHAR(500) NOT NULL, created DATETIME DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(exception_id) REFERENCES business_exception(id), FOREIGN KEY(actor_id) REFERENCES sys_user(id),
 INDEX idx_exception_history(exception_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
