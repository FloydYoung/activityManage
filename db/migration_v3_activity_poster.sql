-- ============================================================
-- 迁移 v3：活动海报（activity.poster_file_id）
--
-- 说明：
--   1. 每个活动最多一张主海报，允许为空；海报是活动的宣传图，
--      与 activity_result（活动成果照片）是两套独立数据，互不共用记录。
--   2. 只新增可空列 + 唯一索引 + 外键，不修改、不删除任何现有业务数据。
--   3. 属于增量迁移脚本，不在生产库执行；本地/测试环境按需显式执行一次。
--   4. 唯一索引保证同一张海报文件只能挂在一个活动上；
--      MySQL 唯一索引允许多行 NULL，因此「无海报」的活动不受影响。
-- ============================================================

ALTER TABLE activity
  ADD COLUMN poster_file_id BIGINT NULL COMMENT '活动海报文件ID(sys_file.id)，空=未设置海报'
  AFTER archive_time;

ALTER TABLE activity
  ADD UNIQUE KEY uk_activity_poster_file (poster_file_id);

ALTER TABLE activity
  ADD CONSTRAINT fk_activity_poster
  FOREIGN KEY (poster_file_id) REFERENCES sys_file (id);
