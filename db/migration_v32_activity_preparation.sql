CREATE TABLE IF NOT EXISTS activity_preparation (
  activity_id BIGINT NOT NULL PRIMARY KEY,
  revision INT NOT NULL,
  items JSON NOT NULL,
  confirmed_at DATETIME NULL,
  updated_by BIGINT NOT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_preparation_actor(updated_by),
  FOREIGN KEY(activity_id) REFERENCES activity(id) ON DELETE RESTRICT,
  FOREIGN KEY(updated_by) REFERENCES sys_user(id) ON DELETE RESTRICT,
  CHECK(JSON_TYPE(items)='ARRAY' AND revision>0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
