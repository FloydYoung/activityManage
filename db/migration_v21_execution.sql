USE activity_manage;
CREATE TABLE IF NOT EXISTS activity_acceptance_rule (
 type_id BIGINT PRIMARY KEY, school_review TINYINT NOT NULL DEFAULT 0,
 extra_org BIGINT, require_close TINYINT NOT NULL DEFAULT 1, org_archive TINYINT NOT NULL DEFAULT 0,
 FOREIGN KEY(type_id) REFERENCES activity_type(id), FOREIGN KEY(extra_org) REFERENCES organization(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_execution_record (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, activity_id BIGINT NOT NULL, revision INT NOT NULL,
 action VARCHAR(32) NOT NULL, stage VARCHAR(32) NOT NULL, actor BIGINT NOT NULL, payload JSON NOT NULL,
 route JSON, reviewer_org BIGINT, assignee BIGINT, deadline DATETIME, reminded TINYINT DEFAULT 0,
 file_id BIGINT, created DATETIME DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(activity_id,revision), INDEX idx_review(stage,reviewer_org), INDEX idx_due(reminded,deadline),
 FOREIGN KEY(activity_id) REFERENCES activity(id), FOREIGN KEY(actor) REFERENCES sys_user(id),
 FOREIGN KEY(assignee) REFERENCES sys_user(id), FOREIGN KEY(reviewer_org) REFERENCES organization(id),
 FOREIGN KEY(file_id) REFERENCES sys_file(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_archive (
 activity_id BIGINT PRIMARY KEY, operator_id BIGINT NOT NULL, snapshot JSON NOT NULL, created DATETIME DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(activity_id) REFERENCES activity(id), FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_feedback_snapshot (
 activity_id BIGINT PRIMARY KEY, analysis JSON NOT NULL, generated_at DATETIME DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(activity_id) REFERENCES activity(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
