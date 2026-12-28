USE activity_manage;

-- v18 校区独立于组织，课表和历史活动地点维持原状。
CREATE TABLE IF NOT EXISTS campus (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(64) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL UNIQUE,
  address VARCHAR(200),
  description VARCHAR(500),
  status TINYINT NOT NULL DEFAULT 1,
  sort_order INT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS venue_type (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(64) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL UNIQUE,
  address VARCHAR(200),
  description VARCHAR(500),
  status TINYINT NOT NULL DEFAULT 1,
  sort_order INT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS venue (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  campus_id BIGINT NOT NULL,
  type_id BIGINT NOT NULL,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(100) NOT NULL,
  building VARCHAR(100),
  floor VARCHAR(32),
  capacity INT NOT NULL,
  address VARCHAR(200) NOT NULL,
  facilities VARCHAR(500),
  description VARCHAR(500),
  opening_time TIME NOT NULL,
  closing_time TIME NOT NULL,
  status VARCHAR(20) NOT NULL,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_venue_code(campus_id,code),
  FOREIGN KEY(campus_id) REFERENCES campus(id),
  FOREIGN KEY(type_id) REFERENCES venue_type(id),
  CHECK(capacity>0 AND status IN ('ENABLED','DISABLED','MAINTENANCE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS venue_block (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  venue_id BIGINT NOT NULL,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  block_type VARCHAR(32) NOT NULL,
  reason VARCHAR(500) NOT NULL,
  creator_id BIGINT NOT NULL,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  released_at DATETIME,
  released_by BIGINT,
  KEY idx_block(venue_id,released_at,start_time,end_time),
  FOREIGN KEY(venue_id) REFERENCES venue(id),
  FOREIGN KEY(creator_id) REFERENCES sys_user(id),
  FOREIGN KEY(released_by) REFERENCES sys_user(id),
  CHECK(start_time<end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS venue_booking (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  booking_no VARCHAR(40) NOT NULL UNIQUE,
  venue_id BIGINT NOT NULL,
  application_id BIGINT NOT NULL,
  application_version INT NOT NULL,
  activity_id BIGINT,
  organizer_org_id BIGINT NOT NULL,
  creator_id BIGINT NOT NULL,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  setup_start_time DATETIME NOT NULL,
  cleanup_end_time DATETIME NOT NULL,
  participant_count INT NOT NULL,
  usage_note VARCHAR(500),
  booking_status VARCHAR(20) NOT NULL,
  confirmation_time DATETIME,
  cancel_time DATETIME,
  finish_time DATETIME,
  revision INT NOT NULL DEFAULT 1,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_occupancy(venue_id,booking_status,setup_start_time,cleanup_end_time),
  KEY idx_activity_booking(activity_id,booking_status),
  FOREIGN KEY(venue_id) REFERENCES venue(id),
  FOREIGN KEY(application_id,application_version) REFERENCES activity_application_history(application_id,revision),
  FOREIGN KEY(activity_id) REFERENCES activity(id),
  FOREIGN KEY(organizer_org_id) REFERENCES organization(id),
  FOREIGN KEY(creator_id) REFERENCES sys_user(id),
  CHECK(setup_start_time<=start_time AND start_time<end_time AND end_time<=cleanup_end_time AND participant_count>0),
  CHECK(booking_status IN ('PENDING','CONFIRMED','CANCELLED','COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS venue_booking_history (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  booking_id BIGINT NOT NULL,
  operation VARCHAR(32) NOT NULL,
  operator_id BIGINT,
  reason VARCHAR(500) NOT NULL,
  snapshot JSON NOT NULL,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(booking_id) REFERENCES venue_booking(id),
  FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
