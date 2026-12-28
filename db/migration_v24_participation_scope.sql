USE activity_manage;

CREATE TABLE IF NOT EXISTS activity_application_participation_scope (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  application_id BIGINT NOT NULL,
  scope_type VARCHAR(16) NOT NULL,
  organization_id BIGINT NOT NULL,
  class_id BIGINT NULL,
  organization_name_snapshot VARCHAR(500) NOT NULL,
  target_id BIGINT GENERATED ALWAYS AS (COALESCE(class_id,organization_id)) STORED,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CHECK ((scope_type='CLASS' AND class_id IS NOT NULL) OR
         (scope_type IN ('COLLEGE','DEPARTMENT','SCHOOL') AND class_id IS NULL)),
  UNIQUE KEY uk_scope (application_id,scope_type,target_id),
  KEY idx_org (organization_id), KEY idx_class (class_id),
  FOREIGN KEY (application_id) REFERENCES activity_application(id) ON DELETE CASCADE,
  FOREIGN KEY (organization_id) REFERENCES organization(id) ON DELETE RESTRICT,
  FOREIGN KEY (class_id) REFERENCES student_class(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activity_participation_scope (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  activity_id BIGINT NOT NULL,
  scope_type VARCHAR(16) NOT NULL,
  organization_id BIGINT NOT NULL,
  class_id BIGINT NULL,
  organization_name_snapshot VARCHAR(500) NOT NULL,
  target_id BIGINT GENERATED ALWAYS AS (COALESCE(class_id,organization_id)) STORED,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CHECK ((scope_type='CLASS' AND class_id IS NOT NULL) OR
         (scope_type IN ('COLLEGE','DEPARTMENT','SCHOOL') AND class_id IS NULL)),
  UNIQUE KEY uk_scope (activity_id,scope_type,target_id),
  KEY idx_org (organization_id), KEY idx_class (class_id),
  FOREIGN KEY (activity_id) REFERENCES activity(id) ON DELETE CASCADE,
  FOREIGN KEY (organization_id) REFERENCES organization(id) ON DELETE RESTRICT,
  FOREIGN KEY (class_id) REFERENCES student_class(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SET @v24 = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
    AND table_name='registration' AND column_name='source_type'), 'SELECT 1',
    'ALTER TABLE registration ADD COLUMN source_type VARCHAR(8) NOT NULL DEFAULT ''SELF'' CHECK (source_type IN (''SELF'',''FORCED'')), ADD INDEX idx_registration_source(activity_id,source_type,status)');
PREPARE v24_stmt FROM @v24;
EXECUTE v24_stmt;
DEALLOCATE PREPARE v24_stmt;
