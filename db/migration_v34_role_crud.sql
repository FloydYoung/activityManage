CREATE TABLE IF NOT EXISTS role_directory (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 scope ENUM('GLOBAL','ORGANIZATION') NOT NULL,
 base_id BIGINT NULL,
 code VARCHAR(50) NOT NULL,
 name VARCHAR(50) NOT NULL,
 description VARCHAR(200),
 types VARCHAR(100) NOT NULL DEFAULT '',
 sort_order INT NOT NULL DEFAULT 0,
 enabled INT NOT NULL DEFAULT 1,
 deleted INT NOT NULL DEFAULT 0,
 version INT NOT NULL DEFAULT 1,
 creator BIGINT, updater BIGINT, created DATETIME, updated DATETIME,
 UNIQUE KEY directory_code(scope,code),
 UNIQUE KEY directory_name(scope,name),
 UNIQUE KEY directory_base(scope,base_id),
 FOREIGN KEY (base_id) REFERENCES sys_role(id),
 FOREIGN KEY (creator) REFERENCES sys_user(id),
 FOREIGN KEY (updater) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS role_directory_history (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 directory_id BIGINT NOT NULL, actor BIGINT NOT NULL,
 operation VARCHAR(100) NOT NULL, created DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 before_data JSON, after_data JSON NOT NULL,
 FOREIGN KEY (directory_id) REFERENCES role_directory(id),
 FOREIGN KEY (actor) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT d.kind,r.id,r.role_code,d.title,d.info,
 IF(d.kind='GLOBAL','','SCHOOL,COLLEGE,DEPARTMENT,FUNCTIONAL_DEPARTMENT'),r.create_time
FROM sys_role r JOIN (
 SELECT 'GLOBAL' kind,'ADMIN' token,'平台系统管理员' title,'维护组织、账号、角色及平台规则' info
 UNION ALL SELECT 'GLOBAL','ACTIVITY_OWNER','活动负责人','结合组织授权管理本人负责的活动'
 UNION ALL SELECT 'GLOBAL','STUDENT','学生','通过小程序参加活动，与学籍关联'
 UNION ALL SELECT 'ORGANIZATION','ADMIN','组织管理员','在授权组织范围内管理活动及审批'
 UNION ALL SELECT 'ORGANIZATION','FINANCE_APPROVER','财务审批人员','经费、预算调整、采购及报销审批'
 UNION ALL SELECT 'ORGANIZATION','FINANCE_MANAGER','财务管理人员','拨付、核销、台账及结算'
) d ON d.token=r.role_code
WHERE NOT EXISTS (SELECT 1 FROM role_directory x WHERE x.scope=d.kind AND x.base_id=r.id);
