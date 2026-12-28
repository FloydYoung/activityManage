-- v12 专业归属。先执行 v11，适用于 MySQL 8.0.22 / InnoDB。
USE activity_manage;

-- 旧版两个全局唯一键保证历史数据不重复。单条原子 DDL 同时替换约束；
-- 如有重复，新唯一索引创建失败，整个 ALTER 回滚。已迁移的表重复执行时跳过。
-- 前两项组合区分 NULL 和实际 ID（包括 0），避免 NULL 绕过唯一性。
SET @major_v12 = IF(
  EXISTS (SELECT 1 FROM information_schema.columns
          WHERE table_schema = DATABASE() AND table_name = 'major' AND column_name = 'organization_id'),
  'SELECT ''v12 already applied'' AS migration_status',
  'ALTER TABLE major
  ADD COLUMN organization_id BIGINT NULL AFTER id,
  DROP INDEX uk_major_code,
  DROP INDEX uk_major_name,
  ADD UNIQUE KEY uk_major_scope_code ((organization_id IS NULL), (IFNULL(organization_id, 0)), major_code),
  ADD UNIQUE KEY uk_major_scope_name ((organization_id IS NULL), (IFNULL(organization_id, 0)), major_name),
  ADD KEY idx_major_organization (organization_id),
  ADD CONSTRAINT fk_major_organization FOREIGN KEY (organization_id) REFERENCES organization(id) ON DELETE RESTRICT'
);
PREPARE major_v12_stmt FROM @major_v12;
EXECUTE major_v12_stmt;
DEALLOCATE PREPARE major_v12_stmt;
