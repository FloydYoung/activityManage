-- v13 依赖 v11。仅建表，不推断用户归属。MySQL 8.0.22
USE activity_manage;

CREATE TABLE IF NOT EXISTS sys_user_organization (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  organization_id BIGINT NOT NULL,
  is_primary TINYINT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_uo_member (user_id, organization_id),
  UNIQUE KEY uk_uo_primary ((CASE WHEN status = 1 AND is_primary = 1 THEN user_id ELSE NULL END)),
  KEY idx_uo_org (organization_id, status, user_id),
  KEY idx_uo_state (user_id, organization_id, status),
  CONSTRAINT chk_uo_primary CHECK (is_primary IN (0,1) AND is_primary <= status),
  CONSTRAINT chk_uo_status CHECK (status IN (0,1)),
  CONSTRAINT fk_uo_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE RESTRICT,
  CONSTRAINT fk_uo_org FOREIGN KEY (organization_id) REFERENCES organization(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='非学生用户行政组织归属';
