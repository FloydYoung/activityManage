-- 历史授权继续长期有效。只记录迁移后发生的操作。
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='sys_user_organization_role' AND column_name='expires_at'),
 'SELECT 1','ALTER TABLE sys_user_organization_role ADD COLUMN expires_at DATETIME NULL');
PREPARE role_stmt FROM @ddl;
EXECUTE role_stmt;
DEALLOCATE PREPARE role_stmt;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='organization_role_history' AND column_name='old_expires_at'),
 'SELECT 1','ALTER TABLE organization_role_history ADD COLUMN old_expires_at DATETIME NULL');
PREPARE role_stmt FROM @ddl;
EXECUTE role_stmt;
DEALLOCATE PREPARE role_stmt;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='organization_role_history' AND column_name='new_expires_at'),
 'SELECT 1','ALTER TABLE organization_role_history ADD COLUMN new_expires_at DATETIME NULL');
PREPARE role_stmt FROM @ddl;
EXECUTE role_stmt;
DEALLOCATE PREPARE role_stmt;

CREATE TABLE IF NOT EXISTS global_role_history (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 user_id BIGINT NOT NULL, role_id BIGINT NOT NULL, operator_id BIGINT NOT NULL,
 operation VARCHAR(12) NOT NULL, created DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 INDEX idx_global_history_user(user_id,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE OR REPLACE SQL SECURITY INVOKER VIEW approval_staff AS
 SELECT m.organization_id,m.user_id,COALESCE(NULLIF(u.real_name,''),u.username) displayName,
 p.expires,COALESCE(p.special,0) special,
 CASE WHEN u.status<>1 OR m.status<>1 OR g.status<>1 OR o.status<>1 THEN '人员或授权停用'
 WHEN EXISTS(SELECT 1 FROM sys_user_role ur JOIN sys_role sr ON sr.id=ur.role_id WHERE ur.user_id=u.id AND sr.role_code='STUDENT') THEN '学生身份'
 WHEN p.enabled=0 THEN '已撤销' WHEN g.expires_at<=NOW() OR p.expires<=NOW() THEN '授权过期' ELSE '有效' END validity
 FROM sys_user_organization m JOIN sys_user u ON u.id=m.user_id JOIN organization o ON o.id=m.organization_id
 JOIN sys_user_organization_role g ON g.organization_id=o.id AND g.user_id=u.id
 JOIN sys_role r ON r.id=g.role_id AND r.role_code='ADMIN'
 LEFT JOIN approval_person p ON p.organization_id=o.id AND p.user_id=u.id;
