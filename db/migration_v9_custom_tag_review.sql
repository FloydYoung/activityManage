-- ============================================================
-- 迁移 v9：学生自定义标签与审核状态
--
-- 1. tag 增加创建人、描述和审核状态；不删除已有标签；
-- 2. 历史标签统一标记为审核通过（review_status=1）；
-- 3. 学生自定义标签默认 status=0, review_status=0，审核通过后才进入公共启用标签库；
-- 4. 脚本可重复执行。
-- ============================================================

DROP PROCEDURE IF EXISTS migrate_custom_tag_review;
DELIMITER $$
CREATE PROCEDURE migrate_custom_tag_review()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='tag' AND COLUMN_NAME='created_by') THEN
    ALTER TABLE tag ADD COLUMN created_by BIGINT NULL COMMENT '创建用户ID；空表示系统初始化/管理员' AFTER category_id;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='tag' AND COLUMN_NAME='review_status') THEN
    ALTER TABLE tag ADD COLUMN review_status TINYINT NOT NULL DEFAULT 1
      COMMENT '0=待审核,1=审核通过,2=审核驳回' AFTER created_by;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='tag' AND COLUMN_NAME='description') THEN
    ALTER TABLE tag ADD COLUMN description VARCHAR(255) NULL COMMENT '学生提交时的补充说明' AFTER review_status;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='tag' AND INDEX_NAME='idx_tag_review_status') THEN
    ALTER TABLE tag ADD INDEX idx_tag_review_status (review_status, status);
  END IF;
END$$
DELIMITER ;
CALL migrate_custom_tag_review();
DROP PROCEDURE IF EXISTS migrate_custom_tag_review;

