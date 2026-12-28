-- ============================================================
-- 迁移 v6：活动类型/标签启用停用 + 标签排序
--
-- 说明：
--   1. 现有活动类型、标签全部初始化为启用（status=1），历史数据不变；
--   2. 停用只影响后续选择，不改变已有活动类型、学生标签关系或活动技能条件；
--   3. 不修改主键、外键、student_tag、activity_skill_condition；
--   4. 本脚本为一次性迁移，不重复执行 ALTER。
-- ============================================================

ALTER TABLE activity_type
  ADD COLUMN status TINYINT NOT NULL DEFAULT 1
  COMMENT '状态:0=停用,1=启用'
  AFTER sort_order;

ALTER TABLE activity_type
  ADD INDEX idx_activity_type_status_sort (status, sort_order);

ALTER TABLE tag
  ADD COLUMN sort_order INT NOT NULL DEFAULT 0
  COMMENT '同类型展示顺序，越小越靠前'
  AFTER tag_type;

ALTER TABLE tag
  ADD COLUMN status TINYINT NOT NULL DEFAULT 1
  COMMENT '状态:0=停用,1=启用'
  AFTER sort_order;

ALTER TABLE tag
  ADD INDEX idx_tag_type_status_sort (tag_type, status, sort_order);
