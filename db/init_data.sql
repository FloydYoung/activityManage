-- ============================================================
-- 信工学院活动综合管理系统  初始化基础数据
-- ============================================================

USE activity_manage;

-- 1. 角色
INSERT INTO sys_role (role_code, role_name, description) VALUES
('STUDENT',        '学生',       '使用微信小程序参与活动的学生'),
('ACTIVITY_OWNER', '活动负责人', '创建和管理活动的负责人'),
('ADMIN',          '学院管理员', '审核活动、管理组织和用户的学院管理员');

-- 2. 活动类型（示例，正式类型待业务确认）
INSERT INTO activity_type (type_code, type_name, sort_order) VALUES
('LECTURE',     '学术讲座', 1),
('SPORTS',      '文体活动', 2),
('VOLUNTEER',   '志愿服务', 3),
('COMPETITION', '学科竞赛', 4),
('OTHER',       '其他',     5);

-- 3. 基础标签（示例，正式标签字典待业务确认）
INSERT INTO tag (tag_name, tag_type) VALUES
('运动', 1), ('音乐', 1), ('摄影', 1), ('阅读', 1), ('编程', 1), ('志愿服务', 1),
('编程', 2), ('摄影', 2), ('演讲', 2), ('写作', 2), ('平面设计', 2), ('数据分析', 2);

-- 4. 初始管理员账号（明文密码: admin123）
INSERT INTO sys_user (username, password, real_name, status) VALUES
('admin', '$2b$10$9dK.PA/SQp.q/UHWf58T6eifPkaUgHf.Y58aZ33JMNceUCRi2Rkay', '系统管理员', 1);

-- 5. 管理员角色绑定
INSERT INTO sys_user_role (user_id, role_id)
SELECT u.id, r.id FROM sys_user u, sys_role r
WHERE u.username = 'admin' AND r.role_code = 'ADMIN';
