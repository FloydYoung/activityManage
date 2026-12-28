-- 高校学生活动管理系统 · v43 全新安装基线 · MySQL 8.0.22
-- 仅在已选定的空库中以 mysql 批处理模式执行。遇错即停，禁止 --force。
-- 禁止在已有库重放。已有库按版本增量升级。保留现有字符排序规则。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET @baseline_check = IF(DATABASE() IS NOT NULL AND @@FOREIGN_KEY_CHECKS=1
 AND NOT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE())
 AND NOT EXISTS (SELECT 1 FROM information_schema.routines WHERE routine_schema=DATABASE())
 AND NOT EXISTS (SELECT 1 FROM information_schema.events WHERE event_schema=DATABASE()),
 'SELECT DATABASE() AS empty_target', 'ABORT__EMPTY_DATABASE_AND_ENABLED_FOREIGN_KEYS_REQUIRED');
PREPARE baseline_guard FROM @baseline_check;
EXECUTE baseline_guard;
DEALLOCATE PREPARE baseline_guard;
ALTER DATABASE CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE `activity_fund_approval_rule` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '财务审批路线配置：主键',
  `definition` json NOT NULL COMMENT '财务审批路线配置：经费、预算调整及费用审批组织路线规则',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '财务审批路线配置：更新时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='财务审批路线配置';

CREATE TABLE `activity_type` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动类型表：主键',
  `type_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '类型编码',
  `type_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '类型名称',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '排序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态:0=停用,1=启用',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_type_code` (`type_code`),
  UNIQUE KEY `uk_type_name` (`type_name`),
  KEY `idx_activity_type_status_sort` (`status`,`sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动类型表';

