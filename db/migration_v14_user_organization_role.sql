-- v14 依赖 v13。不改变全局角色和登录权限。
USE activity_manage;

CREATE TABLE IF NOT EXISTS sys_user_organization_role (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  organization_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  -- 启用授权必须引用启用归属；停用授权仍需保留归属，但不要求其启用。
  required_status TINYINT GENERATED ALWAYS AS (CASE WHEN status = 1 THEN 1 ELSE NULL END) STORED,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_uor_grant (user_id, organization_id, role_id),
  KEY idx_uor_org (organization_id, status, role_id),
  KEY idx_uor_role (role_id),
  KEY idx_uor_state (user_id, organization_id, required_status),
  CONSTRAINT chk_uor_status CHECK (status IN (0,1)),
  CONSTRAINT fk_uor_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE RESTRICT,
  CONSTRAINT fk_uor_org FOREIGN KEY (organization_id) REFERENCES organization(id) ON DELETE RESTRICT,
  CONSTRAINT fk_uor_role FOREIGN KEY (role_id) REFERENCES sys_role(id) ON DELETE RESTRICT,
  CONSTRAINT fk_uor_member FOREIGN KEY (user_id, organization_id)
    REFERENCES sys_user_organization(user_id, organization_id) ON DELETE RESTRICT,
  CONSTRAINT fk_uor_active FOREIGN KEY (user_id, organization_id, required_status)
    REFERENCES sys_user_organization(user_id, organization_id, status) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='组织范围内的独立角色授权';
