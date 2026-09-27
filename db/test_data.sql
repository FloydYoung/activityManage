-- ============================================================
-- 开发测试数据（仅用于本地开发与多角色联调，不属于正式初始化数据）
--
-- 说明：
--   1. 本文件与 init_data.sql 分离，正式环境不得执行本文件。
--   2. 三个测试账号密码均为 admin123（与 admin 相同，仅便于本地开发）。
--   3. 密码哈希与 admin 复用同一 BCrypt 值。
--   4. 语句使用 INSERT IGNORE，可重复执行不报错。
-- ============================================================

USE activity_manage;

-- 测试账号
INSERT IGNORE INTO sys_user (username, password, real_name, status) VALUES
('student1', '$2b$10$9dK.PA/SQp.q/UHWf58T6eifPkaUgHf.Y58aZ33JMNceUCRi2Rkay', '测试学生', 1),
('owner1',  '$2b$10$9dK.PA/SQp.q/UHWf58T6eifPkaUgHf.Y58aZ33JMNceUCRi2Rkay', '测试负责人', 1);

-- 测试账号角色绑定
INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id FROM sys_user u, sys_role r
WHERE u.username = 'student1' AND r.role_code = 'STUDENT';

INSERT IGNORE INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id FROM sys_user u, sys_role r
WHERE u.username = 'owner1' AND r.role_code = 'ACTIVITY_OWNER';