CREATE TABLE `business_exception` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '业务异常识别及处置状态：主键',
  `exception_code` varchar(48) NOT NULL COMMENT '业务异常识别及处置状态：异常规则编码',
  `business_type` varchar(40) NOT NULL COMMENT '业务异常识别及处置状态：异常关联业务类别',
  `business_id` bigint NOT NULL COMMENT '业务异常识别及处置状态：关联业务主键',
  `activity_id` bigint DEFAULT NULL COMMENT '业务异常识别及处置状态：正式活动',
  `organization_id` bigint DEFAULT NULL COMMENT '业务异常识别及处置状态：关联组织',
  `responsible_user_id` bigint DEFAULT NULL COMMENT '业务异常识别及处置状态：负责处理的用户',
  `node_org` bigint DEFAULT NULL COMMENT '业务异常识别及处置状态：审批节点组织',
  `allow_global` tinyint NOT NULL DEFAULT '0' COMMENT '业务异常识别及处置状态：是否允许全局管理员例外办理',
  `severity` varchar(16) NOT NULL COMMENT '业务异常识别及处置状态：紧急程度（NORMAL普通、URGENT紧急）',
  `exception_title` varchar(100) NOT NULL COMMENT '业务异常识别及处置状态：异常标题',
  `subject` varchar(255) NOT NULL COMMENT '业务异常识别及处置状态：业务对象摘要',
  `exception_description` varchar(500) NOT NULL COMMENT '业务异常识别及处置状态：异常原因说明',
  `deadline` datetime DEFAULT NULL COMMENT '业务异常识别及处置状态：办理截止时间',
  `first_detected_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '业务异常识别及处置状态：首次检测时间',
  `last_detected_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '业务异常识别及处置状态：最近检测时间',
  `status` enum('PENDING','PROCESSING','RESOLVED','IGNORED') NOT NULL DEFAULT 'PENDING' COMMENT '业务异常识别及处置状态：处置进度：PENDING待处理、PROCESSING处理中、RESOLVED已解决、IGNORED已忽略',
  `present` tinyint NOT NULL DEFAULT '1' COMMENT '业务异常识别及处置状态：本轮是否仍存在异常',
  `marker` varchar(100) NOT NULL COMMENT '业务异常识别及处置状态：异常去重标记',
  `scan_token` char(36) NOT NULL COMMENT '业务异常识别及处置状态：本轮扫描标记',
  `revision` int NOT NULL DEFAULT '1' COMMENT '业务异常识别及处置状态：业务修订版本',
  `notify_due` tinyint NOT NULL DEFAULT '1' COMMENT '业务异常识别及处置状态：是否待发送提醒',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_exception_business` (`exception_code`,`business_id`),
  KEY `idx_exception_org` (`organization_id`,`status`),
  KEY `idx_exception_node` (`node_org`,`status`),
  KEY `idx_exception_user` (`responsible_user_id`,`status`),
  KEY `idx_exception_activity` (`activity_id`),
  KEY `idx_exception_scan` (`exception_code`,`present`,`scan_token`),
  KEY `idx_exception_status` (`status`,`severity`,`first_detected_time`),
  KEY `idx_exception_notice` (`notify_due`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务异常识别及处置状态';

CREATE TABLE `business_exception_config` (
  `id` int NOT NULL COMMENT '业务异常扫描阈值：主键',
  `approval_hours` int DEFAULT NULL COMMENT '业务异常扫描阈值：审批超时阈值（小时）',
  `lead_hours` int NOT NULL DEFAULT '24' COMMENT '业务异常扫描阈值：提前提醒时长（小时）',
  `budget_percent` int NOT NULL DEFAULT '80' COMMENT '业务异常扫描阈值：预算预警比例（百分数）',
  `archive_hours` int NOT NULL DEFAULT '168' COMMENT '业务异常扫描阈值：归档超时阈值（小时）',
  PRIMARY KEY (`id`),
  CONSTRAINT `business_exception_config_chk_1` CHECK (((`approval_hours` is null) or (`approval_hours` > 0))),
  CONSTRAINT `business_exception_config_chk_2` CHECK ((`lead_hours` > 0)),
  CONSTRAINT `business_exception_config_chk_3` CHECK ((`budget_percent` between 1 and 100)),
  CONSTRAINT `business_exception_config_chk_4` CHECK ((`archive_hours` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务异常扫描阈值';

CREATE TABLE `campus` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '校区：主键',
  `code` varchar(64) NOT NULL COMMENT '校区：业务编码',
  `name` varchar(100) NOT NULL COMMENT '校区：显示名称',
  `address` varchar(200) DEFAULT NULL COMMENT '校区：所在地址',
  `description` varchar(500) DEFAULT NULL COMMENT '校区：用途说明',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '校区：启用状态：1启用、0停用',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '校区：展示或匹配顺序',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '校区：创建时间',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '校区：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `code` (`code`),
  UNIQUE KEY `name` (`name`),
  CONSTRAINT `ck_campus_enabled` CHECK ((`status` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='校区';

CREATE TABLE `function_permission` (
  `code` varchar(80) NOT NULL COMMENT '功能权限字典及依赖：业务编码',
  `parent_code` varchar(80) DEFAULT NULL COMMENT '功能权限字典及依赖：上级功能权限编码，关联function_permission',
  `title` varchar(80) NOT NULL COMMENT '功能权限字典及依赖：业务标题',
  `kind` enum('MODULE','PAGE','ACTION') NOT NULL COMMENT '功能权限字典及依赖：权限层级：MODULE模块、PAGE页面、ACTION操作',
  `scope` enum('GLOBAL','ORGANIZATION','BOTH') NOT NULL COMMENT '功能权限字典及依赖：可用作用域：GLOBAL全局、ORGANIZATION组织、BOTH两者',
  `builtin_roles` varchar(200) NOT NULL COMMENT '功能权限字典及依赖：适用内置角色编码集合',
  `requirement` varchar(255) NOT NULL COMMENT '功能权限字典及依赖：权限依赖条件',
  `is_sensitive` int NOT NULL COMMENT '功能权限字典及依赖：是否敏感操作',
  `configurable` int NOT NULL COMMENT '功能权限字典及依赖：是否允许动态配置',
  `enabled` int NOT NULL DEFAULT '1' COMMENT '功能权限字典及依赖：是否启用（1是、0否）',
  `sort_order` int NOT NULL COMMENT '功能权限字典及依赖：展示或匹配顺序',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '功能权限字典及依赖：操作时间',
  `updated` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '功能权限字典及依赖：最后修改时间',
  PRIMARY KEY (`code`),
  KEY `parent_code` (`parent_code`),
  CONSTRAINT `function_permission_ibfk_1` FOREIGN KEY (`parent_code`) REFERENCES `function_permission` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='功能权限字典及依赖';


CREATE TABLE `role_assignment_history` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户角色授权变更审计：主键',
  `kind` enum('GLOBAL','ORG','CUSTOM_GLOBAL','CUSTOM_ORG') NOT NULL COMMENT '用户角色授权变更审计：授权来源：GLOBAL全局内置、ORG组织内置、CUSTOM_GLOBAL全局自定义、CUSTOM_ORG组织自定义',
  `legacy_source` enum('GLOBAL','ORG','CUSTOM') DEFAULT NULL COMMENT '用户角色授权变更审计：原历史来源：GLOBAL全局、ORG组织、CUSTOM自定义',
  `legacy_id` bigint DEFAULT NULL COMMENT '用户角色授权变更审计：原来源内历史主键',
  `assignment_id` bigint DEFAULT NULL COMMENT '事件发生时的统一授权ID，内置旧历史无可靠ID时留空',
  `user_id` bigint NOT NULL COMMENT '用户角色授权变更审计：关联用户',
  `directory_id` bigint DEFAULT NULL COMMENT '用户角色授权变更审计：授权角色目录',
  `organization_id` bigint DEFAULT NULL COMMENT '用户角色授权变更审计：关联组织',
  `operator_id` bigint NOT NULL COMMENT '用户角色授权变更审计：操作用户',
  `operation` varchar(30) NOT NULL COMMENT '用户角色授权变更审计：实际授权操作原始编码，归类见action_type',
  `old_role` bigint DEFAULT NULL COMMENT '内置角色原base_id',
  `new_role` bigint DEFAULT NULL COMMENT '内置角色新base_id',
  `old_status` tinyint DEFAULT NULL COMMENT '用户角色授权变更审计：原启用状态（1启用、0停用）',
  `new_status` tinyint DEFAULT NULL COMMENT '用户角色授权变更审计：新启用状态（1启用、0停用）',
  `old_expires_at` datetime DEFAULT NULL COMMENT '用户角色授权变更审计：变更前授权到期时间',
  `new_expires_at` datetime DEFAULT NULL COMMENT '用户角色授权变更审计：变更后授权到期时间',
  `snapshot` json DEFAULT NULL COMMENT '保留原始快照，新事件记录身份及组织名称',
  `role_name` varchar(50) DEFAULT NULL COMMENT '用户角色授权变更审计：授权时角色名称快照',
  `role_code` varchar(50) DEFAULT NULL COMMENT '用户角色授权变更审计：授权时角色编码',
  `before_data` json DEFAULT NULL COMMENT '用户角色授权变更审计：变更前的范围、期限或配置快照',
  `after_data` json DEFAULT NULL COMMENT '用户角色授权变更审计：变更后的范围、期限或配置快照',
  `remark` text COMMENT '用户角色授权变更审计：业务备注',
  `created` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '用户角色授权变更审计：操作时间',
  `action_type` varchar(30) GENERATED ALWAYS AS ((case when (`operation` in (_utf8mb4'GRANT',_utf8mb4'BATCH_GRANT',_utf8mb4'ASSIGN')) then _utf8mb4'GRANT' when (`operation` in (_utf8mb4'REVOKE',_utf8mb4'REMOVE')) then _utf8mb4'REVOKE' when (`operation` in (_utf8mb4'ENABLE',_utf8mb4'RESTORE')) then _utf8mb4'ENABLE' when (`operation` = _utf8mb4'DISABLE') then _utf8mb4'DISABLE' when (not((json_extract(`before_data`,_utf8mb4'$.dataScope') <=> json_extract(`after_data`,_utf8mb4'$.dataScope')))) then _utf8mb4'UPDATE_SCOPE' when ((not((`old_expires_at` <=> `new_expires_at`))) or (not((json_extract(`before_data`,_utf8mb4'$.startsAt') <=> json_extract(`after_data`,_utf8mb4'$.startsAt')))) or (not((json_extract(`before_data`,_utf8mb4'$.endsAt') <=> json_extract(`after_data`,_utf8mb4'$.endsAt'))))) then _utf8mb4'UPDATE_VALIDITY' else _utf8mb4'UPDATE' end)) VIRTUAL COMMENT '用户角色授权变更审计：归一化动作：GRANT授权、REVOKE撤销、ENABLE恢复、DISABLE停用、UPDATE_SCOPE范围、UPDATE_VALIDITY期限、UPDATE其他',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_history_origin` (`legacy_source`,`legacy_id`),
  KEY `idx_history_time` (`created`,`id`),
  KEY `idx_history_user` (`user_id`,`created`,`id`),
  KEY `idx_history_org` (`organization_id`,`created`,`id`),
  KEY `idx_history_role` (`directory_id`,`created`,`id`),
  KEY `idx_history_assignment` (`assignment_id`,`created`,`id`),
  CONSTRAINT `ck_history_origin` CHECK (((`legacy_source` is null) = (`legacy_id` is null)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户角色授权变更审计';

CREATE TABLE `organization` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '高校行政组织：主键',
  `parent_id` bigint DEFAULT NULL COMMENT '高校行政组织：上级组织，关联organization',
  `org_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '高校行政组织：组织编码',
  `org_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '高校行政组织：组织名称',
  `org_type` varchar(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '高校行政组织：组织类型：SCHOOL学校、COLLEGE学院、DEPARTMENT系、FUNCTIONAL_DEPARTMENT校级职能部门',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '高校行政组织：展示或匹配顺序',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1启用 0停用',
  `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '高校行政组织：业务备注',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '高校行政组织：创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '高校行政组织：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_org_code` (`org_code`),
  UNIQUE KEY `uk_org_school` (((case when (`org_type` = _ascii'SCHOOL') then 1 else NULL end))),
  KEY `idx_org_parent` (`parent_id`,`sort_order`,`id`),
  KEY `idx_org_type` (`org_type`),
  KEY `idx_org_status` (`status`),
  CONSTRAINT `fk_org_parent` FOREIGN KEY (`parent_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_org_level` CHECK ((((`org_type` = _ascii'SCHOOL') and (`parent_id` is null)) or ((`org_type` in (_ascii'COLLEGE',_ascii'DEPARTMENT',_ascii'FUNCTIONAL_DEPARTMENT')) and (`parent_id` is not null)))),
  CONSTRAINT `chk_org_status` CHECK ((`status` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='高校行政组织';


CREATE TABLE `sys_user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '系统用户表：主键',
  `username` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '登录账号',
  `password` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '密码(BCrypt哈希)',
  `real_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '真实姓名',
  `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '手机号',
  `email` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '邮箱',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态:0=禁用,1=启用',
  `must_change_password` tinyint NOT NULL DEFAULT '0' COMMENT '系统用户表：首次登录或管理员重置后是否必须修改密码（1是、0否）',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户表';

CREATE TABLE `tag_category` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '学生标签一级分类：主键',
  `category_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '分类名称',
  `tag_type` tinyint NOT NULL COMMENT '1=兴趣,2=技能',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '展示顺序',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '学生标签一级分类：创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '学生标签一级分类：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tag_category_type_name` (`tag_type`,`category_name`),
  KEY `idx_tag_category_type_sort` (`tag_type`,`sort_order`),
  CONSTRAINT `chk_tag_category_type` CHECK ((`tag_type` in (1,2)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生标签一级分类';

CREATE TABLE `venue_type` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '场地分类：主键',
  `code` varchar(64) NOT NULL COMMENT '场地分类：业务编码',
  `name` varchar(100) NOT NULL COMMENT '场地分类：显示名称',
  `address` varchar(200) DEFAULT NULL COMMENT '场地分类：所在地址',
  `description` varchar(500) DEFAULT NULL COMMENT '场地分类：用途说明',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '场地分类：启用状态：1启用、0停用',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '场地分类：展示或匹配顺序',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '场地分类：创建时间',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '场地分类：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `code` (`code`),
  UNIQUE KEY `name` (`name`),
  CONSTRAINT `ck_venue_type_enabled` CHECK ((`status` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场地分类';

CREATE TABLE `activity_acceptance_rule` (
  `type_id` bigint NOT NULL COMMENT '按活动类型配置的成果验收与归档规则：类型标识，关联activity_type',
  `school_review` tinyint NOT NULL DEFAULT '0' COMMENT '按活动类型配置的成果验收与归档规则：是否需要校级复核',
  `extra_org` bigint DEFAULT NULL COMMENT '按活动类型配置的成果验收与归档规则：追加验收组织，关联organization',
  `require_close` tinyint NOT NULL DEFAULT '1' COMMENT '按活动类型配置的成果验收与归档规则：财务结算要求配置',
  `org_archive` tinyint NOT NULL DEFAULT '0' COMMENT '按活动类型配置的成果验收与归档规则：是否允许组织办理归档',
  PRIMARY KEY (`type_id`),
  KEY `extra_org` (`extra_org`),
  CONSTRAINT `activity_acceptance_rule_ibfk_1` FOREIGN KEY (`type_id`) REFERENCES `activity_type` (`id`),
  CONSTRAINT `activity_acceptance_rule_ibfk_2` FOREIGN KEY (`extra_org`) REFERENCES `organization` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='按活动类型配置的成果验收与归档规则';

CREATE TABLE `activity_approval_rule` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '立项审批路线及适用条件：主键',
  `rule_name` varchar(100) NOT NULL COMMENT '立项审批路线及适用条件：规则名称',
  `organization_type` varchar(32) NOT NULL COMMENT '立项审批路线及适用条件：适用主办组织类型',
  `activity_type_id` bigint DEFAULT NULL COMMENT '立项审批路线及适用条件：活动类型，关联activity_type',
  `min_budget` decimal(18,2) NOT NULL COMMENT '立项审批路线及适用条件：适用预算下限（元）',
  `max_budget` decimal(18,2) DEFAULT NULL COMMENT '立项审批路线及适用条件：适用预算上限（元）',
  `enabled` tinyint NOT NULL COMMENT '立项审批路线及适用条件：是否启用（1是、0否）',
  `sort_order` int NOT NULL COMMENT '立项审批路线及适用条件：展示或匹配顺序',
  `definition` json NOT NULL COMMENT '立项审批路线及适用条件：规则匹配条件和审批步骤配置',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '立项审批路线及适用条件：创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '立项审批路线及适用条件：更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_approval_rule` (`organization_type`,`enabled`,`sort_order`),
  KEY `activity_type_id` (`activity_type_id`),
  CONSTRAINT `activity_approval_rule_ibfk_1` FOREIGN KEY (`activity_type_id`) REFERENCES `activity_type` (`id`),
  CONSTRAINT `activity_approval_rule_chk_1` CHECK (((`min_budget` >= 0) and ((`max_budget` is null) or (`max_budget` > `min_budget`))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项审批路线及适用条件';

CREATE TABLE `activity_supplier` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '组织供应商档案：主键',
  `org_id` bigint NOT NULL COMMENT '组织供应商档案：办理组织，关联organization',
  `profile` json NOT NULL COMMENT '组织供应商档案：供应商资料及联系信息',
  `enabled` tinyint NOT NULL COMMENT '组织供应商档案：是否启用（1是、0否）',
  PRIMARY KEY (`id`),
  KEY `org_id` (`org_id`),
  CONSTRAINT `activity_supplier_ibfk_1` FOREIGN KEY (`org_id`) REFERENCES `organization` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='组织供应商档案';

CREATE TABLE `announcement` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '管理员公告：主键',
  `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '公告标题',
  `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '公告正文（发送时需兼容 sys_notice.content 1000 字符）',
  `sender_id` bigint NOT NULL COMMENT '管理员公告：创建公告的管理员用户ID，关联sys_user',
  `target_scope` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '范围:ALL/MAJOR/GRADE/CLASS/STUDENT',
  `target_ids` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT '范围目标ID集合(JSON数组文本；ALL为空数组)',
  `target_desc` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT '' COMMENT '发送范围展示说明',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '状态:0=草稿,1=已发送',
  `recipient_count` int NOT NULL DEFAULT '0' COMMENT '实际接收人数(发送时写入)',
  `sent_at` datetime DEFAULT NULL COMMENT '发送时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_announcement_status_time` (`status`,`create_time`),
  KEY `idx_announcement_sender_time` (`sender_id`,`create_time`),
  CONSTRAINT `fk_announcement_sender` FOREIGN KEY (`sender_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `chk_announcement_status` CHECK ((`status` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='管理员公告';

CREATE TABLE `approval_person` (
  `organization_id` bigint NOT NULL COMMENT '组织审批人员资格配置：关联组织，关联organization',
  `user_id` bigint NOT NULL COMMENT '组织审批人员资格配置：关联用户，关联sys_user',
  `enabled` tinyint NOT NULL COMMENT '组织审批人员资格配置：是否启用（1是、0否）',
  `special` tinyint NOT NULL COMMENT '组织审批人员资格配置：是否具备专项审批资格',
  `expires` datetime DEFAULT NULL COMMENT '组织审批人员资格配置：审批资格到期时间',
  `operator_id` bigint NOT NULL COMMENT '组织审批人员资格配置：操作用户，关联sys_user',
  `updated` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '组织审批人员资格配置：最后修改时间',
  PRIMARY KEY (`organization_id`,`user_id`),
  KEY `idx_person_expiry` (`expires`),
  KEY `user_id` (`user_id`),
  KEY `operator_id` (`operator_id`),
  CONSTRAINT `approval_person_ibfk_1` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `approval_person_ibfk_2` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `approval_person_ibfk_3` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='组织审批人员资格配置';

CREATE TABLE `business_exception_history` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '业务异常处置历史：主键',
  `exception_id` bigint NOT NULL COMMENT '业务异常处置历史：业务异常，关联business_exception',
  `actor_id` bigint DEFAULT NULL COMMENT '业务异常处置历史：办理用户，关联sys_user',
  `action` varchar(32) NOT NULL COMMENT '业务异常处置历史：办理动作编码',
  `remark` varchar(500) NOT NULL COMMENT '业务异常处置历史：业务备注',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '业务异常处置历史：操作时间',
  PRIMARY KEY (`id`),
  KEY `actor_id` (`actor_id`),
  KEY `idx_exception_history` (`exception_id`,`id`),
  CONSTRAINT `business_exception_history_ibfk_1` FOREIGN KEY (`exception_id`) REFERENCES `business_exception` (`id`),
  CONSTRAINT `business_exception_history_ibfk_2` FOREIGN KEY (`actor_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务异常处置历史';

CREATE TABLE `major` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '专业表：主键',
  `organization_id` bigint DEFAULT NULL COMMENT '专业表：关联组织，关联organization',
  `major_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '专业编码',
  `major_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '专业名称',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_major_scope_code` (((`organization_id` is null)),(ifnull(`organization_id`,0)),`major_code`),
  UNIQUE KEY `uk_major_scope_name` (((`organization_id` is null)),(ifnull(`organization_id`,0)),`major_name`),
  KEY `idx_major_organization` (`organization_id`),
  CONSTRAINT `fk_major_organization` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='专业表';

CREATE TABLE `role_directory` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '内置与自定义角色目录：主键',
  `scope` enum('GLOBAL','ORGANIZATION') NOT NULL COMMENT '内置与自定义角色目录：作用域：GLOBAL全局、ORGANIZATION组织',
  `base_id` bigint DEFAULT NULL COMMENT '内置与自定义角色目录：内置角色原始标识，按作用域解释',
  `code` varchar(50) NOT NULL COMMENT '内置与自定义角色目录：业务编码',
  `name` varchar(50) NOT NULL COMMENT '内置与自定义角色目录：显示名称',
  `description` varchar(200) DEFAULT NULL COMMENT '内置与自定义角色目录：用途说明',
  `types` varchar(100) NOT NULL DEFAULT '' COMMENT '内置与自定义角色目录：适用组织类型集合',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '内置与自定义角色目录：展示或匹配顺序',
  `enabled` int NOT NULL DEFAULT '1' COMMENT '内置与自定义角色目录：是否启用（1是、0否）',
  `deleted` int NOT NULL DEFAULT '0' COMMENT '内置与自定义角色目录：是否已逻辑删除',
  `version` int NOT NULL DEFAULT '1' COMMENT '内置与自定义角色目录：业务版本号',
  `creator` bigint DEFAULT NULL COMMENT '内置与自定义角色目录：创建用户，关联sys_user',
  `updater` bigint DEFAULT NULL COMMENT '内置与自定义角色目录：最近修改用户，关联sys_user',
  `created` datetime DEFAULT NULL COMMENT '内置与自定义角色目录：角色创建时间',
  `updated` datetime DEFAULT NULL COMMENT '内置与自定义角色目录：最后修改时间',
  `max_data_scope` varchar(40) NOT NULL DEFAULT 'SELF' COMMENT '内置与自定义角色目录：最大授权范围：SELF本人、CURRENT_ORGANIZATION本组织、ORGANIZATION_AND_DESCENDANTS含下级',
  `assignment_kind` varchar(16) GENERATED ALWAYS AS (if((`base_id` is null),if((`scope` = _utf8mb4'GLOBAL'),_utf8mb4'CUSTOM_GLOBAL',_utf8mb4'CUSTOM_ORG'),if((`scope` = _utf8mb4'GLOBAL'),_utf8mb4'GLOBAL',_utf8mb4'ORG'))) STORED COMMENT '内置与自定义角色目录：目录决定的内置或自定义授权来源及作用域',
  PRIMARY KEY (`id`),
  UNIQUE KEY `directory_code` (`scope`,`code`),
  UNIQUE KEY `directory_name` (`scope`,`name`),
  UNIQUE KEY `directory_base` (`scope`,`base_id`),
  UNIQUE KEY `uq_directory_kind` (`id`,`assignment_kind`),
  KEY `base_id` (`base_id`),
  KEY `creator` (`creator`),
  KEY `updater` (`updater`),
  CONSTRAINT `role_directory_ibfk_2` FOREIGN KEY (`creator`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `role_directory_ibfk_3` FOREIGN KEY (`updater`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='内置与自定义角色目录';

CREATE TABLE `student_import_batch` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '学生名单导入批次：主键',
  `batch_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '学生名单导入批次：导入批次公开标识',
  `admin_user_id` bigint NOT NULL COMMENT '学生名单导入批次：发起导入的管理员，关联sys_user',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'PREVIEW' COMMENT '学生名单导入批次：导入状态：PREVIEW预览、PROCESSING处理中、COMPLETED完成、FAILED失败',
  `expires_at` datetime NOT NULL COMMENT '学生名单导入批次：批次过期时间',
  `source_filename` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入批次：名单来源文件名',
  `file_size` bigint NOT NULL DEFAULT '0' COMMENT '学生名单导入批次：源文件字节数',
  `file_sha256` char(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入批次：源文件摘要SHA256',
  `total_count` int NOT NULL DEFAULT '0' COMMENT '学生名单导入批次：名单总行数',
  `success_count` int NOT NULL DEFAULT '0' COMMENT '学生名单导入批次：成功行数',
  `skipped_count` int NOT NULL DEFAULT '0' COMMENT '学生名单导入批次：跳过行数',
  `failed_count` int NOT NULL DEFAULT '0' COMMENT '学生名单导入批次：失败行数',
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入批次：导入批次错误说明',
  `processing_started_at` datetime DEFAULT NULL COMMENT '学生名单导入批次：确认导入开始时间',
  `completed_at` datetime DEFAULT NULL COMMENT '学生名单导入批次：导入结束时间',
  `credential_downloaded_at` datetime DEFAULT NULL COMMENT '学生名单导入批次：凭据下载时间',
  `credential_deleted_at` datetime DEFAULT NULL COMMENT '学生名单导入批次：凭据密文删除时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '学生名单导入批次：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_import_batch_no` (`batch_no`),
  KEY `idx_import_batch_admin` (`admin_user_id`,`status`),
  KEY `idx_import_batch_expires` (`expires_at`),
  CONSTRAINT `fk_import_batch_admin` FOREIGN KEY (`admin_user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生名单导入批次';

CREATE TABLE `sys_file` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '系统文件表：主键',
  `original_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '原始文件名',
  `storage_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '存储文件名',
  `storage_path` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '存储路径',
  `url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '访问URL',
  `content_type` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '文件类型',
  `file_size` bigint NOT NULL DEFAULT '0' COMMENT '文件大小(字节)',
  `uploader_id` bigint NOT NULL COMMENT '系统文件表：上传人ID，关联sys_user',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`id`),
  KEY `idx_uploader_id` (`uploader_id`),
  CONSTRAINT `fk_file_uploader` FOREIGN KEY (`uploader_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `ck_file_size` CHECK ((`file_size` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统文件表';

CREATE TABLE `sys_notice` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '站内通知表：主键',
  `user_id` bigint NOT NULL COMMENT '站内通知表：接收用户ID，关联sys_user',
  `notice_type` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '通知类型',
  `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '标题',
  `content` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '内容',
  `biz_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '站内通知表：关联业务类别，与业务主键共同定位通知来源',
  `biz_id` bigint DEFAULT NULL COMMENT '关联业务ID',
  `read_status` tinyint NOT NULL DEFAULT '0' COMMENT '已读状态:0=未读,1=已读',
  `read_time` datetime DEFAULT NULL COMMENT '已读时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_notice_user` (`user_id`,`read_status`,`id`),
  KEY `idx_notice_biz` (`biz_type`,`biz_id`),
  CONSTRAINT `fk_notice_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_notice_read` CHECK ((`read_status` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站内通知表';

CREATE TABLE `sys_user_organization` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '非学生用户行政组织归属：主键',
  `user_id` bigint NOT NULL COMMENT '非学生用户行政组织归属：关联用户，关联sys_user',
  `organization_id` bigint NOT NULL COMMENT '非学生用户行政组织归属：关联组织，关联organization',
  `is_primary` tinyint NOT NULL DEFAULT '0' COMMENT '非学生用户行政组织归属：是否主要组织',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '非学生用户行政组织归属：启用状态：1启用、0停用',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '非学生用户行政组织归属：创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '非学生用户行政组织归属：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_uo_member` (`user_id`,`organization_id`),
  UNIQUE KEY `uq_membership_identity` (`id`,`user_id`,`organization_id`),
  UNIQUE KEY `uk_uo_primary` (((case when ((`status` = 1) and (`is_primary` = 1)) then `user_id` else NULL end))),
  KEY `idx_uo_org` (`organization_id`,`status`,`user_id`),
  KEY `idx_uo_state` (`user_id`,`organization_id`,`status`),
  CONSTRAINT `fk_uo_org` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_uo_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_uo_primary` CHECK (((`is_primary` in (0,1)) and (`is_primary` <= `status`))),
  CONSTRAINT `chk_uo_status` CHECK ((`status` in (0,1)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='非学生用户行政组织归属';

CREATE TABLE `sys_user_wechat` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '微信身份绑定表：主键',
  `user_id` bigint NOT NULL COMMENT '微信身份绑定表：关联系统用户ID，关联sys_user',
  `openid` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '微信小程序openid',
  `unionid` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '微信unionid(当前不参与业务逻辑)',
  `bind_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
  `last_login_time` datetime DEFAULT NULL COMMENT '最近一次微信登录时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_openid` (`openid`),
  UNIQUE KEY `uk_user_id` (`user_id`),
  KEY `idx_unionid` (`unionid`),
  CONSTRAINT `fk_uw_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='微信身份绑定表';

CREATE TABLE `tag` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '标签表：主键',
  `tag_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '标签名称',
  `tag_type` tinyint NOT NULL COMMENT '标签类型:1=兴趣,2=技能',
  `category_id` bigint DEFAULT NULL COMMENT '标签表：标签一级分类ID，关联tag_category',
  `created_by` bigint DEFAULT NULL COMMENT '创建用户ID；空表示系统初始化/管理员',
  `review_status` tinyint NOT NULL DEFAULT '1' COMMENT '0=待审核,1=审核通过,2=审核驳回',
  `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生提交时的补充说明',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '同类型展示顺序，越小越靠前',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '状态:0=停用,1=启用',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tag_name_type` (`tag_name`,`tag_type`),
  KEY `idx_tag_type_status_sort` (`tag_type`,`status`,`sort_order`),
  KEY `idx_tag_category_id` (`category_id`),
  KEY `idx_tag_review_status` (`review_status`,`status`),
  CONSTRAINT `fk_tag_category` FOREIGN KEY (`category_id`) REFERENCES `tag_category` (`id`),
  CONSTRAINT `chk_tag_type` CHECK ((`tag_type` in (1,2)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='标签表';

CREATE TABLE `venue` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '校园场地：主键',
  `campus_id` bigint NOT NULL COMMENT '校园场地：所属校区，关联campus',
  `type_id` bigint NOT NULL COMMENT '校园场地：类型标识，关联venue_type',
  `code` varchar(64) NOT NULL COMMENT '校园场地：业务编码',
  `name` varchar(100) NOT NULL COMMENT '校园场地：显示名称',
  `building` varchar(100) DEFAULT NULL COMMENT '校园场地：所在建筑',
  `floor` varchar(32) DEFAULT NULL COMMENT '校园场地：所在楼层',
  `capacity` int NOT NULL COMMENT '校园场地：可容纳人数',
  `address` varchar(200) NOT NULL COMMENT '校园场地：所在地址',
  `facilities` varchar(500) DEFAULT NULL COMMENT '校园场地：设施说明',
  `description` varchar(500) DEFAULT NULL COMMENT '校园场地：用途说明',
  `opening_time` time NOT NULL COMMENT '校园场地：开放时刻',
  `closing_time` time NOT NULL COMMENT '校园场地：关闭时刻',
  `status` varchar(20) NOT NULL COMMENT '校园场地：场地状态：ENABLED启用、DISABLED停用、MAINTENANCE维护',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '校园场地：创建时间',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '校园场地：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_venue_code` (`campus_id`,`code`),
  KEY `type_id` (`type_id`),
  CONSTRAINT `venue_ibfk_1` FOREIGN KEY (`campus_id`) REFERENCES `campus` (`id`),
  CONSTRAINT `venue_ibfk_2` FOREIGN KEY (`type_id`) REFERENCES `venue_type` (`id`),
  CONSTRAINT `venue_chk_1` CHECK (((`capacity` > 0) and (`status` in (_utf8mb4'ENABLED',_utf8mb4'DISABLED',_utf8mb4'MAINTENANCE'))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='校园场地';

CREATE TABLE `activity` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动表：主键',
  `activity_name` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '活动名称',
  `type_id` bigint NOT NULL COMMENT '活动表：活动类型ID，关联activity_type',
  `description` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT '活动简介',
  `location` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '活动地点',
  `start_time` datetime NOT NULL COMMENT '活动开始时间',
  `end_time` datetime NOT NULL COMMENT '活动结束时间',
  `signup_start_time` datetime DEFAULT NULL COMMENT '报名开始时间',
  `signup_end_time` datetime NOT NULL COMMENT '报名截止时间',
  `max_participants` int NOT NULL COMMENT '人数上限(0=不限人数)',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '活动表：活动状态：0草稿、1待审核、2已发布、3进行中、4已结束、5已取消、6已归档',
  `creator_id` bigint NOT NULL COMMENT '活动表：创建人(活动负责人)ID，关联sys_user',
  `cancel_reason` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '取消原因(取消时必填)',
  `archive_time` datetime DEFAULT NULL COMMENT '归档时间',
  `poster_file_id` bigint DEFAULT NULL COMMENT '活动表：活动海报文件，关联sys_file',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `force_participation` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否强制参与',
  `attendance_mode` enum('CHECK_IN_ONLY','CHECK_IN_OUT') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'CHECK_IN_ONLY' COMMENT '活动表：签到模式：CHECK_IN_ONLY单签、CHECK_IN_OUT签到及签退',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_activity_poster_file` (`poster_file_id`),
  KEY `idx_type_id` (`type_id`),
  KEY `idx_creator_id` (`creator_id`),
  KEY `idx_status_start` (`status`,`start_time`),
  CONSTRAINT `fk_activity_creator` FOREIGN KEY (`creator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_activity_poster` FOREIGN KEY (`poster_file_id`) REFERENCES `sys_file` (`id`),
  CONSTRAINT `fk_activity_type` FOREIGN KEY (`type_id`) REFERENCES `activity_type` (`id`),
  CONSTRAINT `chk_activity_max` CHECK ((`max_participants` >= 0)),
  CONSTRAINT `chk_activity_status` CHECK ((`status` between 0 and 6)),
  CONSTRAINT `chk_activity_time` CHECK ((`end_time` > `start_time`)),
  CONSTRAINT `chk_signup_range` CHECK (((`signup_start_time` is null) or (`signup_end_time` >= `signup_start_time`))),
  CONSTRAINT `chk_signup_time` CHECK ((`signup_end_time` <= `start_time`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动表';

CREATE TABLE `role_assignment` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '用户全局和组织角色授权：主键',
  `user_id` bigint NOT NULL COMMENT '用户全局和组织角色授权：关联用户，关联sys_user',
  `directory_id` bigint NOT NULL COMMENT '用户全局和组织角色授权：授权角色目录，关联role_directory',
  `kind` varchar(16) NOT NULL COMMENT '用户全局和组织角色授权：授权来源：GLOBAL全局内置、ORG组织内置、CUSTOM_GLOBAL全局自定义、CUSTOM_ORG组织自定义，关联role_directory',
  `organization_id` bigint DEFAULT NULL COMMENT '用户全局和组织角色授权：关联组织，关联organization',
  `membership_id` bigint DEFAULT NULL COMMENT '归属原始标识，重新加入不得继承旧自定义授权',
  `legacy_org_id` bigint DEFAULT NULL COMMENT '仅迁移前组织授权接口编号，自定义授权沿用原主键',
  `data_scope` enum('SELF','CURRENT_ORGANIZATION','ORGANIZATION_AND_DESCENDANTS') DEFAULT NULL COMMENT '用户全局和组织角色授权：授权范围：SELF本人、CURRENT_ORGANIZATION本组织、ORGANIZATION_AND_DESCENDANTS本组织及下级',
  `starts_at` datetime DEFAULT NULL COMMENT '用户全局和组织角色授权：生效时间',
  `ends_at` datetime DEFAULT NULL COMMENT '用户全局和组织角色授权：截止时间',
  `enabled` int NOT NULL DEFAULT '1' COMMENT '用户全局和组织角色授权：是否启用（1是、0否）',
  `revoked_at` datetime DEFAULT NULL COMMENT '用户全局和组织角色授权：授权撤销时间',
  `remark` varchar(200) NOT NULL DEFAULT '' COMMENT '用户全局和组织角色授权：业务备注',
  `operator_id` bigint DEFAULT NULL COMMENT '用户全局和组织角色授权：操作用户，关联sys_user',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '用户全局和组织角色授权：创建时间',
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '用户全局和组织角色授权：更新时间',
  `version` int NOT NULL DEFAULT '1' COMMENT '用户全局和组织角色授权：业务版本号',
  `org_key` bigint GENERATED ALWAYS AS (ifnull(`organization_id`,0)) STORED COMMENT '用户全局和组织角色授权：空组织归零后的唯一性键',
  `live_start` datetime GENERATED ALWAYS AS (if((`revoked_at` is null),ifnull(`starts_at`,_utf8mb4'1000-01-01 00:00:00'),NULL)) STORED COMMENT '用户全局和组织角色授权：未撤销授权起始时间去重键',
  `bound_member` bigint GENERATED ALWAYS AS (if((`kind` = _utf8mb4'ORG'),`membership_id`,NULL)) STORED COMMENT '用户全局和组织角色授权：内置组织授权绑定的归属，关联sys_user_organization',
  `required_status` tinyint GENERATED ALWAYS AS (if(((`kind` = _utf8mb4'ORG') and (`enabled` = 1)),1,NULL)) STORED COMMENT '用户全局和组织角色授权：启用组织授权要求归属有效，关联sys_user_organization',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_legacy_org` (`legacy_org_id`),
  UNIQUE KEY `uq_assignment_start` (`directory_id`,`user_id`,`org_key`,`live_start`),
  KEY `idx_assignment_user` (`user_id`,`kind`,`organization_id`,`revoked_at`,`ends_at`),
  KEY `idx_assignment_org` (`organization_id`,`directory_id`,`enabled`,`ends_at`),
  KEY `fk_ra_role` (`directory_id`,`kind`),
  KEY `fk_ra_actor` (`operator_id`),
  KEY `fk_ra_member` (`bound_member`,`user_id`,`organization_id`),
  KEY `fk_ra_active` (`user_id`,`organization_id`,`required_status`),
  CONSTRAINT `fk_ra_active` FOREIGN KEY (`user_id`, `organization_id`, `required_status`) REFERENCES `sys_user_organization` (`user_id`, `organization_id`, `status`),
  CONSTRAINT `fk_ra_actor` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_ra_member` FOREIGN KEY (`bound_member`, `user_id`, `organization_id`) REFERENCES `sys_user_organization` (`id`, `user_id`, `organization_id`),
  CONSTRAINT `fk_ra_org` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `fk_ra_role` FOREIGN KEY (`directory_id`, `kind`) REFERENCES `role_directory` (`id`, `assignment_kind`),
  CONSTRAINT `fk_ra_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `ck_ra_kind` CHECK ((((`kind` in (_utf8mb4'CUSTOM_GLOBAL',_utf8mb4'CUSTOM_ORG')) and (`starts_at` is not null) and (`operator_id` is not null)) or ((`kind` in (_utf8mb4'GLOBAL',_utf8mb4'ORG')) and (`starts_at` is null) and (`revoked_at` is null) and ((`kind` = _utf8mb4'ORG') or ((`enabled` = 1) and (`ends_at` is null)))))),
  CONSTRAINT `ck_ra_period` CHECK (((`ends_at` is null) or (`starts_at` is null) or (`starts_at` < `ends_at`))),
  CONSTRAINT `ck_ra_scope` CHECK ((((`kind` in (_utf8mb4'GLOBAL',_utf8mb4'CUSTOM_GLOBAL')) and (`organization_id` is null) and (`membership_id` is null) and (`data_scope` is null)) or ((`kind` in (_utf8mb4'ORG',_utf8mb4'CUSTOM_ORG')) and (`organization_id` is not null) and (`membership_id` is not null) and (((`kind` = _utf8mb4'ORG') and (`data_scope` is null)) or ((`kind` = _utf8mb4'CUSTOM_ORG') and (`data_scope` is not null)))))),
  CONSTRAINT `ck_ra_status` CHECK (((`enabled` in (0,1)) and (`version` > 0) and ((`legacy_org_id` is null) or (`kind` = _utf8mb4'ORG'))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户全局和组织角色授权';

CREATE TABLE `directory_permission` (
  `directory_id` bigint NOT NULL COMMENT '角色目录与功能权限关联：授权角色目录，关联role_directory',
  `permission_code` varchar(80) NOT NULL COMMENT '角色目录与功能权限关联：功能权限编码，关联function_permission',
  PRIMARY KEY (`directory_id`,`permission_code`),
  KEY `permission_code` (`permission_code`),
  CONSTRAINT `directory_permission_ibfk_1` FOREIGN KEY (`directory_id`) REFERENCES `role_directory` (`id`),
  CONSTRAINT `directory_permission_ibfk_2` FOREIGN KEY (`permission_code`) REFERENCES `function_permission` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色目录与功能权限关联';

CREATE TABLE `grade` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '年级表：主键',
  `major_id` bigint NOT NULL COMMENT '年级表：所属专业ID，关联major',
  `grade_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '年级名称(如2023级)',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_major_grade` (`major_id`,`grade_name`),
  KEY `idx_major_id` (`major_id`),
  CONSTRAINT `fk_grade_major` FOREIGN KEY (`major_id`) REFERENCES `major` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='年级表';

CREATE TABLE `role_directory_history` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '角色定义与权限配置审计：主键',
  `directory_id` bigint NOT NULL COMMENT '角色定义与权限配置审计：授权角色目录，关联role_directory',
  `actor` bigint NOT NULL COMMENT '角色定义与权限配置审计：经办用户，关联sys_user',
  `operation` varchar(100) NOT NULL COMMENT '角色定义与权限配置审计：角色定义或功能权限配置操作',
  `created` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '角色定义与权限配置审计：操作时间',
  `before_data` json DEFAULT NULL COMMENT '角色定义与权限配置审计：变更前的范围、期限或配置快照',
  `after_data` json NOT NULL COMMENT '角色定义与权限配置审计：变更后的范围、期限或配置快照',
  PRIMARY KEY (`id`),
  KEY `directory_id` (`directory_id`),
  KEY `actor` (`actor`),
  CONSTRAINT `role_directory_history_ibfk_1` FOREIGN KEY (`directory_id`) REFERENCES `role_directory` (`id`),
  CONSTRAINT `role_directory_history_ibfk_2` FOREIGN KEY (`actor`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色定义与权限配置审计';

CREATE TABLE `student_import_row` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '学生名单导入逐行结果：主键',
  `batch_id` bigint NOT NULL COMMENT '学生名单导入逐行结果：导入批次，关联student_import_batch',
  `row_num` int NOT NULL COMMENT '学生名单导入逐行结果：来源表格行号',
  `student_no` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：导入学号',
  `real_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：导入姓名',
  `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：导入联系电话',
  `major_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：导入专业名称',
  `grade_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：导入年级名称',
  `class_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：导入班级名称',
  `class_id` bigint DEFAULT NULL COMMENT '学生名单导入逐行结果：解析匹配的班级',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '学生名单导入逐行结果：行状态：IMPORTABLE可导入、SKIP跳过、CONFLICT冲突、INVALID无效、SUCCESS成功、FAILED失败',
  `message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '学生名单导入逐行结果：预览或执行结果说明',
  `student_id` bigint DEFAULT NULL COMMENT '学生名单导入逐行结果：导入后学生',
  `user_id` bigint DEFAULT NULL COMMENT '学生名单导入逐行结果：关联用户',
  `credential_ciphertext` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT '学生名单导入逐行结果：临时登录凭据密文',
  `credential_downloaded_at` datetime DEFAULT NULL COMMENT '学生名单导入逐行结果：凭据下载时间',
  `credential_deleted_at` datetime DEFAULT NULL COMMENT '学生名单导入逐行结果：凭据密文删除时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '学生名单导入逐行结果：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_import_row_batch_row` (`batch_id`,`row_num`),
  KEY `idx_import_row_batch_status` (`batch_id`,`status`),
  CONSTRAINT `fk_import_row_batch` FOREIGN KEY (`batch_id`) REFERENCES `student_import_batch` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生名单导入逐行结果';

CREATE TABLE `venue_block` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '场地不可预约时段：主键',
  `venue_id` bigint NOT NULL COMMENT '场地不可预约时段：预约场地，关联venue',
  `start_time` datetime NOT NULL COMMENT '场地不可预约时段：占用开始时间',
  `end_time` datetime NOT NULL COMMENT '场地不可预约时段：占用结束时间',
  `block_type` varchar(32) NOT NULL COMMENT '场地不可预约时段：不可预约原因类别',
  `reason` varchar(500) NOT NULL COMMENT '场地不可预约时段：操作原因',
  `creator_id` bigint NOT NULL COMMENT '场地不可预约时段：创建用户，关联sys_user',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '场地不可预约时段：创建时间',
  `released_at` datetime DEFAULT NULL COMMENT '场地不可预约时段：解除占用时间',
  `released_by` bigint DEFAULT NULL COMMENT '场地不可预约时段：解禁操作用户，关联sys_user',
  PRIMARY KEY (`id`),
  KEY `idx_block` (`venue_id`,`released_at`,`start_time`,`end_time`),
  KEY `creator_id` (`creator_id`),
  KEY `released_by` (`released_by`),
  CONSTRAINT `venue_block_ibfk_1` FOREIGN KEY (`venue_id`) REFERENCES `venue` (`id`),
  CONSTRAINT `venue_block_ibfk_2` FOREIGN KEY (`creator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `venue_block_ibfk_3` FOREIGN KEY (`released_by`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `venue_block_chk_1` CHECK ((`start_time` < `end_time`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场地不可预约时段';

CREATE TABLE `activity_amendment` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动变更申请与当前审批进度：主键',
  `activity_id` bigint NOT NULL COMMENT '活动变更申请与当前审批进度：正式活动，关联activity',
  `applicant` bigint NOT NULL COMMENT '活动变更申请与当前审批进度：变更申请人，关联sys_user',
  `original` json NOT NULL COMMENT '活动变更申请与当前审批进度：变更前活动版本快照',
  `proposed` json NOT NULL COMMENT '活动变更申请与当前审批进度：拟变更活动内容快照',
  `reason` varchar(500) NOT NULL COMMENT '活动变更申请与当前审批进度：操作原因',
  `kind` varchar(24) NOT NULL COMMENT '活动变更申请与当前审批进度：变更等级：GENERAL一般、MAJOR重大',
  `stage` varchar(24) NOT NULL DEFAULT 'DRAFT' COMMENT '活动变更申请与当前审批进度：变更状态：DRAFT草稿、PENDING审批中、APPROVED通过、REJECTED驳回、RETURNED退回、WITHDRAWN撤回',
  `revision` int NOT NULL DEFAULT '1' COMMENT '活动变更申请与当前审批进度：业务修订版本',
  `route` json DEFAULT NULL COMMENT '活动变更申请与当前审批进度：冻结的办理组织及步骤顺序',
  `position_no` int DEFAULT '0' COMMENT '活动变更申请与当前审批进度：当前审批步骤下标',
  `reviewer` bigint DEFAULT NULL COMMENT '活动变更申请与当前审批进度：当前审核节点所属组织，关联organization',
  `allow_global` tinyint DEFAULT '0' COMMENT '活动变更申请与当前审批进度：是否允许全局管理员例外办理',
  `specialist` tinyint DEFAULT '0' COMMENT '活动变更申请与当前审批进度：是否限定专项审批人员',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '活动变更申请与当前审批进度：申请创建时间',
  `submitted` datetime DEFAULT NULL COMMENT '活动变更申请与当前审批进度：提交时间',
  `open_activity` bigint GENERATED ALWAYS AS (if((`stage` in (_utf8mb4'DRAFT',_utf8mb4'PENDING',_utf8mb4'RETURNED',_utf8mb4'WITHDRAWN')),`activity_id`,NULL)) STORED COMMENT '活动变更申请与当前审批进度：未办结变更的活动唯一键',
  PRIMARY KEY (`id`),
  UNIQUE KEY `open_activity` (`open_activity`),
  KEY `idx_review` (`stage`,`reviewer`),
  KEY `idx_mine` (`applicant`,`stage`),
  KEY `activity_id` (`activity_id`),
  KEY `reviewer` (`reviewer`),
  CONSTRAINT `activity_amendment_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_amendment_ibfk_2` FOREIGN KEY (`applicant`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_amendment_ibfk_3` FOREIGN KEY (`reviewer`) REFERENCES `organization` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动变更申请与当前审批进度';

CREATE TABLE `activity_application` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动立项申请及双线审批汇总：主键',
  `application_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '活动立项申请及双线审批汇总：申请流水号',
  `activity_id` bigint DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：正式活动，关联activity',
  `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '活动立项申请及双线审批汇总：业务标题',
  `activity_type_id` bigint DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：活动类型，关联activity_type',
  `host_organization_id` bigint NOT NULL COMMENT '活动立项申请及双线审批汇总：主办组织，关联organization',
  `creator_id` bigint NOT NULL COMMENT '活动立项申请及双线审批汇总：创建用户，关联sys_user',
  `activity_location` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：计划地点',
  `expected_participant_count` int DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：预计参与人数',
  `preparation_start_time` datetime DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：筹备开始时间',
  `preparation_end_time` datetime DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：筹备结束时间',
  `estimated_start_time` datetime DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：预计活动开始时间',
  `estimated_end_time` datetime DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：预计活动结束时间',
  `completion_time` datetime DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：计划收尾时间',
  `total_budget` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '活动立项申请及双线审批汇总：申请预算总额（元）',
  `application_status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'DRAFT' COMMENT '活动立项申请及双线审批汇总：立项状态：DRAFT草稿、PENDING_APPROVAL审批中、RETURNED退回、WITHDRAWN撤回、REJECTED驳回、APPROVED通过',
  `revision` int NOT NULL DEFAULT '1' COMMENT '活动立项申请及双线审批汇总：业务修订版本',
  `submit_time` datetime DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：提交时间',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '活动立项申请及双线审批汇总：创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '活动立项申请及双线审批汇总：更新时间',
  `force_participation` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否强制参与',
  `admin_revision` int DEFAULT NULL COMMENT '活动立项申请及双线审批汇总：适用行政审批的申请版本',
  `attendance_mode` enum('CHECK_IN_ONLY','CHECK_IN_OUT') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'CHECK_IN_ONLY' COMMENT '活动立项申请及双线审批汇总：签到模式：CHECK_IN_ONLY单签、CHECK_IN_OUT签到及签退',
  PRIMARY KEY (`id`),
  UNIQUE KEY `application_no` (`application_no`),
  UNIQUE KEY `activity_id` (`activity_id`),
  KEY `idx_app_host` (`host_organization_id`,`application_status`,`id`),
  KEY `idx_app_creator` (`creator_id`,`application_status`,`id`),
  KEY `activity_type_id` (`activity_type_id`),
  CONSTRAINT `activity_application_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_application_ibfk_2` FOREIGN KEY (`activity_type_id`) REFERENCES `activity_type` (`id`),
  CONSTRAINT `activity_application_ibfk_3` FOREIGN KEY (`host_organization_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `activity_application_ibfk_4` FOREIGN KEY (`creator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_application_chk_1` CHECK ((`total_budget` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动立项申请及双线审批汇总';

CREATE TABLE `activity_archive` (
  `activity_id` bigint NOT NULL COMMENT '活动综合归档快照：正式活动，关联activity',
  `operator_id` bigint NOT NULL COMMENT '活动综合归档快照：操作用户，关联sys_user',
  `snapshot` json NOT NULL COMMENT '活动综合归档快照：归档时活动、验收及相关业务信息的冻结快照',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '活动综合归档快照：归档时间',
  PRIMARY KEY (`activity_id`),
  KEY `operator_id` (`operator_id`),
  CONSTRAINT `activity_archive_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_archive_ibfk_2` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动综合归档快照';

CREATE TABLE `activity_attendance_session` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动动态二维码签到或签退场次：主键',
  `activity_id` bigint NOT NULL COMMENT '活动动态二维码签到或签退场次：正式活动，关联activity',
  `kind` enum('CHECK_IN','CHECK_OUT') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '活动动态二维码签到或签退场次：场次类型：CHECK_IN签到、CHECK_OUT签退',
  `initiator_id` bigint NOT NULL COMMENT '活动动态二维码签到或签退场次：场次发起用户，关联sys_user',
  `starts_at` datetime NOT NULL COMMENT '活动动态二维码签到或签退场次：生效时间',
  `ends_at` datetime NOT NULL COMMENT '活动动态二维码签到或签退场次：截止时间',
  `closed_at` datetime DEFAULT NULL COMMENT '活动动态二维码签到或签退场次：场次提前关闭时间',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '活动动态二维码签到或签退场次：创建时间',
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '活动动态二维码签到或签退场次：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session_kind` (`activity_id`,`kind`),
  KEY `initiator_id` (`initiator_id`),
  CONSTRAINT `activity_attendance_session_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_attendance_session_ibfk_2` FOREIGN KEY (`initiator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `ck_session_time` CHECK (((`ends_at` > `starts_at`) and ((`closed_at` is null) or (`closed_at` >= `starts_at`))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动动态二维码签到或签退场次';

CREATE TABLE `activity_audit` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动审核记录表：主键',
  `activity_id` bigint NOT NULL COMMENT '活动审核记录表：活动ID，关联activity',
  `auditor_id` bigint NOT NULL COMMENT '活动审核记录表：审核人(管理员)ID，关联sys_user',
  `audit_result` tinyint NOT NULL COMMENT '审核结果:1=通过,2=驳回',
  `reject_reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '驳回原因',
  `audit_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '审核时间',
  PRIMARY KEY (`id`),
  KEY `idx_activity_id` (`activity_id`),
  KEY `fk_audit_auditor` (`auditor_id`),
  CONSTRAINT `fk_audit_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_audit_auditor` FOREIGN KEY (`auditor_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `chk_audit_result` CHECK ((`audit_result` in (1,2)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动审核记录表';

CREATE TABLE `activity_change_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动变更历史表：主键',
  `activity_id` bigint NOT NULL COMMENT '活动变更历史表：活动ID，关联activity',
  `batch_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '同一次操作的批次号',
  `change_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '变更类型:POSTPONE/KEY_CHANGE/CANCEL/ARCHIVE/ATTENDANCE_CORRECTION',
  `field_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '变更字段(关键信息变更时使用)',
  `old_value` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '变更前值',
  `new_value` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '变更后值',
  `reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '操作原因',
  `operator_id` bigint NOT NULL COMMENT '活动变更历史表：操作人ID，关联sys_user',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_acl_activity` (`activity_id`,`id`),
  KEY `idx_acl_batch` (`batch_no`),
  KEY `fk_acl_operator` (`operator_id`),
  CONSTRAINT `fk_acl_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_acl_operator` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动变更历史表';

CREATE TABLE `activity_execution_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '执行、总结、验收和更正版本记录：主键',
  `activity_id` bigint NOT NULL COMMENT '执行、总结、验收和更正版本记录：正式活动，关联activity',
  `revision` int NOT NULL COMMENT '执行、总结、验收和更正版本记录：业务修订版本',
  `action` varchar(32) NOT NULL COMMENT '执行、总结、验收和更正版本记录：执行、总结、退回、复核、验收或更正动作',
  `stage` varchar(32) NOT NULL COMMENT '执行、总结、验收和更正版本记录：执行及验收状态：OPEN执行中、PENDING待验收、RECTIFY退回补充、PASSED通过',
  `actor` bigint NOT NULL COMMENT '执行、总结、验收和更正版本记录：经办用户，关联sys_user',
  `payload` json NOT NULL COMMENT '执行、总结、验收和更正版本记录：本版本提交的执行说明、总结或验收内容',
  `route` json DEFAULT NULL COMMENT '执行、总结、验收和更正版本记录：冻结的办理组织及步骤顺序',
  `reviewer_org` bigint DEFAULT NULL COMMENT '执行、总结、验收和更正版本记录：当前验收组织，关联organization',
  `assignee` bigint DEFAULT NULL COMMENT '执行、总结、验收和更正版本记录：指定办理人，关联sys_user',
  `deadline` datetime DEFAULT NULL COMMENT '执行、总结、验收和更正版本记录：办理截止时间',
  `reminded` tinyint DEFAULT '0' COMMENT '执行、总结、验收和更正版本记录：是否已发送到期提醒',
  `file_id` bigint DEFAULT NULL COMMENT '执行、总结、验收和更正版本记录：关联文件，关联sys_file',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '执行、总结、验收和更正版本记录：操作时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `activity_id` (`activity_id`,`revision`),
  KEY `idx_review` (`stage`,`reviewer_org`),
  KEY `idx_due` (`reminded`,`deadline`),
  KEY `actor` (`actor`),
  KEY `assignee` (`assignee`),
  KEY `reviewer_org` (`reviewer_org`),
  KEY `file_id` (`file_id`),
  CONSTRAINT `activity_execution_record_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_execution_record_ibfk_2` FOREIGN KEY (`actor`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_execution_record_ibfk_3` FOREIGN KEY (`assignee`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_execution_record_ibfk_4` FOREIGN KEY (`reviewer_org`) REFERENCES `organization` (`id`),
  CONSTRAINT `activity_execution_record_ibfk_5` FOREIGN KEY (`file_id`) REFERENCES `sys_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='执行、总结、验收和更正版本记录';

CREATE TABLE `activity_feedback_snapshot` (
  `activity_id` bigint NOT NULL COMMENT '活动学生评价分析结果快照：正式活动，关联activity',
  `analysis` json NOT NULL COMMENT '活动学生评价分析结果快照：生成时的评价分析结构化结果',
  `generated_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '活动学生评价分析结果快照：分析生成时间',
  PRIMARY KEY (`activity_id`),
  CONSTRAINT `activity_feedback_snapshot_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动学生评价分析结果快照';

CREATE TABLE `activity_grade_condition` (
  `activity_id` bigint NOT NULL COMMENT '活动报名年级条件表：活动ID，关联activity',
  `grade_id` bigint NOT NULL COMMENT '活动报名年级条件表：年级ID，关联grade',
  PRIMARY KEY (`activity_id`,`grade_id`),
  KEY `idx_grade_id` (`grade_id`),
  CONSTRAINT `fk_agc_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_agc_grade` FOREIGN KEY (`grade_id`) REFERENCES `grade` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动报名年级条件表';

CREATE TABLE `activity_interest_tag` (
  `activity_id` bigint NOT NULL COMMENT '活动兴趣标签关联表：活动ID，关联activity',
  `tag_id` bigint NOT NULL COMMENT '活动兴趣标签关联表：兴趣标签ID（tag.tag_type=1），关联tag',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`activity_id`,`tag_id`),
  KEY `idx_ait_tag_id` (`tag_id`),
  CONSTRAINT `fk_ait_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_ait_tag` FOREIGN KEY (`tag_id`) REFERENCES `tag` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动兴趣标签关联表';

CREATE TABLE `activity_major_condition` (
  `activity_id` bigint NOT NULL COMMENT '活动报名专业条件表：活动ID，关联activity',
  `major_id` bigint NOT NULL COMMENT '活动报名专业条件表：专业ID，关联major',
  PRIMARY KEY (`activity_id`,`major_id`),
  KEY `idx_major_id` (`major_id`),
  CONSTRAINT `fk_amc_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_amc_major` FOREIGN KEY (`major_id`) REFERENCES `major` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动报名专业条件表';

CREATE TABLE `activity_organization` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动主办和承办组织：主键',
  `activity_id` bigint NOT NULL COMMENT '活动主办和承办组织：正式活动，关联activity',
  `organization_id` bigint NOT NULL COMMENT '活动主办和承办组织：关联组织，关联organization',
  `organization_role` varchar(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '活动主办和承办组织：组织职责：HOST主办、UNDERTAKING承办',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '活动主办和承办组织：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ao_member` (`activity_id`,`organization_id`),
  UNIQUE KEY `uk_ao_host` (((case when (`organization_role` = _ascii'HOST') then `activity_id` else NULL end))),
  KEY `idx_ao_activity_role` (`activity_id`,`organization_role`),
  KEY `idx_ao_organization` (`organization_id`,`activity_id`),
  CONSTRAINT `fk_ao_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_ao_org` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_ao_role` CHECK ((`organization_role` in (_ascii'HOST',_ascii'UNDERTAKING')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动主办和承办组织';

CREATE TABLE `activity_preparation` (
  `activity_id` bigint NOT NULL COMMENT '活动筹备清单及确认记录：正式活动，关联activity',
  `revision` int NOT NULL COMMENT '活动筹备清单及确认记录：业务修订版本',
  `items` json NOT NULL COMMENT '活动筹备清单及确认记录：本版筹备事项、负责人及完成状态',
  `confirmed_at` datetime DEFAULT NULL COMMENT '活动筹备清单及确认记录：筹备完成确认时间',
  `updated_by` bigint NOT NULL COMMENT '活动筹备清单及确认记录：最后修改用户，关联sys_user',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '活动筹备清单及确认记录：更新时间',
  PRIMARY KEY (`activity_id`),
  KEY `idx_preparation_actor` (`updated_by`),
  CONSTRAINT `activity_preparation_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `activity_preparation_ibfk_2` FOREIGN KEY (`updated_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `activity_preparation_chk_1` CHECK (((json_type(`items`) = _utf8mb4'ARRAY') and (`revision` > 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动筹备清单及确认记录';

CREATE TABLE `activity_result` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动成果照片表：主键',
  `activity_id` bigint NOT NULL COMMENT '活动成果照片表：活动ID，关联activity',
  `file_id` bigint NOT NULL COMMENT '活动成果照片表：文件ID，关联sys_file',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_file_id` (`file_id`),
  KEY `idx_activity_id` (`activity_id`),
  CONSTRAINT `fk_ar_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_ar_file` FOREIGN KEY (`file_id`) REFERENCES `sys_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动成果照片表';

CREATE TABLE `activity_skill_condition` (
  `activity_id` bigint NOT NULL COMMENT '活动报名技能条件表：活动ID，关联activity',
  `tag_id` bigint NOT NULL COMMENT '活动报名技能条件表：技能标签ID，关联tag',
  PRIMARY KEY (`activity_id`,`tag_id`),
  KEY `idx_tag_id` (`tag_id`),
  CONSTRAINT `fk_asc_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_asc_tag` FOREIGN KEY (`tag_id`) REFERENCES `tag` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动报名技能条件表';


CREATE TABLE `student_class` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '班级表：主键',
  `grade_id` bigint NOT NULL COMMENT '班级表：所属年级ID，关联grade',
  `class_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '班级名称',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_grade_class` (`grade_id`,`class_name`),
  KEY `idx_grade_id` (`grade_id`),
  CONSTRAINT `fk_class_grade` FOREIGN KEY (`grade_id`) REFERENCES `grade` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='班级表';

CREATE TABLE `activity_amendment_event` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动变更历次提交与审批事件：主键',
  `amendment_id` bigint NOT NULL COMMENT '活动变更历次提交与审批事件：变更申请，关联activity_amendment',
  `revision` int NOT NULL COMMENT '活动变更历次提交与审批事件：业务修订版本',
  `actor` bigint NOT NULL COMMENT '活动变更历次提交与审批事件：经办用户，关联sys_user',
  `operation` varchar(32) NOT NULL COMMENT '活动变更历次提交与审批事件：操作编码',
  `opinion` varchar(1000) DEFAULT NULL COMMENT '活动变更历次提交与审批事件：办理意见',
  `snapshot` json NOT NULL COMMENT '活动变更历次提交与审批事件：本版本操作时的业务内容快照',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '活动变更历次提交与审批事件：操作时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `amendment_id` (`amendment_id`,`revision`),
  KEY `actor` (`actor`),
  CONSTRAINT `activity_amendment_event_ibfk_1` FOREIGN KEY (`amendment_id`) REFERENCES `activity_amendment` (`id`),
  CONSTRAINT `activity_amendment_event_ibfk_2` FOREIGN KEY (`actor`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动变更历次提交与审批事件';

CREATE TABLE `activity_application_attachment` (
  `application_id` bigint NOT NULL COMMENT '立项申请与证明附件关联：关联立项申请，关联activity_application',
  `file_id` bigint NOT NULL COMMENT '立项申请与证明附件关联：关联文件，关联sys_file',
  `category` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '立项申请与证明附件关联：申请材料分类',
  `active` tinyint NOT NULL DEFAULT '1' COMMENT '立项申请与证明附件关联：当前版本是否使用',
  PRIMARY KEY (`application_id`,`file_id`),
  UNIQUE KEY `file_id` (`file_id`),
  CONSTRAINT `activity_application_attachment_ibfk_1` FOREIGN KEY (`application_id`) REFERENCES `activity_application` (`id`),
  CONSTRAINT `activity_application_attachment_ibfk_2` FOREIGN KEY (`file_id`) REFERENCES `sys_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项申请与证明附件关联';

CREATE TABLE `activity_application_budget` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '立项申请预算明细：主键',
  `application_id` bigint NOT NULL COMMENT '立项申请预算明细：关联立项申请，关联activity_application',
  `budget_item` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '立项申请预算明细：预算项目名称',
  `quantity` decimal(10,2) NOT NULL COMMENT '立项申请预算明细：申报数量',
  `unit` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '立项申请预算明细：计量单位',
  `unit_price` decimal(14,2) NOT NULL COMMENT '立项申请预算明细：申报单价（元）',
  `amount` decimal(18,2) GENERATED ALWAYS AS (round((`quantity` * `unit_price`),2)) VIRTUAL NOT NULL COMMENT '预算行金额（元），数量乘单价四舍五入保留两位',
  `purpose` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '立项申请预算明细：支出用途',
  `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '立项申请预算明细：业务备注',
  PRIMARY KEY (`id`),
  KEY `application_id` (`application_id`),
  CONSTRAINT `activity_application_budget_ibfk_1` FOREIGN KEY (`application_id`) REFERENCES `activity_application` (`id`),
  CONSTRAINT `ck_budget_domain` CHECK (((`quantity` > 0) and (`unit_price` >= 0) and (round((`quantity` * `unit_price`),2) < 10000000000000000)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项申请预算明细';

CREATE TABLE `activity_application_history` (
  `application_id` bigint NOT NULL COMMENT '立项申请版本与操作快照：关联立项申请，关联activity_application',
  `revision` int NOT NULL COMMENT '立项申请版本与操作快照：业务修订版本',
  `operator_id` bigint NOT NULL COMMENT '立项申请版本与操作快照：操作用户，关联sys_user',
  `operation` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '立项申请版本与操作快照：申请操作（创建、编辑、附件变更、提交或撤回等）',
  `application_status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '立项申请版本与操作快照：立项状态：DRAFT草稿、PENDING_APPROVAL审批中、RETURNED退回、WITHDRAWN撤回、REJECTED驳回、APPROVED通过',
  `snapshot` json NOT NULL COMMENT '完整申请、结构化方案、阶段、任务、预算及附件清单',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '立项申请版本与操作快照：创建时间',
  PRIMARY KEY (`application_id`,`revision`),
  KEY `operator_id` (`operator_id`),
  CONSTRAINT `activity_application_history_ibfk_1` FOREIGN KEY (`application_id`) REFERENCES `activity_application` (`id`),
  CONSTRAINT `activity_application_history_ibfk_2` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项申请版本与操作快照';

CREATE TABLE `activity_application_participation_scope` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '立项申报的强制参与范围：主键',
  `application_id` bigint NOT NULL COMMENT '立项申报的强制参与范围：关联立项申请，关联activity_application',
  `scope_type` varchar(16) NOT NULL COMMENT '立项申报的强制参与范围：参与范围：SCHOOL学校、COLLEGE学院、DEPARTMENT系、CLASS班级',
  `organization_id` bigint NOT NULL COMMENT '立项申报的强制参与范围：申报时强制参与组织，关联organization',
  `class_id` bigint DEFAULT NULL COMMENT '立项申报的强制参与范围：目标班级，关联student_class',
  `organization_name_snapshot` varchar(500) NOT NULL COMMENT '立项申报的强制参与范围：选择范围时的组织名称快照',
  `target_id` bigint GENERATED ALWAYS AS (coalesce(`class_id`,`organization_id`)) STORED COMMENT '立项申报的强制参与范围：范围去重目标键',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '立项申报的强制参与范围：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scope` (`application_id`,`scope_type`,`target_id`),
  KEY `idx_org` (`organization_id`),
  KEY `idx_class` (`class_id`),
  CONSTRAINT `activity_application_participation_scope_ibfk_1` FOREIGN KEY (`application_id`) REFERENCES `activity_application` (`id`) ON DELETE CASCADE,
  CONSTRAINT `activity_application_participation_scope_ibfk_2` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `activity_application_participation_scope_ibfk_3` FOREIGN KEY (`class_id`) REFERENCES `student_class` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `activity_application_participation_scope_chk_1` CHECK ((((`scope_type` = _utf8mb4'CLASS') and (`class_id` is not null)) or ((`scope_type` in (_utf8mb4'COLLEGE',_utf8mb4'DEPARTMENT',_utf8mb4'SCHOOL')) and (`class_id` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项申报的强制参与范围';

CREATE TABLE `activity_application_undertaking` (
  `application_id` bigint NOT NULL COMMENT '立项申报的承办组织：关联立项申请，关联activity_application',
  `organization_id` bigint NOT NULL COMMENT '立项申报的承办组织：关联组织，关联organization',
  PRIMARY KEY (`application_id`,`organization_id`),
  KEY `organization_id` (`organization_id`),
  CONSTRAINT `activity_application_undertaking_ibfk_1` FOREIGN KEY (`application_id`) REFERENCES `activity_application` (`id`),
  CONSTRAINT `activity_application_undertaking_ibfk_2` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项申报的承办组织';

CREATE TABLE `activity_class_condition` (
  `activity_id` bigint NOT NULL COMMENT '活动报名班级条件表：活动ID，关联activity',
  `class_id` bigint NOT NULL COMMENT '活动报名班级条件表：班级ID，关联student_class',
  PRIMARY KEY (`activity_id`,`class_id`),
  KEY `idx_class_id` (`class_id`),
  CONSTRAINT `fk_acc_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_acc_class` FOREIGN KEY (`class_id`) REFERENCES `student_class` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动报名班级条件表';

CREATE TABLE `activity_fund_application` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动经费申请及当前预算余额：主键',
  `application_no` varchar(48) NOT NULL COMMENT '活动经费申请及当前预算余额：申请流水号',
  `activity_id` bigint DEFAULT NULL COMMENT '活动经费申请及当前预算余额：正式活动，关联activity',
  `source_application_id` bigint NOT NULL COMMENT '活动经费申请及当前预算余额：初始预算来源立项申请，关联activity_application',
  `organizer_org_id` bigint NOT NULL COMMENT '活动经费申请及当前预算余额：主办组织，关联organization',
  `creator_id` bigint NOT NULL COMMENT '活动经费申请及当前预算余额：创建用户，关联sys_user',
  `original_amount` decimal(18,2) NOT NULL COMMENT '活动经费申请及当前预算余额：初始申报金额（元）',
  `requested_amount` decimal(18,2) NOT NULL COMMENT '活动经费申请及当前预算余额：申请经费金额（元）',
  `approved_amount` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '活动经费申请及当前预算余额：当前批准预算（元）',
  `paid_amount` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '活动经费申请及当前预算余额：累计已拨付金额（元）',
  `used_amount` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '活动经费申请及当前预算余额：已使用预算（元，含业务规则计入的采购占用）',
  `awaiting_amount` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '活动经费申请及当前预算余额：待办理占用金额（元）',
  `funding_mode` enum('ADVANCE','REIMBURSEMENT') NOT NULL COMMENT '活动经费申请及当前预算余额：经费模式：ADVANCE事前拨付、REIMBURSEMENT事后报销',
  `application_status` varchar(24) NOT NULL COMMENT '活动经费申请及当前预算余额：经费审批：PENDING待审、APPROVED已批、ADJUSTING调整中、REJECTED驳回、RETURNED退回',
  `version` int NOT NULL DEFAULT '0' COMMENT '活动经费申请及当前预算余额：业务版本号',
  `submit_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '活动经费申请及当前预算余额：提交时间',
  `approve_time` datetime DEFAULT NULL COMMENT '活动经费申请及当前预算余额：审批通过时间',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '活动经费申请及当前预算余额：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `application_no` (`application_no`),
  UNIQUE KEY `source_application_id` (`source_application_id`),
  UNIQUE KEY `activity_id` (`activity_id`),
  KEY `organizer_org_id` (`organizer_org_id`),
  KEY `creator_id` (`creator_id`),
  CONSTRAINT `activity_fund_application_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_fund_application_ibfk_2` FOREIGN KEY (`source_application_id`) REFERENCES `activity_application` (`id`),
  CONSTRAINT `activity_fund_application_ibfk_3` FOREIGN KEY (`organizer_org_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `activity_fund_application_ibfk_4` FOREIGN KEY (`creator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_fund_application_chk_1` CHECK (((`requested_amount` > 0) and (`approved_amount` >= `paid_amount`) and (`paid_amount` >= 0) and (`used_amount` >= 0) and (`awaiting_amount` >= 0) and (`approved_amount` >= (`used_amount` + `awaiting_amount`))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动经费申请及当前预算余额';

CREATE TABLE `activity_participation_scope` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '正式活动当前强制参与范围：主键',
  `activity_id` bigint NOT NULL COMMENT '正式活动当前强制参与范围：正式活动，关联activity',
  `scope_type` varchar(16) NOT NULL COMMENT '正式活动当前强制参与范围：参与范围：SCHOOL学校、COLLEGE学院、DEPARTMENT系、CLASS班级',
  `organization_id` bigint NOT NULL COMMENT '正式活动当前强制参与范围：当前强制参与组织，关联organization',
  `class_id` bigint DEFAULT NULL COMMENT '正式活动当前强制参与范围：目标班级，关联student_class',
  `organization_name_snapshot` varchar(500) NOT NULL COMMENT '正式活动当前强制参与范围：选择范围时的组织名称快照',
  `target_id` bigint GENERATED ALWAYS AS (coalesce(`class_id`,`organization_id`)) STORED COMMENT '正式活动当前强制参与范围：范围去重目标键',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '正式活动当前强制参与范围：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scope` (`activity_id`,`scope_type`,`target_id`),
  KEY `idx_org` (`organization_id`),
  KEY `idx_class` (`class_id`),
  CONSTRAINT `activity_participation_scope_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`) ON DELETE CASCADE,
  CONSTRAINT `activity_participation_scope_ibfk_2` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `activity_participation_scope_ibfk_3` FOREIGN KEY (`class_id`) REFERENCES `student_class` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `activity_participation_scope_chk_1` CHECK ((((`scope_type` = _utf8mb4'CLASS') and (`class_id` is not null)) or ((`scope_type` in (_utf8mb4'COLLEGE',_utf8mb4'DEPARTMENT',_utf8mb4'SCHOOL')) and (`class_id` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='正式活动当前强制参与范围';

CREATE TABLE `activity_update_version` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '生效活动变更的通知版本：主键',
  `activity_id` bigint NOT NULL COMMENT '生效活动变更的通知版本：正式活动，关联activity',
  `amendment_id` bigint DEFAULT NULL COMMENT '生效活动变更的通知版本：变更申请，关联activity_amendment',
  `revision` int NOT NULL COMMENT '生效活动变更的通知版本：业务修订版本',
  `version_key` varchar(80) NOT NULL COMMENT '生效活动变更的通知版本：同一活动变更通知的幂等键',
  `title` varchar(200) NOT NULL COMMENT '生效活动变更的通知版本：业务标题',
  `kind` varchar(40) NOT NULL COMMENT '生效活动变更的通知版本：通知对应的活动变更类别',
  `reason` varchar(500) NOT NULL COMMENT '生效活动变更的通知版本：操作原因',
  `changes` json NOT NULL COMMENT '生效活动变更的通知版本：生效时的字段差异及摘要',
  `ack_required` tinyint NOT NULL COMMENT '生效活动变更的通知版本：是否需要确认知悉',
  `effective_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '生效活动变更的通知版本：变更生效时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `version_key` (`version_key`),
  UNIQUE KEY `amendment_id` (`amendment_id`,`revision`),
  KEY `idx_updates_activity` (`activity_id`,`id`),
  CONSTRAINT `activity_update_version_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `activity_update_version_ibfk_2` FOREIGN KEY (`amendment_id`) REFERENCES `activity_amendment` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='生效活动变更的通知版本';

CREATE TABLE `student` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '学生表：主键',
  `user_id` bigint NOT NULL COMMENT '学生表：关联系统用户ID，关联sys_user',
  `student_no` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '学号',
  `class_id` bigint NOT NULL COMMENT '学生表：所属班级ID，关联student_class',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_id` (`user_id`),
  UNIQUE KEY `uk_student_no` (`student_no`),
  KEY `idx_class_id` (`class_id`),
  CONSTRAINT `fk_student_class` FOREIGN KEY (`class_id`) REFERENCES `student_class` (`id`),
  CONSTRAINT `fk_student_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生表';

CREATE TABLE `activity_approval_instance` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '立项行政审批实例：主键',
  `application_id` bigint NOT NULL COMMENT '立项行政审批实例：关联立项申请，关联activity_application_history',
  `application_version` int NOT NULL COMMENT '立项行政审批实例：立项申请版本，关联activity_application_history',
  `rule_id` bigint NOT NULL COMMENT '立项行政审批实例：匹配的审批规则，关联activity_approval_rule',
  `rule_snapshot` json NOT NULL COMMENT '立项行政审批实例：提交时冻结的审批规则及路线',
  `allow_withdraw` tinyint NOT NULL COMMENT '立项行政审批实例：是否允许撤回',
  `allow_global` tinyint NOT NULL COMMENT '立项行政审批实例：是否允许全局管理员例外办理',
  `current_step` int DEFAULT NULL COMMENT '立项行政审批实例：当前审批序号',
  `approval_status` varchar(32) NOT NULL DEFAULT 'PENDING_APPROVAL' COMMENT '立项行政审批实例：行政审批状态：PENDING_APPROVAL待审、APPROVED通过、RETURNED退回、REJECTED驳回、WITHDRAWN撤回',
  `submit_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '立项行政审批实例：提交时间',
  `finish_time` datetime DEFAULT NULL COMMENT '立项行政审批实例：办结时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_flow_version` (`application_id`,`application_version`),
  UNIQUE KEY `uk_open_flow` (((case when (`approval_status` = _utf8mb4'PENDING_APPROVAL') then `application_id` else NULL end))),
  KEY `rule_id` (`rule_id`),
  CONSTRAINT `activity_approval_instance_ibfk_1` FOREIGN KEY (`application_id`, `application_version`) REFERENCES `activity_application_history` (`application_id`, `revision`),
  CONSTRAINT `activity_approval_instance_ibfk_2` FOREIGN KEY (`rule_id`) REFERENCES `activity_approval_rule` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项行政审批实例';

CREATE TABLE `activity_expense` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '采购、发票、报销及结算单据：主键',
  `fund_id` bigint NOT NULL COMMENT '采购、发票、报销及结算单据：关联活动经费申请，关联activity_fund_application',
  `kind` enum('PURCHASE','CLAIM','INVOICE','CLOSE') NOT NULL COMMENT '采购、发票、报销及结算单据：单据类型：PURCHASE采购、CLAIM报销、INVOICE发票、CLOSE结算',
  `creator` bigint NOT NULL COMMENT '采购、发票、报销及结算单据：创建用户，关联sys_user',
  `stage` varchar(32) NOT NULL COMMENT '采购、发票、报销及结算单据：单据进度：PENDING待审、RETURNED退回、REJECTED驳回、APPROVED已批、IN_PROGRESS执行、COMPLETED完成、AVAILABLE可用、VOIDED作废、PARTIALLY_REIMBURSED部分报销、FULLY_REIMBURSED全部报销、SETTLED已核销、CLOSED已结算',
  `revision` int NOT NULL DEFAULT '1' COMMENT '采购、发票、报销及结算单据：业务修订版本',
  `requested` decimal(18,2) NOT NULL COMMENT '采购、发票、报销及结算单据：申请金额（元）',
  `approved` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '采购、发票、报销及结算单据：审批核定金额（元）',
  `actual` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '采购、发票、报销及结算单据：实际发生金额（元）',
  `form` json NOT NULL COMMENT '采购、发票、报销及结算单据：提交时的单据表单及明细',
  `execution` json DEFAULT NULL COMMENT '采购、发票、报销及结算单据：采购执行明细及证明资料',
  `file_id` bigint DEFAULT NULL COMMENT '采购、发票、报销及结算单据：关联文件，关联sys_file',
  `previous_id` bigint DEFAULT NULL COMMENT '采购、发票、报销及结算单据：前序单据，关联activity_expense',
  `invoice_key` varchar(120) DEFAULT NULL COMMENT '采购、发票、报销及结算单据：有效发票去重键',
  `closed_fund` bigint GENERATED ALWAYS AS (if((`kind` = _utf8mb4'CLOSE'),`fund_id`,NULL)) STORED COMMENT '采购、发票、报销及结算单据：结算单经费去重键',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '采购、发票、报销及结算单据：操作时间',
  `updated` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '采购、发票、报销及结算单据：最后修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `previous_id` (`previous_id`),
  UNIQUE KEY `invoice_key` (`invoice_key`),
  UNIQUE KEY `closed_fund` (`closed_fund`),
  KEY `fund_id` (`fund_id`),
  KEY `creator` (`creator`),
  KEY `file_id` (`file_id`),
  CONSTRAINT `activity_expense_ibfk_1` FOREIGN KEY (`fund_id`) REFERENCES `activity_fund_application` (`id`),
  CONSTRAINT `activity_expense_ibfk_2` FOREIGN KEY (`creator`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_expense_ibfk_3` FOREIGN KEY (`file_id`) REFERENCES `sys_file` (`id`),
  CONSTRAINT `activity_expense_ibfk_4` FOREIGN KEY (`previous_id`) REFERENCES `activity_expense` (`id`),
  CONSTRAINT `activity_expense_chk_1` CHECK (((`requested` >= 0) and (`approved` >= 0) and (`actual` >= 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='采购、发票、报销及结算单据';

CREATE TABLE `activity_fund_approval_instance` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '初始经费和预算调整审批实例：主键',
  `fund_id` bigint NOT NULL COMMENT '初始经费和预算调整审批实例：关联活动经费申请，关联activity_fund_application',
  `version` int NOT NULL COMMENT '初始经费和预算调整审批实例：业务版本号',
  `kind` enum('INITIAL','INCREASE','DECREASE') NOT NULL COMMENT '初始经费和预算调整审批实例：审批类别：INITIAL初始、INCREASE调增、DECREASE调减',
  `submitter_id` bigint NOT NULL COMMENT '初始经费和预算调整审批实例：提交用户，关联sys_user',
  `before_amount` decimal(18,2) NOT NULL COMMENT '初始经费和预算调整审批实例：调整前预算（元）',
  `change_amount` decimal(18,2) NOT NULL COMMENT '初始经费和预算调整审批实例：申请变动金额（元）',
  `target_amount` decimal(18,2) NOT NULL COMMENT '初始经费和预算调整审批实例：目标预算（元）',
  `decision_amount` decimal(18,2) NOT NULL COMMENT '初始经费和预算调整审批实例：财务核定金额（元）',
  `form_snapshot` json NOT NULL COMMENT '初始经费和预算调整审批实例：本次审批的预算明细及表单快照',
  `rule_snapshot` json NOT NULL COMMENT '初始经费和预算调整审批实例：提交时冻结的审批规则及路线',
  `source_revision` int NOT NULL COMMENT '初始经费和预算调整审批实例：来源立项修订版本',
  `file_id` bigint DEFAULT NULL COMMENT '初始经费和预算调整审批实例：关联文件，关联sys_file',
  `current_step` int NOT NULL DEFAULT '1' COMMENT '初始经费和预算调整审批实例：当前审批序号',
  `stage` varchar(24) NOT NULL DEFAULT 'PENDING' COMMENT '初始经费和预算调整审批实例：审批进度：PENDING待审、APPROVED通过、REJECTED驳回、RETURNED退回、CANCELLED取消',
  `submit_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '初始经费和预算调整审批实例：提交时间',
  `finish_time` datetime DEFAULT NULL COMMENT '初始经费和预算调整审批实例：办结时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `fund_id` (`fund_id`,`version`),
  KEY `submitter_id` (`submitter_id`),
  KEY `file_id` (`file_id`),
  CONSTRAINT `activity_fund_approval_instance_ibfk_1` FOREIGN KEY (`fund_id`) REFERENCES `activity_fund_application` (`id`),
  CONSTRAINT `activity_fund_approval_instance_ibfk_2` FOREIGN KEY (`submitter_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_fund_approval_instance_ibfk_3` FOREIGN KEY (`file_id`) REFERENCES `sys_file` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='初始经费和预算调整审批实例';

CREATE TABLE `activity_update_recipient` (
  `version_id` bigint NOT NULL COMMENT '活动变更通知接收及确认记录：变更通知版本，关联activity_update_version',
  `user_id` bigint NOT NULL COMMENT '活动变更通知接收及确认记录：关联用户，关联sys_user',
  `student_id` bigint DEFAULT NULL COMMENT '活动变更通知接收及确认记录：接收学生身份，关联student',
  `notice_id` bigint DEFAULT NULL COMMENT '活动变更通知接收及确认记录：站内通知，关联sys_notice',
  `acknowledged_at` datetime DEFAULT NULL COMMENT '活动变更通知接收及确认记录：学生确认知悉时间',
  `last_reminded` datetime DEFAULT NULL COMMENT '活动变更通知接收及确认记录：最近提醒时间',
  `reminders` json DEFAULT NULL COMMENT '活动变更通知接收及确认记录：历次提醒记录',
  PRIMARY KEY (`version_id`,`user_id`),
  UNIQUE KEY `version_id` (`version_id`,`student_id`),
  UNIQUE KEY `notice_id` (`notice_id`),
  KEY `idx_recipient` (`user_id`,`version_id`),
  KEY `student_id` (`student_id`),
  CONSTRAINT `activity_update_recipient_ibfk_1` FOREIGN KEY (`version_id`) REFERENCES `activity_update_version` (`id`),
  CONSTRAINT `activity_update_recipient_ibfk_2` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_update_recipient_ibfk_3` FOREIGN KEY (`student_id`) REFERENCES `student` (`id`),
  CONSTRAINT `activity_update_recipient_ibfk_4` FOREIGN KEY (`notice_id`) REFERENCES `sys_notice` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动变更通知接收及确认记录';

CREATE TABLE `registration` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动报名表：主键',
  `activity_id` bigint NOT NULL COMMENT '活动报名表：活动ID，关联activity',
  `student_id` bigint NOT NULL COMMENT '活动报名表：学生ID，关联student',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '活动报名表：报名状态：0已取消、1已报名、2延期后待确认',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '报名时间',
  `cancel_time` datetime DEFAULT NULL COMMENT '取消时间',
  `cancel_reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '活动报名表：学生取消、管理代取消或延期冲突等取消原因',
  `confirm_time` datetime DEFAULT NULL COMMENT '确认继续参加时间',
  `source_type` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'SELF' COMMENT '活动报名表：报名来源：SELF自主报名、FORCED强制参与',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_activity_student` (`activity_id`,`student_id`),
  KEY `idx_activity_status` (`activity_id`,`status`),
  KEY `idx_registration_source` (`activity_id`,`source_type`,`status`),
  KEY `idx_student_registration` (`student_id`,`status`,`activity_id`),
  CONSTRAINT `fk_reg_activity` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `fk_reg_student` FOREIGN KEY (`student_id`) REFERENCES `student` (`id`),
  CONSTRAINT `chk_reg_status` CHECK ((`status` in (0,1,2))),
  CONSTRAINT `registration_chk_1` CHECK ((`source_type` in (_utf8mb4'SELF',_utf8mb4'FORCED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动报名表';

CREATE TABLE `schedule_import` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '课表导入记录表：主键',
  `student_id` bigint NOT NULL COMMENT '课表导入记录表：学生ID，关联student',
  `file_id` bigint NOT NULL COMMENT '课表导入记录表：文件ID，关联sys_file',
  `import_status` tinyint NOT NULL DEFAULT '0' COMMENT '状态:0=待处理,1=处理中,2=成功,3=部分成功,4=失败',
  `total_count` int NOT NULL DEFAULT '0' COMMENT '总条数',
  `success_count` int NOT NULL DEFAULT '0' COMMENT '成功条数',
  `fail_count` int NOT NULL DEFAULT '0' COMMENT '失败条数',
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '整体错误信息',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '导入时间',
  PRIMARY KEY (`id`),
  KEY `idx_student_id` (`student_id`),
  KEY `fk_si_file` (`file_id`),
  CONSTRAINT `fk_si_file` FOREIGN KEY (`file_id`) REFERENCES `sys_file` (`id`),
  CONSTRAINT `fk_si_student` FOREIGN KEY (`student_id`) REFERENCES `student` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课表导入记录表';

CREATE TABLE `student_tag` (
  `student_id` bigint NOT NULL COMMENT '学生标签关联表：学生ID，关联student',
  `tag_id` bigint NOT NULL COMMENT '学生标签关联表：标签ID，关联tag',
  PRIMARY KEY (`student_id`,`tag_id`),
  KEY `idx_tag_id` (`tag_id`),
  CONSTRAINT `fk_st_student` FOREIGN KEY (`student_id`) REFERENCES `student` (`id`),
  CONSTRAINT `fk_st_tag` FOREIGN KEY (`tag_id`) REFERENCES `tag` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学生标签关联表';

CREATE TABLE `venue_booking` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '场地预约及占用时段：主键',
  `booking_no` varchar(40) NOT NULL COMMENT '场地预约及占用时段：预约业务编号',
  `venue_id` bigint NOT NULL COMMENT '场地预约及占用时段：预约场地，关联venue',
  `application_id` bigint NOT NULL COMMENT '场地预约及占用时段：关联立项申请，关联activity_application_history',
  `application_version` int NOT NULL COMMENT '场地预约及占用时段：立项申请版本，关联activity_application_history',
  `activity_id` bigint DEFAULT NULL COMMENT '场地预约及占用时段：正式活动，关联activity',
  `organizer_org_id` bigint NOT NULL COMMENT '场地预约及占用时段：主办组织，关联organization',
  `creator_id` bigint NOT NULL COMMENT '场地预约及占用时段：创建用户，关联sys_user',
  `start_time` datetime NOT NULL COMMENT '场地预约及占用时段：占用开始时间',
  `end_time` datetime NOT NULL COMMENT '场地预约及占用时段：占用结束时间',
  `setup_start_time` datetime NOT NULL COMMENT '场地预约及占用时段：布置开始时间',
  `cleanup_end_time` datetime NOT NULL COMMENT '场地预约及占用时段：清场截止时间',
  `participant_count` int NOT NULL COMMENT '场地预约及占用时段：计划使用人数',
  `usage_note` varchar(500) DEFAULT NULL COMMENT '场地预约及占用时段：场地用途说明',
  `booking_status` varchar(20) NOT NULL COMMENT '场地预约及占用时段：预约状态：PENDING待确认、CONFIRMED已确认、CANCELLED已取消、COMPLETED已结束',
  `confirmation_time` datetime DEFAULT NULL COMMENT '场地预约及占用时段：预约确认时间',
  `cancel_time` datetime DEFAULT NULL COMMENT '场地预约及占用时段：预约取消时间',
  `finish_time` datetime DEFAULT NULL COMMENT '场地预约及占用时段：办结时间',
  `revision` int NOT NULL DEFAULT '1' COMMENT '场地预约及占用时段：业务修订版本',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '场地预约及占用时段：创建时间',
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '场地预约及占用时段：更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `booking_no` (`booking_no`),
  KEY `idx_occupancy` (`venue_id`,`booking_status`,`setup_start_time`,`cleanup_end_time`),
  KEY `idx_activity_booking` (`activity_id`,`booking_status`),
  KEY `application_id` (`application_id`,`application_version`),
  KEY `organizer_org_id` (`organizer_org_id`),
  KEY `creator_id` (`creator_id`),
  CONSTRAINT `venue_booking_ibfk_1` FOREIGN KEY (`venue_id`) REFERENCES `venue` (`id`),
  CONSTRAINT `venue_booking_ibfk_2` FOREIGN KEY (`application_id`, `application_version`) REFERENCES `activity_application_history` (`application_id`, `revision`),
  CONSTRAINT `venue_booking_ibfk_3` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `venue_booking_ibfk_4` FOREIGN KEY (`organizer_org_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `venue_booking_ibfk_5` FOREIGN KEY (`creator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `venue_booking_chk_1` CHECK (((`setup_start_time` <= `start_time`) and (`start_time` < `end_time`) and (`end_time` <= `cleanup_end_time`) and (`participant_count` > 0))),
  CONSTRAINT `venue_booking_chk_2` CHECK ((`booking_status` in (_utf8mb4'PENDING',_utf8mb4'CONFIRMED',_utf8mb4'CANCELLED',_utf8mb4'COMPLETED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场地预约及占用时段';

CREATE TABLE `activity_approval_node` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '立项审批冻结节点：主键',
  `instance_id` bigint NOT NULL COMMENT '立项审批冻结节点：审批实例，关联activity_approval_instance',
  `organization_id` bigint NOT NULL COMMENT '立项审批冻结节点：关联组织，关联organization',
  `organization_name` varchar(100) NOT NULL COMMENT '立项审批冻结节点：冻结的审批组织名称',
  `node_name` varchar(100) NOT NULL COMMENT '立项审批冻结节点：审批节点名称',
  `node_sequence` int NOT NULL COMMENT '立项审批冻结节点：节点执行序号',
  `assignment_mode` varchar(32) NOT NULL DEFAULT 'ANY_ADMIN' COMMENT '立项审批冻结节点：审批人员选取方式（ANY_ADMIN为任一合资格管理员）',
  `node_status` varchar(32) NOT NULL COMMENT '立项审批冻结节点：节点状态：WAITING等待、PENDING待审、APPROVED通过、REJECTED驳回、RETURNED退回',
  `process_time` datetime DEFAULT NULL COMMENT '立项审批冻结节点：节点办理时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_flow_step` (`instance_id`,`node_sequence`),
  KEY `idx_node_inbox` (`organization_id`,`node_status`),
  CONSTRAINT `activity_approval_node_ibfk_1` FOREIGN KEY (`instance_id`) REFERENCES `activity_approval_instance` (`id`),
  CONSTRAINT `activity_approval_node_ibfk_2` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项审批冻结节点';

CREATE TABLE `activity_expense_payment` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '报销核销登记：主键',
  `doc` bigint NOT NULL COMMENT '报销核销登记：费用单据，关联activity_expense',
  `actor` bigint NOT NULL COMMENT '报销核销登记：经办用户，关联sys_user',
  `voucher` varchar(100) NOT NULL COMMENT '报销核销登记：财务凭证编号',
  `amount` decimal(18,2) NOT NULL COMMENT '报销核销登记：金额（元）',
  `paid_date` date NOT NULL COMMENT '报销核销登记：财务登记支付日期',
  `method` varchar(100) NOT NULL COMMENT '报销核销登记：支付方式',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '报销核销登记：操作时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `voucher` (`voucher`),
  KEY `doc` (`doc`),
  KEY `actor` (`actor`),
  CONSTRAINT `activity_expense_payment_ibfk_1` FOREIGN KEY (`doc`) REFERENCES `activity_expense` (`id`),
  CONSTRAINT `activity_expense_payment_ibfk_2` FOREIGN KEY (`actor`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_expense_payment_chk_1` CHECK ((`amount` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报销核销登记';

CREATE TABLE `activity_expense_step` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '费用单据审批步骤：主键',
  `doc` bigint NOT NULL COMMENT '费用单据审批步骤：费用单据，关联activity_expense',
  `org_id` bigint NOT NULL COMMENT '费用单据审批步骤：办理组织，关联organization',
  `title` varchar(100) NOT NULL COMMENT '费用单据审批步骤：业务标题',
  `stage` varchar(20) NOT NULL COMMENT '费用单据审批步骤：费用审批：WAITING等待、PENDING待审、APPROVED通过、RETURNED退回、REJECTED驳回、CANCELLED取消',
  `actor` bigint DEFAULT NULL COMMENT '费用单据审批步骤：经办用户，关联sys_user',
  `opinion` varchar(1000) DEFAULT NULL COMMENT '费用单据审批步骤：办理意见',
  `amount` decimal(18,2) DEFAULT NULL COMMENT '费用单据审批步骤：金额（元）',
  `handled` datetime DEFAULT NULL COMMENT '费用单据审批步骤：办理时间',
  PRIMARY KEY (`id`),
  KEY `doc` (`doc`),
  KEY `actor` (`actor`),
  KEY `idx_expense_inbox` (`org_id`,`stage`,`doc`),
  CONSTRAINT `activity_expense_step_ibfk_1` FOREIGN KEY (`doc`) REFERENCES `activity_expense` (`id`),
  CONSTRAINT `activity_expense_step_ibfk_2` FOREIGN KEY (`org_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `activity_expense_step_ibfk_3` FOREIGN KEY (`actor`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='费用单据审批步骤';

CREATE TABLE `activity_fund_approval_node` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '经费审批节点与核定记录：主键',
  `instance_id` bigint NOT NULL COMMENT '经费审批节点与核定记录：审批实例，关联activity_fund_approval_instance',
  `seq` int NOT NULL COMMENT '经费审批节点与核定记录：审批顺序',
  `step_name` varchar(100) NOT NULL COMMENT '经费审批节点与核定记录：审批步骤名称',
  `organization_id` bigint NOT NULL COMMENT '经费审批节点与核定记录：关联组织，关联organization',
  `org_name` varchar(100) NOT NULL COMMENT '经费审批节点与核定记录：组织名称',
  `stage` varchar(24) NOT NULL DEFAULT 'WAITING' COMMENT '经费审批节点与核定记录：节点进度：WAITING等待、PENDING待审、APPROVED通过、REJECTED驳回、RETURNED退回、CANCELLED取消',
  `actor_id` bigint DEFAULT NULL COMMENT '经费审批节点与核定记录：办理用户，关联sys_user',
  `opinion` varchar(1000) DEFAULT NULL COMMENT '经费审批节点与核定记录：办理意见',
  `decision_amount` decimal(18,2) DEFAULT NULL COMMENT '经费审批节点与核定记录：财务核定金额（元）',
  `handled_at` datetime DEFAULT NULL COMMENT '经费审批节点与核定记录：节点处理时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `instance_id` (`instance_id`,`seq`),
  KEY `idx_finance_task` (`organization_id`,`stage`),
  KEY `actor_id` (`actor_id`),
  CONSTRAINT `activity_fund_approval_node_ibfk_1` FOREIGN KEY (`instance_id`) REFERENCES `activity_fund_approval_instance` (`id`),
  CONSTRAINT `activity_fund_approval_node_ibfk_2` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`),
  CONSTRAINT `activity_fund_approval_node_ibfk_3` FOREIGN KEY (`actor_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='经费审批节点与核定记录';

CREATE TABLE `activity_fund_disbursement` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '经费分批拨付登记：主键',
  `fund_id` bigint NOT NULL COMMENT '经费分批拨付登记：关联活动经费申请，关联activity_fund_approval_instance',
  `version` int NOT NULL COMMENT '经费分批拨付登记：业务版本号，关联activity_fund_approval_instance',
  `batch_no` int NOT NULL COMMENT '经费分批拨付登记：拨付批次序号',
  `amount` decimal(18,2) NOT NULL COMMENT '经费分批拨付登记：金额（元）',
  `paid_date` date NOT NULL COMMENT '经费分批拨付登记：财务登记支付日期',
  `method` varchar(64) NOT NULL COMMENT '经费分批拨付登记：支付方式',
  `payee` varchar(150) NOT NULL COMMENT '经费分批拨付登记：收款方',
  `operator_id` bigint NOT NULL COMMENT '经费分批拨付登记：操作用户，关联sys_user',
  `voucher` varchar(100) NOT NULL COMMENT '经费分批拨付登记：财务凭证编号',
  `remark` varchar(500) NOT NULL COMMENT '经费分批拨付登记：业务备注',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '经费分批拨付登记：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `voucher` (`voucher`),
  UNIQUE KEY `fund_id` (`fund_id`,`batch_no`),
  KEY `fund_id_2` (`fund_id`,`version`),
  KEY `operator_id` (`operator_id`),
  CONSTRAINT `activity_fund_disbursement_ibfk_1` FOREIGN KEY (`fund_id`, `version`) REFERENCES `activity_fund_approval_instance` (`fund_id`, `version`),
  CONSTRAINT `activity_fund_disbursement_ibfk_2` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_fund_disbursement_chk_1` CHECK ((`amount` > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='经费分批拨付登记';

CREATE TABLE `activity_invoice_link` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '报销单与发票及采购行的金额分配：主键',
  `claim_id` bigint NOT NULL COMMENT '报销单与发票及采购行的金额分配：报销单，关联activity_expense',
  `invoice_id` bigint NOT NULL COMMENT '报销单与发票及采购行的金额分配：发票单据，关联activity_expense',
  `purchase_id` bigint NOT NULL COMMENT '报销单与发票及采购行的金额分配：采购申请，关联activity_expense',
  `line_no` int NOT NULL COMMENT '报销单与发票及采购行的金额分配：采购明细行号',
  `requested` decimal(18,2) NOT NULL COMMENT '报销单与发票及采购行的金额分配：申请金额（元）',
  `reserved` decimal(18,2) NOT NULL COMMENT '报销单与发票及采购行的金额分配：发票预占金额（元）',
  `settled` decimal(18,2) NOT NULL DEFAULT '0.00' COMMENT '报销单与发票及采购行的金额分配：已核销金额（元）',
  PRIMARY KEY (`id`),
  KEY `claim_id` (`claim_id`),
  KEY `invoice_id` (`invoice_id`),
  KEY `idx_purchase_line` (`purchase_id`,`line_no`),
  CONSTRAINT `activity_invoice_link_ibfk_1` FOREIGN KEY (`claim_id`) REFERENCES `activity_expense` (`id`),
  CONSTRAINT `activity_invoice_link_ibfk_2` FOREIGN KEY (`invoice_id`) REFERENCES `activity_expense` (`id`),
  CONSTRAINT `activity_invoice_link_ibfk_3` FOREIGN KEY (`purchase_id`) REFERENCES `activity_expense` (`id`),
  CONSTRAINT `activity_invoice_link_chk_1` CHECK (((`requested` >= `reserved`) and (`reserved` >= `settled`) and (`settled` >= 0)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报销单与发票及采购行的金额分配';

CREATE TABLE `attendance` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动签到表：主键',
  `registration_id` bigint NOT NULL COMMENT '活动签到表：报名记录ID，关联registration',
  `check_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签到时间',
  `operator_id` bigint NOT NULL COMMENT '活动签到表：签到操作用户（扫码本人或手动补签人），关联sys_user',
  `check_method` enum('MANUAL','QR') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'MANUAL' COMMENT '活动签到表：签到方式：MANUAL手动、QR扫码',
  `check_session_id` bigint DEFAULT NULL COMMENT '活动签到表：签到场次，关联activity_attendance_session',
  `checkout_time` datetime DEFAULT NULL COMMENT '活动签到表：签退时间',
  `checkout_method` enum('MANUAL','QR') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '活动签到表：签退方式：MANUAL手动、QR扫码',
  `checkout_operator_id` bigint DEFAULT NULL COMMENT '活动签到表：签退操作用户，关联sys_user',
  `checkout_session_id` bigint DEFAULT NULL COMMENT '活动签到表：签退场次，关联activity_attendance_session',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_registration_id` (`registration_id`),
  KEY `fk_att_operator` (`operator_id`),
  KEY `check_session_id` (`check_session_id`),
  KEY `checkout_session_id` (`checkout_session_id`),
  KEY `checkout_operator_id` (`checkout_operator_id`),
  CONSTRAINT `attendance_ibfk_1` FOREIGN KEY (`check_session_id`) REFERENCES `activity_attendance_session` (`id`),
  CONSTRAINT `attendance_ibfk_2` FOREIGN KEY (`checkout_session_id`) REFERENCES `activity_attendance_session` (`id`),
  CONSTRAINT `attendance_ibfk_3` FOREIGN KEY (`checkout_operator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_att_operator` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `fk_att_reg` FOREIGN KEY (`registration_id`) REFERENCES `registration` (`id`),
  CONSTRAINT `ck_att_departure` CHECK ((((`checkout_time` is null) and (`checkout_method` is null) and (`checkout_operator_id` is null) and (`checkout_session_id` is null)) or ((`checkout_time` is not null) and (`checkout_time` >= `check_time`) and (`checkout_method` is not null) and (`checkout_operator_id` is not null)))),
  CONSTRAINT `ck_att_qr` CHECK ((((`check_method` = _utf8mb4'QR') = (`check_session_id` is not null)) and (coalesce((`checkout_method` = _utf8mb4'QR'),0) = (`checkout_session_id` is not null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动签到表';

CREATE TABLE `attendance_operation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '签到签退操作流水：主键',
  `registration_id` bigint NOT NULL COMMENT '签到签退操作流水：活动报名，关联registration',
  `session_id` bigint DEFAULT NULL COMMENT '签到签退操作流水：签到或签退场次，关联activity_attendance_session',
  `action` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '签到签退操作流水：扫码签到签退、手动补签或撤销动作',
  `operator_id` bigint NOT NULL COMMENT '签到签退操作流水：操作用户，关联sys_user',
  `reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '签到签退操作流水：操作原因',
  `operated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签到签退操作流水：实际操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_att_history` (`registration_id`,`operated_at`),
  KEY `session_id` (`session_id`),
  KEY `operator_id` (`operator_id`),
  CONSTRAINT `attendance_operation_ibfk_1` FOREIGN KEY (`registration_id`) REFERENCES `registration` (`id`),
  CONSTRAINT `attendance_operation_ibfk_2` FOREIGN KEY (`session_id`) REFERENCES `activity_attendance_session` (`id`),
  CONSTRAINT `attendance_operation_ibfk_3` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='签到签退操作流水';

CREATE TABLE `evaluation` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '活动评价表：主键',
  `registration_id` bigint NOT NULL COMMENT '活动评价表：报名记录ID，关联registration',
  `rating` tinyint NOT NULL COMMENT '评分(1-5星)',
  `content` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '评价内容',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评价时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_registration_id` (`registration_id`),
  CONSTRAINT `fk_eva_reg` FOREIGN KEY (`registration_id`) REFERENCES `registration` (`id`),
  CONSTRAINT `chk_eva_rating` CHECK ((`rating` between 1 and 5))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动评价表';

CREATE TABLE `schedule_course` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '标准化课程表：主键',
  `import_id` bigint NOT NULL COMMENT '标准化课程表：导入记录ID，关联schedule_import',
  `course_name` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '课程名称',
  `course_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '课程编号',
  `teacher_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '教师姓名',
  `weekday` tinyint NOT NULL COMMENT '星期(1-7)',
  `start_section` tinyint NOT NULL COMMENT '开始节次',
  `end_section` tinyint NOT NULL COMMENT '结束节次',
  `start_week` tinyint DEFAULT NULL COMMENT '开始周次',
  `end_week` tinyint DEFAULT NULL COMMENT '结束周次',
  `week_type` tinyint NOT NULL DEFAULT '0' COMMENT '周类型:0=全部,1=单周,2=双周',
  `classroom` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '上课地点',
  `campus` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '校区',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_import_id` (`import_id`),
  CONSTRAINT `fk_sc_import` FOREIGN KEY (`import_id`) REFERENCES `schedule_import` (`id`),
  CONSTRAINT `chk_sc_section` CHECK (((`start_section` >= 1) and (`end_section` >= `start_section`))),
  CONSTRAINT `chk_sc_weekday` CHECK ((`weekday` between 1 and 7)),
  CONSTRAINT `ck_week_kind` CHECK ((`week_type` in (0,1,2)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='标准化课程表';

CREATE TABLE `schedule_import_error` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '课表导入错误明细表：主键',
  `import_id` bigint NOT NULL COMMENT '课表导入错误明细表：导入记录ID，关联schedule_import',
  `row_num` int NOT NULL COMMENT '错误行号',
  `error_type` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '错误类型',
  `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '错误原因',
  `raw_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT '原始数据',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_import_id` (`import_id`),
  CONSTRAINT `fk_sie_import` FOREIGN KEY (`import_id`) REFERENCES `schedule_import` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='课表导入错误明细表';

CREATE TABLE `venue_booking_history` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '场地预约操作版本：主键',
  `booking_id` bigint NOT NULL COMMENT '场地预约操作版本：场地预约，关联venue_booking',
  `operation` varchar(32) NOT NULL COMMENT '场地预约操作版本：操作编码',
  `operator_id` bigint DEFAULT NULL COMMENT '场地预约操作版本：操作用户，关联sys_user',
  `reason` varchar(500) NOT NULL COMMENT '场地预约操作版本：操作原因',
  `snapshot` json NOT NULL COMMENT '场地预约操作版本：本版本操作时的业务内容快照',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '场地预约操作版本：创建时间',
  PRIMARY KEY (`id`),
  KEY `booking_id` (`booking_id`),
  KEY `operator_id` (`operator_id`),
  CONSTRAINT `venue_booking_history_ibfk_1` FOREIGN KEY (`booking_id`) REFERENCES `venue_booking` (`id`),
  CONSTRAINT `venue_booking_history_ibfk_2` FOREIGN KEY (`operator_id`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场地预约操作版本';

CREATE TABLE `activity_approval_record` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '立项审批人员办理记录：主键',
  `node_id` bigint NOT NULL COMMENT '立项审批人员办理记录：审批节点，关联activity_approval_node',
  `approver_id` bigint NOT NULL COMMENT '立项审批人员办理记录：审批用户，关联sys_user',
  `approver_name` varchar(100) NOT NULL COMMENT '立项审批人员办理记录：办理时审批人姓名',
  `action` varchar(20) NOT NULL COMMENT '立项审批人员办理记录：行政审批操作：APPROVE同意、REJECT驳回、RETURN退回',
  `opinion` varchar(1000) NOT NULL COMMENT '立项审批人员办理记录：办理意见',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '立项审批人员办理记录：创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `node_id` (`node_id`),
  KEY `approver_id` (`approver_id`),
  CONSTRAINT `activity_approval_record_ibfk_1` FOREIGN KEY (`node_id`) REFERENCES `activity_approval_node` (`id`),
  CONSTRAINT `activity_approval_record_ibfk_2` FOREIGN KEY (`approver_id`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `activity_approval_record_chk_1` CHECK ((`action` in (_utf8mb4'APPROVE',_utf8mb4'RETURN',_utf8mb4'REJECT',_utf8mb4'WITHDRAW')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='立项审批人员办理记录';

CREATE TABLE `special_grant` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '跨组织专项授权：主键',
  `issuer_org` bigint NOT NULL COMMENT '跨组织专项授权：发起授权组织，关联organization',
  `recipient_org` bigint NOT NULL COMMENT '跨组织专项授权：接受授权组织，关联organization',
  `kind` varchar(32) NOT NULL COMMENT '跨组织专项授权：授权用途：APPROVAL_HANDLE审批、ACCEPTANCE_HANDLE验收、ACTIVITY_VIEW查阅、ACTIVITY_COLLABORATE协作、EXECUTION_MANAGE执行',
  `activity_id` bigint DEFAULT NULL COMMENT '跨组织专项授权：正式活动，关联activity',
  `approval_node` bigint DEFAULT NULL COMMENT '跨组织专项授权：限定的审批节点，关联activity_approval_node',
  `acceptance_record` bigint DEFAULT NULL COMMENT '跨组织专项授权：限定的验收记录，关联activity_execution_record',
  `starts` datetime NOT NULL COMMENT '跨组织专项授权：授权开始时间',
  `ends` datetime NOT NULL COMMENT '跨组织专项授权：授权截止时间',
  `reason` varchar(500) NOT NULL COMMENT '跨组织专项授权：操作原因',
  `issued_by` bigint NOT NULL COMMENT '跨组织专项授权：授权发起用户，关联sys_user',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '跨组织专项授权：操作时间',
  `revoked` datetime DEFAULT NULL COMMENT '跨组织专项授权：撤销时间',
  `revoked_by` bigint DEFAULT NULL COMMENT '跨组织专项授权：撤销用户，关联sys_user',
  `reminded` tinyint NOT NULL DEFAULT '0' COMMENT '跨组织专项授权：是否已发送到期提醒',
  PRIMARY KEY (`id`),
  KEY `idx_recipient` (`recipient_org`,`kind`,`revoked`,`ends`),
  KEY `idx_expiry` (`reminded`,`revoked`,`ends`),
  KEY `issuer_org` (`issuer_org`),
  KEY `activity_id` (`activity_id`),
  KEY `approval_node` (`approval_node`),
  KEY `acceptance_record` (`acceptance_record`),
  KEY `issued_by` (`issued_by`),
  KEY `revoked_by` (`revoked_by`),
  CONSTRAINT `special_grant_ibfk_1` FOREIGN KEY (`issuer_org`) REFERENCES `organization` (`id`),
  CONSTRAINT `special_grant_ibfk_2` FOREIGN KEY (`recipient_org`) REFERENCES `organization` (`id`),
  CONSTRAINT `special_grant_ibfk_3` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`),
  CONSTRAINT `special_grant_ibfk_4` FOREIGN KEY (`approval_node`) REFERENCES `activity_approval_node` (`id`),
  CONSTRAINT `special_grant_ibfk_5` FOREIGN KEY (`acceptance_record`) REFERENCES `activity_execution_record` (`id`),
  CONSTRAINT `special_grant_ibfk_6` FOREIGN KEY (`issued_by`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `special_grant_ibfk_7` FOREIGN KEY (`revoked_by`) REFERENCES `sys_user` (`id`),
  CONSTRAINT `special_grant_chk_1` CHECK (((`issuer_org` <> `recipient_org`) and (`starts` < `ends`))),
  CONSTRAINT `special_grant_chk_2` CHECK ((((`kind` = _utf8mb4'APPROVAL_HANDLE') and (`approval_node` is not null) and (`activity_id` is null) and (`acceptance_record` is null)) or ((`kind` = _utf8mb4'ACCEPTANCE_HANDLE') and (`acceptance_record` is not null) and (`activity_id` is not null) and (`approval_node` is null)) or ((`kind` in (_utf8mb4'ACTIVITY_VIEW',_utf8mb4'ACTIVITY_COLLABORATE',_utf8mb4'EXECUTION_MANAGE')) and (`activity_id` is not null) and (`approval_node` is null) and (`acceptance_record` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='跨组织专项授权';

CREATE TABLE `special_grant_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '专项授权操作记录：主键',
  `grant_id` bigint NOT NULL COMMENT '专项授权操作记录：专项授权，关联special_grant',
  `actor` bigint NOT NULL COMMENT '专项授权操作记录：经办用户，关联sys_user',
  `operation` varchar(64) NOT NULL COMMENT '专项授权操作记录：操作编码',
  `starts` datetime NOT NULL COMMENT '专项授权操作记录：授权开始时间',
  `ends` datetime NOT NULL COMMENT '专项授权操作记录：授权截止时间',
  `created` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '专项授权操作记录：操作时间',
  PRIMARY KEY (`id`),
  KEY `grant_id` (`grant_id`),
  KEY `actor` (`actor`),
  CONSTRAINT `special_grant_log_ibfk_1` FOREIGN KEY (`grant_id`) REFERENCES `special_grant` (`id`),
  CONSTRAINT `special_grant_log_ibfk_2` FOREIGN KEY (`actor`) REFERENCES `sys_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='专项授权操作记录';

-- 仅投影有效内置角色。id 为目录主键，base_id 仅供旧 API 和历史记录使用。
CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW builtin_global_role AS
SELECT id,base_id,code role_code,name role_name,description FROM role_directory
WHERE scope='GLOBAL' AND base_id IS NOT NULL AND enabled=1 AND deleted=0
AND code IN ('ADMIN','STUDENT','ACTIVITY_OWNER');

CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW builtin_org_role AS
SELECT id,base_id,code role_code,name role_name,description FROM role_directory
WHERE scope='ORGANIZATION' AND base_id IS NOT NULL AND enabled=1 AND deleted=0
AND code IN ('ADMIN','ACTIVITY_OWNER','FINANCE_APPROVER','FINANCE_MANAGER');

CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW global_builtin_assignment AS
 SELECT user_id,directory_id role_id FROM role_assignment WHERE kind='GLOBAL';

CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW org_builtin_assignment AS
 SELECT COALESCE(legacy_org_id,id) id,user_id,organization_id,directory_id role_id,
   enabled status,created_at create_time,updated_at update_time,ends_at expires_at
 FROM role_assignment WHERE kind='ORG';

CREATE ALGORITHM=MERGE SQL SECURITY INVOKER VIEW custom_assignment AS
 SELECT id,directory_id,user_id,organization_id,membership_id,data_scope,starts_at,ends_at,enabled,
   revoked_at,remark,operator_id,created_at,updated_at,version,org_key,live_start
 FROM role_assignment WHERE kind IN ('CUSTOM_GLOBAL','CUSTOM_ORG');

CREATE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `approval_staff` AS
select `m`.`organization_id` AS `organization_id`,`m`.`user_id` AS `user_id`,coalesce(nullif(`u`.`real_name`,''),`u`.`username`) AS `displayName`,`p`.`expires` AS `expires`,coalesce(`p`.`special`,0) AS `special`,(case when ((`u`.`status` <> 1) or (`m`.`status` <> 1) or (`g`.`status` <> 1) or (`o`.`status` <> 1)) then '人员或授权停用' when exists(select 1 from (`global_builtin_assignment` `ur`
 join `builtin_global_role` `sr` on((`sr`.`id` = `ur`.`role_id`)))
 where ((`ur`.`user_id` = `u`.`id`) and (`sr`.`role_code` = 'STUDENT'))) then '学生身份' when (`p`.`enabled` = 0) then '已撤销' when ((`g`.`expires_at` <= now()) or (`p`.`expires` <= now())) then '授权过期' else '有效' end) AS `validity` from (((((`sys_user_organization` `m`
 join `sys_user` `u` on((`u`.`id` = `m`.`user_id`)))
 join `organization` `o` on((`o`.`id` = `m`.`organization_id`)))
 join `org_builtin_assignment` `g` on(((`g`.`organization_id` = `o`.`id`) and (`g`.`user_id` = `u`.`id`))))
 join `builtin_org_role` `r` on(((`r`.`id` = `g`.`role_id`) and (`r`.`role_code` = 'ADMIN'))))
 left
 join `approval_person` `p` on(((`p`.`organization_id` = `o`.`id`) and (`p`.`user_id` = `u`.`id`))));

CREATE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `custom_role_status` AS
select `g`.`id` AS `id`,`g`.`directory_id` AS `directory_id`,`g`.`user_id` AS `user_id`,`g`.`organization_id` AS `organization_id`,`g`.`data_scope` AS `data_scope`,`g`.`starts_at` AS `starts_at`,`g`.`ends_at` AS `ends_at`,`g`.`enabled` AS `enabled`,`g`.`revoked_at` AS `revoked_at`,`g`.`remark` AS `remark`,`g`.`operator_id` AS `operator_id`,`g`.`created_at` AS `created_at`,`g`.`updated_at` AS `updated_at`,`g`.`version` AS `version`,(case when (`g`.`revoked_at` is not null) then 'REVOKED' when (`g`.`ends_at` <= now()) then 'EXPIRED' when ((`g`.`enabled` <> 1) or (`d`.`enabled` <> 1) or (`d`.`deleted` <> 0) or (`u`.`status` <> 1) or exists(select 1 from `student` `s`
 where (`s`.`user_id` = `u`.`id`)) or exists(select 1 from (`global_builtin_assignment` `ur`
 join `builtin_global_role` `r` on((`r`.`id` = `ur`.`role_id`)))
 where ((`ur`.`user_id` = `u`.`id`) and (`r`.`role_code` = 'STUDENT'))) or ((`d`.`scope` = 'GLOBAL') and (`g`.`organization_id` is not null)) or ((`d`.`scope` = 'ORGANIZATION') and ((`m`.`id` is null) or (`o`.`status` <> 1) or (find_in_set(convert(`o`.`org_type` using utf8mb4),`d`.`types`) = 0) or ((`g`.`data_scope` = 'ORGANIZATION_AND_DESCENDANTS') and ((`o`.`org_type` not in ('SCHOOL','COLLEGE')) or (`d`.`max_data_scope` <> 'ORGANIZATION_AND_DESCENDANTS'))) or ((`g`.`data_scope` = 'CURRENT_ORGANIZATION') and (`d`.`max_data_scope` = 'SELF'))))) then 'DISABLED' when (`g`.`starts_at` > now()) then 'PENDING' when (`g`.`ends_at` <= (now() + interval 7 day)) then 'EXPIRING' else 'ACTIVE' end) AS `grant_status` from ((((`custom_assignment` `g`
 join `role_directory` `d` on(((`d`.`id` = `g`.`directory_id`) and (`d`.`base_id` is null))))
 join `sys_user` `u` on((`u`.`id` = `g`.`user_id`)))
 left
 join `organization` `o` on((`o`.`id` = `g`.`organization_id`)))
 left
 join `sys_user_organization` `m` on(((`m`.`id` = `g`.`membership_id`) and (`m`.`user_id` = `u`.`id`) and (`m`.`organization_id` = `g`.`organization_id`) and (`m`.`status` = 1))));

CREATE ALGORITHM=UNDEFINED SQL SECURITY INVOKER VIEW `special_grant_active` AS
select `g`.`id` AS `id`,`g`.`issuer_org` AS `issuer_org`,`g`.`recipient_org` AS `recipient_org`,`g`.`kind` AS `kind`,`g`.`activity_id` AS `activity_id`,`g`.`approval_node` AS `approval_node`,`g`.`acceptance_record` AS `acceptance_record`,`g`.`starts` AS `starts`,`g`.`ends` AS `ends`,`g`.`reason` AS `reason`,`g`.`issued_by` AS `issued_by`,`g`.`created` AS `created`,`g`.`revoked` AS `revoked`,`g`.`revoked_by` AS `revoked_by`,`g`.`reminded` AS `reminded` from ((`special_grant` `g`
 join `organization` `src` on(((`src`.`id` = `g`.`issuer_org`) and (`src`.`status` = 1))))
 join `organization` `dst` on(((`dst`.`id` = `g`.`recipient_org`) and (`dst`.`status` = 1))))
 where ((`g`.`revoked` is null) and (now() >= `g`.`starts`) and (now() < `g`.`ends`) and (exists(select 1 from ((`activity_approval_node` `n`
 join `activity_approval_instance` `i` on((`i`.`id` = `n`.`instance_id`)))
 join `activity_application` `p` on(((`p`.`id` = `i`.`application_id`) and (`p`.`revision` = `i`.`application_version`))))
 where ((`n`.`id` = `g`.`approval_node`) and (`n`.`organization_id` = `g`.`issuer_org`) and (`n`.`node_sequence` = `i`.`current_step`) and (`n`.`node_status` = 'PENDING') and (`i`.`approval_status` = 'PENDING_APPROVAL') and (`p`.`application_status` = 'PENDING_APPROVAL'))) or exists(select 1 from ((`activity` `a`
 join `activity_organization` `h` on(((`h`.`activity_id` = `a`.`id`) and (`h`.`organization_role` = 'HOST'))))
 join `organization` `host` on(((`host`.`id` = `h`.`organization_id`) and (`host`.`status` = 1))))
 where ((`a`.`id` = `g`.`activity_id`) and (`a`.`status` in (2,3,4)) and (((`g`.`acceptance_record` is not null) and exists(select 1 from `activity_execution_record` `e`
 where ((`e`.`id` = `g`.`acceptance_record`) and (`e`.`activity_id` = `a`.`id`) and (`e`.`stage` = 'PENDING') and (`e`.`reviewer_org` = `g`.`issuer_org`) and exists(select 1 from `activity_execution_record` `newer`
 where ((`newer`.`activity_id` = `a`.`id`) and (`newer`.`revision` > `e`.`revision`))) is false))) or ((`g`.`acceptance_record` is null) and (`h`.`organization_id` = `g`.`issuer_org`) and ((`g`.`kind` <> 'ACTIVITY_COLLABORATE') or exists(select 1 from `activity_organization` `l`
 where ((`l`.`activity_id` = `a`.`id`) and (`l`.`organization_role` = 'UNDERTAKING') and (`l`.`organization_id` = `g`.`recipient_org`))))))))));
