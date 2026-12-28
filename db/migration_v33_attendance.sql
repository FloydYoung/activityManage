CREATE TABLE IF NOT EXISTS activity_attendance_session (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 activity_id BIGINT NOT NULL,
 kind ENUM('CHECK_IN','CHECK_OUT') NOT NULL,
 initiator_id BIGINT NOT NULL,
 starts_at DATETIME NOT NULL,
 ends_at DATETIME NOT NULL,
 closed_at DATETIME NULL,
 created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
 updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 UNIQUE KEY uk_session_kind(activity_id,kind),
 FOREIGN KEY(activity_id) REFERENCES activity(id),
 FOREIGN KEY(initiator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB;
CREATE TABLE IF NOT EXISTS attendance_operation (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 registration_id BIGINT NOT NULL,
 session_id BIGINT NULL,
 action VARCHAR(32) NOT NULL,
 operator_id BIGINT NOT NULL,
 reason VARCHAR(500),
 operated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_att_history(registration_id,operated_at),
 FOREIGN KEY(registration_id) REFERENCES registration(id),
 FOREIGN KEY(session_id) REFERENCES activity_attendance_session(id),
 FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='activity' AND column_name='attendance_mode'),'SELECT 1','ALTER TABLE activity ADD attendance_mode ENUM(''CHECK_IN_ONLY'',''CHECK_IN_OUT'') NOT NULL DEFAULT ''CHECK_IN_ONLY''');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='activity_application' AND column_name='attendance_mode'),'SELECT 1','ALTER TABLE activity_application ADD attendance_mode ENUM(''CHECK_IN_ONLY'',''CHECK_IN_OUT'') NOT NULL DEFAULT ''CHECK_IN_ONLY''');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='attendance' AND column_name='check_method'),'SELECT 1','ALTER TABLE attendance ADD check_method ENUM(''MANUAL'',''QR'') NOT NULL DEFAULT ''MANUAL'',
  ADD check_session_id BIGINT NULL,
  ADD checkout_time DATETIME NULL,
  ADD checkout_method ENUM(''MANUAL'',''QR'') NULL,
  ADD checkout_operator_id BIGINT NULL,
  ADD checkout_session_id BIGINT NULL,
  ADD FOREIGN KEY(check_session_id) REFERENCES activity_attendance_session(id),
  ADD FOREIGN KEY(checkout_session_id) REFERENCES activity_attendance_session(id),
  ADD FOREIGN KEY(checkout_operator_id) REFERENCES sys_user(id)');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
