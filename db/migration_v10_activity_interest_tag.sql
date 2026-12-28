-- ============================================================
-- 迁移 v10：活动兴趣标签关联
--
-- 活动兴趣标签用于描述活动主题适合哪些学生兴趣，独立于：
--   student_tag（学生个人标签）
--   activity_skill_condition（活动报名技能条件）
--
-- 仅新增关系表，不修改任何现有标签、学生标签或活动数据；
-- 脚本可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS activity_interest_tag (
  activity_id BIGINT NOT NULL COMMENT '活动ID',
  tag_id      BIGINT NOT NULL COMMENT '兴趣标签ID（tag.tag_type=1）',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (activity_id, tag_id),
  KEY idx_ait_tag_id (tag_id),
  CONSTRAINT fk_ait_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_ait_tag      FOREIGN KEY (tag_id)      REFERENCES tag(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动兴趣标签关联表';
