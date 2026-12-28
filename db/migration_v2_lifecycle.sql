-- ============================================================
-- 迁移脚本：活动全生命周期 / 延期待确认 / 变更历史 / 站内通知
-- 适用库：activity_manage（MySQL 8.0.22）
-- 执行顺序：本文件按从上到下的顺序一次性执行。
--
-- 说明：
--   1. 本脚本只做增量变更，不删除任何表、不清理业务数据。
--   2. 执行前请先备份 activity / registration 两张表。
--   3. 当前库的 CHECK 约束名已核对：chk_reg_status / chk_activity_status。
--   4. 脚本不负责写入业务数据；历史报名保持原有 status=0/1 语义不变。
-- ============================================================

USE activity_manage;

-- ------------------------------------------------------------
-- 1. 报名状态扩展：新增 2=待确认（活动延期后需学生确认）
--    0=已取消 1=已报名 2=待确认
--    待确认不占用有效名额：人数统计仍只统计 status=1。
-- ------------------------------------------------------------
ALTER TABLE registration DROP CHECK chk_reg_status;
ALTER TABLE registration
  ADD CONSTRAINT chk_reg_status CHECK (status IN (0, 1, 2));

-- 取消原因：区分「学生主动取消」与「延期后课程冲突系统自动取消」
ALTER TABLE registration
  ADD COLUMN cancel_reason VARCHAR(200) DEFAULT NULL COMMENT '取消原因(学生取消/延期冲突自动取消)' AFTER cancel_time;

-- 待确认报名被学生确认继续参加的时间
ALTER TABLE registration
  ADD COLUMN confirm_time DATETIME DEFAULT NULL COMMENT '确认继续参加时间' AFTER cancel_reason;

-- ------------------------------------------------------------
-- 2. 活动状态扩展：新增 6=已归档
--    0=草稿 1=待审核 2=已发布 3=进行中 4=已结束 5=已取消 6=已归档
-- ------------------------------------------------------------
ALTER TABLE activity DROP CHECK chk_activity_status;
ALTER TABLE activity
  ADD CONSTRAINT chk_activity_status CHECK (status BETWEEN 0 AND 6);

ALTER TABLE activity
  ADD COLUMN archive_time DATETIME DEFAULT NULL COMMENT '归档时间' AFTER cancel_reason;

-- ------------------------------------------------------------
-- 3. 活动变更历史（延期 / 关键信息变更 / 取消 / 归档 / 签到修正）
--    一条操作可产生多条记录，用 batch_no 归组。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS activity_change_log (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '变更记录ID',
  activity_id BIGINT       NOT NULL COMMENT '活动ID',
  batch_no    VARCHAR(40)  NOT NULL COMMENT '同一次操作的批次号',
  change_type VARCHAR(30)  NOT NULL COMMENT '变更类型:POSTPONE/KEY_CHANGE/CANCEL/ARCHIVE/ATTENDANCE_CORRECTION',
  field_name  VARCHAR(50)  DEFAULT NULL COMMENT '变更字段(关键信息变更时使用)',
  old_value   VARCHAR(1000) DEFAULT NULL COMMENT '变更前值',
  new_value   VARCHAR(1000) DEFAULT NULL COMMENT '变更后值',
  reason      VARCHAR(500) NOT NULL COMMENT '操作原因',
  operator_id BIGINT       NOT NULL COMMENT '操作人ID',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (id),
  KEY idx_acl_activity (activity_id, id),
  KEY idx_acl_batch (batch_no),
  CONSTRAINT fk_acl_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_acl_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动变更历史表';

-- ------------------------------------------------------------
-- 4. 站内通知
--    biz_type/biz_id 关联业务对象（ACTIVITY / REGISTRATION）。
--    read_status：0=未读 1=已读。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_notice (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '通知ID',
  user_id     BIGINT       NOT NULL COMMENT '接收用户ID',
  notice_type VARCHAR(40)  NOT NULL COMMENT '通知类型',
  title       VARCHAR(200) NOT NULL COMMENT '标题',
  content     VARCHAR(1000) NOT NULL COMMENT '内容',
  biz_type    VARCHAR(30)  DEFAULT NULL COMMENT '关联业务类型:ACTIVITY/REGISTRATION',
  biz_id      BIGINT       DEFAULT NULL COMMENT '关联业务ID',
  read_status TINYINT      NOT NULL DEFAULT 0 COMMENT '已读状态:0=未读,1=已读',
  read_time   DATETIME     DEFAULT NULL COMMENT '已读时间',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_notice_user (user_id, read_status, id),
  KEY idx_notice_biz (biz_type, biz_id),
  CONSTRAINT fk_notice_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
  CONSTRAINT chk_notice_read CHECK (read_status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站内通知表';
