CREATE TABLE IF NOT EXISTS organization_role_history (
 id BIGINT AUTO_INCREMENT PRIMARY KEY, organization_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL, operator_id BIGINT NOT NULL,
 old_role BIGINT, old_status TINYINT, new_role BIGINT, new_status TINYINT,
 created DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_history_org(organization_id,id), INDEX idx_history_user(user_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
