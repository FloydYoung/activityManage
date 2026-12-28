-- ============================================================
-- 迁移 v7：报名取消原因支持 500 字
--
-- 背景：
--   registration.cancel_reason 原为 VARCHAR(200)，但代取消报名 DTO/Service
--   允许最长 500 字。输入 201~500 字时会在数据库层触发 Data too long。
--
-- 说明：
--   1. 仅扩大字段长度，不修改任何业务数据、索引或外键；
--   2. 已有取消原因原样保留；
--   3. 本脚本为一次性迁移，请在 activity_manage 库手动执行，不要重复执行。
-- ============================================================

USE activity_manage;

ALTER TABLE registration
  MODIFY COLUMN cancel_reason VARCHAR(500) NULL DEFAULT NULL
  COMMENT '取消原因(学生取消/管理员代取消/延期冲突自动取消)';
