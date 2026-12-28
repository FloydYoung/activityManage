CREATE TABLE IF NOT EXISTS activity_amendment (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, activity_id BIGINT NOT NULL, applicant BIGINT NOT NULL,
 original JSON NOT NULL, proposed JSON NOT NULL, reason VARCHAR(500) NOT NULL, kind VARCHAR(24) NOT NULL,
 stage VARCHAR(24) NOT NULL DEFAULT 'DRAFT', revision INT NOT NULL DEFAULT 1,
 route JSON, position_no INT DEFAULT 0, reviewer BIGINT, allow_global TINYINT DEFAULT 0, specialist TINYINT DEFAULT 0,
 created DATETIME DEFAULT CURRENT_TIMESTAMP, submitted DATETIME,
 open_activity BIGINT GENERATED ALWAYS AS (IF(stage IN ('DRAFT','PENDING','RETURNED','WITHDRAWN'),activity_id,NULL)) STORED,
 UNIQUE(open_activity), INDEX idx_review(stage,reviewer), INDEX idx_mine(applicant,stage),
 FOREIGN KEY(activity_id) REFERENCES activity(id), FOREIGN KEY(applicant) REFERENCES sys_user(id),
 FOREIGN KEY(reviewer) REFERENCES organization(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS activity_amendment_event (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, amendment_id BIGINT NOT NULL, revision INT NOT NULL,
 actor BIGINT NOT NULL, operation VARCHAR(32) NOT NULL, opinion VARCHAR(1000), snapshot JSON NOT NULL,
 created DATETIME DEFAULT CURRENT_TIMESTAMP, UNIQUE(amendment_id,revision),
 FOREIGN KEY(amendment_id) REFERENCES activity_amendment(id), FOREIGN KEY(actor) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
