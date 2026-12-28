CREATE TABLE IF NOT EXISTS activity_update_version (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, activity_id BIGINT NOT NULL, amendment_id BIGINT,
 revision INT NOT NULL, version_key VARCHAR(80) NOT NULL UNIQUE,
 title VARCHAR(200) NOT NULL, kind VARCHAR(40) NOT NULL, reason VARCHAR(500) NOT NULL,
 changes JSON NOT NULL, ack_required TINYINT NOT NULL, effective_at DATETIME DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(amendment_id,revision), INDEX idx_updates_activity(activity_id,id),
 FOREIGN KEY(activity_id) REFERENCES activity(id), FOREIGN KEY(amendment_id) REFERENCES activity_amendment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS activity_update_recipient (
 version_id BIGINT NOT NULL, user_id BIGINT NOT NULL, student_id BIGINT,
 notice_id BIGINT, acknowledged_at DATETIME, last_reminded DATETIME, reminders JSON,
 PRIMARY KEY(version_id,user_id), UNIQUE(version_id,student_id), UNIQUE(notice_id), INDEX idx_recipient(user_id,version_id),
 FOREIGN KEY(version_id) REFERENCES activity_update_version(id), FOREIGN KEY(user_id) REFERENCES sys_user(id),
 FOREIGN KEY(student_id) REFERENCES student(id), FOREIGN KEY(notice_id) REFERENCES sys_notice(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
