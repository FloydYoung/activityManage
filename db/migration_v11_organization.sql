-- v11 高校行政组织，MySQL 8.0.16+。仅创建空表，学校由管理员创建。
USE activity_manage;

CREATE TABLE IF NOT EXISTS organization (
  id BIGINT NOT NULL AUTO_INCREMENT,
  parent_id BIGINT DEFAULT NULL,
  org_code VARCHAR(64) NOT NULL,
  org_name VARCHAR(100) NOT NULL,
  org_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark VARCHAR(500) DEFAULT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_org_code (org_code),
  -- 非学校节点返回 NULL，允许多个下级组织
  UNIQUE KEY uk_org_school ((CASE WHEN org_type = 'SCHOOL' THEN 1 ELSE NULL END)),
  KEY idx_org_parent (parent_id, sort_order, id),
  KEY idx_org_type (org_type),
  KEY idx_org_status (status),
  CONSTRAINT fk_org_parent FOREIGN KEY (parent_id) REFERENCES organization(id) ON DELETE RESTRICT,
  CONSTRAINT chk_org_status CHECK (status IN (0, 1)),
  CONSTRAINT chk_org_level CHECK (
    (org_type = 'SCHOOL' AND parent_id IS NULL) OR
    (org_type IN ('COLLEGE', 'DEPARTMENT', 'FUNCTIONAL_DEPARTMENT') AND parent_id IS NOT NULL)
  )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='高校行政组织';
