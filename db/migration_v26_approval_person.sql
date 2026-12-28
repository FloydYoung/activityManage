CREATE TABLE IF NOT EXISTS approval_person (
 organization_id BIGINT NOT NULL, user_id BIGINT NOT NULL, enabled TINYINT NOT NULL, special TINYINT NOT NULL,
 expires DATETIME NULL, operator_id BIGINT NOT NULL, updated DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
 PRIMARY KEY(organization_id,user_id), INDEX idx_person_expiry(expires),
 FOREIGN KEY(organization_id) REFERENCES organization(id), FOREIGN KEY(user_id) REFERENCES sys_user(id),
 FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE OR REPLACE SQL SECURITY INVOKER VIEW approval_staff AS
 SELECT m.organization_id,m.user_id,COALESCE(NULLIF(u.real_name,''),u.username) displayName,
 p.expires,COALESCE(p.special,0) special,
 CASE WHEN u.status<>1 OR m.status<>1 OR g.status<>1 OR o.status<>1 THEN '人员或授权停用'
 WHEN EXISTS(SELECT 1 FROM sys_user_role ur JOIN sys_role sr ON sr.id=ur.role_id WHERE ur.user_id=u.id AND sr.role_code='STUDENT') THEN '学生身份'
 WHEN p.enabled=0 THEN '已撤销' WHEN p.expires<=NOW() THEN '授权过期' ELSE '有效' END validity
 FROM sys_user_organization m JOIN sys_user u ON u.id=m.user_id JOIN organization o ON o.id=m.organization_id
 JOIN sys_user_organization_role g ON g.organization_id=o.id AND g.user_id=u.id
 JOIN sys_role r ON r.id=g.role_id AND r.role_code='ADMIN'
 LEFT JOIN approval_person p ON p.organization_id=o.id AND p.user_id=u.id;
