-- v15 活动组织关联，MySQL 8.0.22。仅创建空表，已有活动保留原样。
USE activity_manage;

CREATE TABLE IF NOT EXISTS activity_organization (
  id BIGINT NOT NULL AUTO_INCREMENT,
  activity_id BIGINT NOT NULL,
  organization_id BIGINT NOT NULL,
  organization_role VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ao_member (activity_id, organization_id),
  UNIQUE KEY uk_ao_host ((CASE WHEN organization_role = 'HOST' THEN activity_id ELSE NULL END)),
  KEY idx_ao_activity_role (activity_id, organization_role),
  KEY idx_ao_organization (organization_id, activity_id),
  CONSTRAINT chk_ao_role CHECK (organization_role IN ('HOST', 'UNDERTAKING')),
  CONSTRAINT fk_ao_activity FOREIGN KEY (activity_id) REFERENCES activity(id) ON DELETE RESTRICT,
  CONSTRAINT fk_ao_org FOREIGN KEY (organization_id) REFERENCES organization(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动主办和承办组织';
