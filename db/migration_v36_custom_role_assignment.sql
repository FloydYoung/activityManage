-- v36 目录角色不写入 sys_role 或登录使用的授权表。旧历史不回填。
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='role_directory' AND column_name='max_data_scope'),
 'SELECT 1','ALTER TABLE role_directory ADD COLUMN max_data_scope VARCHAR(40) NOT NULL DEFAULT ''SELF''');
PREPARE v36 FROM @ddl;
EXECUTE v36;
DEALLOCATE PREPARE v36;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='global_role_history' AND column_name='snapshot'),
 'SELECT 1','ALTER TABLE global_role_history ADD COLUMN snapshot JSON NULL');
PREPARE v36 FROM @ddl;
EXECUTE v36;
DEALLOCATE PREPARE v36;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='organization_role_history' AND column_name='snapshot'),
 'SELECT 1','ALTER TABLE organization_role_history ADD COLUMN snapshot JSON NULL');
PREPARE v36 FROM @ddl;
EXECUTE v36;
DEALLOCATE PREPARE v36;

CREATE TABLE IF NOT EXISTS custom_role_assignment (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 directory_id BIGINT NOT NULL,
 user_id BIGINT NOT NULL,
 organization_id BIGINT,
 membership_id BIGINT COMMENT '原归属标识，重新加入不能继承旧授权',
 data_scope ENUM('SELF','CURRENT_ORGANIZATION','ORGANIZATION_AND_DESCENDANTS'),
 starts_at DATETIME NOT NULL,
 ends_at DATETIME,
 enabled INT NOT NULL DEFAULT 1,
 revoked_at DATETIME,
 remark VARCHAR(200) NOT NULL DEFAULT '',
 operator_id BIGINT NOT NULL,
 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 version INT NOT NULL DEFAULT 1,
 org_key BIGINT GENERATED ALWAYS AS (IFNULL(organization_id,0)) STORED,
 live_start DATETIME GENERATED ALWAYS AS (IF(revoked_at IS NULL,starts_at,NULL)) STORED,
 UNIQUE KEY uq_assignment_start(directory_id,user_id,org_key,live_start),
 KEY idx_assignment_user(user_id,revoked_at,ends_at),
 KEY idx_assignment_org(organization_id,directory_id,ends_at),
 CONSTRAINT ck_assignment_period CHECK (ends_at IS NULL OR ends_at > starts_at),
 CONSTRAINT ck_assignment_scope CHECK (
 (organization_id IS NULL AND membership_id IS NULL AND data_scope IS NULL)
 OR (organization_id IS NOT NULL AND membership_id IS NOT NULL AND data_scope IS NOT NULL)),
 FOREIGN KEY(directory_id) REFERENCES role_directory(id),
 FOREIGN KEY(user_id) REFERENCES sys_user(id),
 FOREIGN KEY(organization_id) REFERENCES organization(id),
 FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS custom_role_assignment_history (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 assignment_id BIGINT NOT NULL,
 operator_id BIGINT NOT NULL,
 operation VARCHAR(30) NOT NULL,
 role_name VARCHAR(50) NOT NULL,
 role_code VARCHAR(50) NOT NULL,
 before_data JSON,
 after_data JSON NOT NULL,
 remark VARCHAR(200) NOT NULL,
 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
 KEY idx_assignment_history(assignment_id,id),
 FOREIGN KEY(assignment_id) REFERENCES custom_role_assignment(id),
 FOREIGN KEY(operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 按当前时间实时判定。仅用于目录和授权查询，不能并入内置身份集合。
CREATE OR REPLACE SQL SECURITY INVOKER VIEW custom_role_status AS
SELECT g.id,g.directory_id,g.user_id,g.organization_id,g.data_scope,g.starts_at,g.ends_at,
 g.enabled,g.revoked_at,g.remark,g.operator_id,g.created_at,g.updated_at,g.version,
 CASE WHEN g.revoked_at IS NOT NULL THEN 'REVOKED'
      WHEN g.ends_at<=NOW() THEN 'EXPIRED'
      WHEN g.enabled<>1 OR d.enabled<>1 OR d.deleted<>0 OR u.status<>1
        OR EXISTS(SELECT 1 FROM student s WHERE s.user_id=u.id)
        OR EXISTS(SELECT 1 FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.role_code='STUDENT')
        OR (d.scope='GLOBAL' AND g.organization_id IS NOT NULL)
        OR (d.scope='ORGANIZATION' AND (m.id IS NULL OR o.status<>1 OR FIND_IN_SET(o.org_type,d.types)=0
          OR (g.data_scope='ORGANIZATION_AND_DESCENDANTS' AND (o.org_type NOT IN ('SCHOOL','COLLEGE')
             OR d.max_data_scope<>'ORGANIZATION_AND_DESCENDANTS'))
          OR (g.data_scope='CURRENT_ORGANIZATION' AND d.max_data_scope='SELF'))) THEN 'DISABLED'
      WHEN g.starts_at>NOW() THEN 'PENDING'
      WHEN g.ends_at<=DATE_ADD(NOW(),INTERVAL 7 DAY) THEN 'EXPIRING'
      ELSE 'ACTIVE' END grant_status
 FROM custom_role_assignment g JOIN role_directory d ON d.id=g.directory_id AND d.base_id IS NULL
 JOIN sys_user u ON u.id=g.user_id
 LEFT JOIN organization o ON o.id=g.organization_id
 LEFT JOIN sys_user_organization m ON m.id=g.membership_id AND m.user_id=u.id AND m.organization_id=g.organization_id AND m.status=1;
