-- ============================================================
-- 信工学院活动综合管理系统  数据库结构 (Phase 1 最终确认版)
-- MySQL 8.x / utf8mb4 / InnoDB
-- ============================================================

CREATE DATABASE IF NOT EXISTS activity_manage
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE activity_manage;

-- ------------------------------------------------------------
-- 1. 权限
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_user (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
  username    VARCHAR(50)  NOT NULL COMMENT '登录账号',
  password    VARCHAR(100) NOT NULL COMMENT '密码(BCrypt哈希)',
  real_name   VARCHAR(50)  NOT NULL COMMENT '真实姓名',
  phone       VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
  email       VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态:0=禁用,1=启用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表';

CREATE TABLE IF NOT EXISTS sys_role (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  role_code   VARCHAR(50) NOT NULL COMMENT '角色编码',
  role_name   VARCHAR(50) NOT NULL COMMENT '角色名称',
  description VARCHAR(200) DEFAULT NULL COMMENT '角色描述',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统角色表';

CREATE TABLE IF NOT EXISTS sys_user_role (
  user_id BIGINT NOT NULL COMMENT '用户ID',
  role_id BIGINT NOT NULL COMMENT '角色ID',
  PRIMARY KEY (user_id, role_id),
  KEY idx_role_id (role_id),
  CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES sys_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户角色关联表';

-- ------------------------------------------------------------
-- 2. 组织：专业 -> 年级 -> 班级 -> 学生
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS major (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '专业ID',
  major_code  VARCHAR(50)  NOT NULL COMMENT '专业编码',
  major_name  VARCHAR(100) NOT NULL COMMENT '专业名称',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_major_code (major_code),
  UNIQUE KEY uk_major_name (major_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='专业表';

CREATE TABLE IF NOT EXISTS grade (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '年级ID',
  major_id    BIGINT      NOT NULL COMMENT '所属专业ID',
  grade_name  VARCHAR(50) NOT NULL COMMENT '年级名称(如2023级)',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_major_grade (major_id, grade_name),
  KEY idx_major_id (major_id),
  CONSTRAINT fk_grade_major FOREIGN KEY (major_id) REFERENCES major(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='年级表';

CREATE TABLE IF NOT EXISTS student_class (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '班级ID',
  grade_id    BIGINT       NOT NULL COMMENT '所属年级ID',
  class_name  VARCHAR(100) NOT NULL COMMENT '班级名称',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_grade_class (grade_id, class_name),
  KEY idx_grade_id (grade_id),
  CONSTRAINT fk_class_grade FOREIGN KEY (grade_id) REFERENCES grade(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='班级表';

CREATE TABLE IF NOT EXISTS student (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '学生ID',
  user_id     BIGINT      NOT NULL COMMENT '关联系统用户ID',
  student_no  VARCHAR(30) NOT NULL COMMENT '学号',
  class_id    BIGINT      NOT NULL COMMENT '所属班级ID',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_id (user_id),
  UNIQUE KEY uk_student_no (student_no),
  KEY idx_class_id (class_id),
  CONSTRAINT fk_student_user  FOREIGN KEY (user_id)  REFERENCES sys_user(id),
  CONSTRAINT fk_student_class FOREIGN KEY (class_id) REFERENCES student_class(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生表';

-- ------------------------------------------------------------
-- 3. 活动类型 / 标签
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS activity_type (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '活动类型ID',
  type_code   VARCHAR(50)  NOT NULL COMMENT '类型编码',
  type_name   VARCHAR(100) NOT NULL COMMENT '类型名称',
  sort_order  INT          NOT NULL DEFAULT 0 COMMENT '排序',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_type_code (type_code),
  UNIQUE KEY uk_type_name (type_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动类型表';

CREATE TABLE IF NOT EXISTS tag (
  id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '标签ID',
  tag_name    VARCHAR(50) NOT NULL COMMENT '标签名称',
  tag_type    TINYINT     NOT NULL COMMENT '标签类型:1=兴趣,2=技能',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_tag_name_type (tag_name, tag_type),
  CONSTRAINT chk_tag_type CHECK (tag_type IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='标签表';

-- ------------------------------------------------------------
-- 4. 活动
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS activity (
  id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '活动ID',
  activity_name     VARCHAR(200) NOT NULL COMMENT '活动名称',
  type_id           BIGINT       NOT NULL COMMENT '活动类型ID',
  description       TEXT         COMMENT '活动简介',
  location          VARCHAR(200) COMMENT '活动地点',
  start_time        DATETIME     NOT NULL COMMENT '活动开始时间',
  end_time          DATETIME     NOT NULL COMMENT '活动结束时间',
  signup_start_time DATETIME     COMMENT '报名开始时间',
  signup_end_time   DATETIME     NOT NULL COMMENT '报名截止时间',
  max_participants  INT          NOT NULL COMMENT '人数上限(0=不限人数)',
  status            TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0=草稿,1=待审核,2=已发布,3=进行中,4=已结束,5=已取消',
  creator_id        BIGINT       NOT NULL COMMENT '创建人(活动负责人)ID',
  cancel_reason     VARCHAR(200) COMMENT '取消原因(取消时必填)',
  create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_type_id (type_id),
  KEY idx_creator_id (creator_id),
  KEY idx_status_start (status, start_time),
  CONSTRAINT fk_activity_type    FOREIGN KEY (type_id)    REFERENCES activity_type(id),
  CONSTRAINT fk_activity_creator FOREIGN KEY (creator_id) REFERENCES sys_user(id),
  CONSTRAINT chk_activity_time   CHECK (end_time > start_time),
  CONSTRAINT chk_signup_time     CHECK (signup_end_time <= start_time),
  CONSTRAINT chk_signup_range    CHECK (signup_start_time IS NULL OR signup_end_time >= signup_start_time),
  CONSTRAINT chk_activity_status CHECK (status BETWEEN 0 AND 5),
  CONSTRAINT chk_activity_max    CHECK (max_participants >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动表';

CREATE TABLE IF NOT EXISTS activity_audit (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '审核记录ID',
  activity_id   BIGINT       NOT NULL COMMENT '活动ID',
  auditor_id    BIGINT       NOT NULL COMMENT '审核人(管理员)ID',
  audit_result  TINYINT      NOT NULL COMMENT '审核结果:1=通过,2=驳回',
  reject_reason VARCHAR(500) COMMENT '驳回原因',
  audit_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '审核时间',
  PRIMARY KEY (id),
  KEY idx_activity_id (activity_id),
  CONSTRAINT fk_audit_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_audit_auditor  FOREIGN KEY (auditor_id)  REFERENCES sys_user(id),
  CONSTRAINT chk_audit_result  CHECK (audit_result IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动审核记录表';

-- 报名条件关系表（每条关系单独存储，禁止逗号拼接）
CREATE TABLE IF NOT EXISTS activity_major_condition (
  activity_id BIGINT NOT NULL COMMENT '活动ID',
  major_id    BIGINT NOT NULL COMMENT '专业ID',
  PRIMARY KEY (activity_id, major_id),
  KEY idx_major_id (major_id),
  CONSTRAINT fk_amc_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_amc_major    FOREIGN KEY (major_id)    REFERENCES major(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动报名专业条件表';

CREATE TABLE IF NOT EXISTS activity_grade_condition (
  activity_id BIGINT NOT NULL COMMENT '活动ID',
  grade_id    BIGINT NOT NULL COMMENT '年级ID',
  PRIMARY KEY (activity_id, grade_id),
  KEY idx_grade_id (grade_id),
  CONSTRAINT fk_agc_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_agc_grade    FOREIGN KEY (grade_id)    REFERENCES grade(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动报名年级条件表';

CREATE TABLE IF NOT EXISTS activity_class_condition (
  activity_id BIGINT NOT NULL COMMENT '活动ID',
  class_id    BIGINT NOT NULL COMMENT '班级ID',
  PRIMARY KEY (activity_id, class_id),
  KEY idx_class_id (class_id),
  CONSTRAINT fk_acc_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_acc_class    FOREIGN KEY (class_id)    REFERENCES student_class(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动报名班级条件表';

CREATE TABLE IF NOT EXISTS activity_skill_condition (
  activity_id BIGINT NOT NULL COMMENT '活动ID',
  tag_id      BIGINT NOT NULL COMMENT '技能标签ID',
  PRIMARY KEY (activity_id, tag_id),
  KEY idx_tag_id (tag_id),
  CONSTRAINT fk_asc_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_asc_tag      FOREIGN KEY (tag_id)      REFERENCES tag(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动报名技能条件表';

-- ------------------------------------------------------------
-- 5. 报名 / 签到 / 评价
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS registration (
  id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '报名记录ID',
  activity_id BIGINT   NOT NULL COMMENT '活动ID',
  student_id  BIGINT   NOT NULL COMMENT '学生ID',
  status      TINYINT  NOT NULL DEFAULT 1 COMMENT '报名状态:1=已报名,0=已取消',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '报名时间',
  cancel_time DATETIME COMMENT '取消时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_activity_student (activity_id, student_id),
  KEY idx_student_id (student_id),
  KEY idx_activity_status (activity_id, status),
  CONSTRAINT fk_reg_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_reg_student  FOREIGN KEY (student_id)  REFERENCES student(id),
  CONSTRAINT chk_reg_status  CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动报名表';

CREATE TABLE IF NOT EXISTS attendance (
  id              BIGINT   NOT NULL AUTO_INCREMENT COMMENT '签到记录ID',
  registration_id BIGINT   NOT NULL COMMENT '报名记录ID',
  check_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '签到时间',
  operator_id     BIGINT   NOT NULL COMMENT '签到操作人(负责人)ID',
  PRIMARY KEY (id),
  UNIQUE KEY uk_registration_id (registration_id),
  CONSTRAINT fk_att_reg      FOREIGN KEY (registration_id) REFERENCES registration(id),
  CONSTRAINT fk_att_operator FOREIGN KEY (operator_id)     REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动签到表';

CREATE TABLE IF NOT EXISTS evaluation (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '评价ID',
  registration_id BIGINT       NOT NULL COMMENT '报名记录ID',
  rating          TINYINT      NOT NULL COMMENT '评分(1-5星)',
  content         VARCHAR(500) COMMENT '评价内容',
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评价时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_registration_id (registration_id),
  CONSTRAINT fk_eva_reg    FOREIGN KEY (registration_id) REFERENCES registration(id),
  CONSTRAINT chk_eva_rating CHECK (rating BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动评价表';

-- ------------------------------------------------------------
-- 6. 文件 / 活动成果
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_file (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '文件ID',
  original_name VARCHAR(255) NOT NULL COMMENT '原始文件名',
  storage_name  VARCHAR(255) NOT NULL COMMENT '存储文件名',
  storage_path  VARCHAR(500) NOT NULL COMMENT '存储路径',
  url           VARCHAR(500) COMMENT '访问URL',
  content_type  VARCHAR(100) COMMENT '文件类型',
  file_size     BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小(字节)',
  uploader_id   BIGINT       NOT NULL COMMENT '上传人ID',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (id),
  KEY idx_uploader_id (uploader_id),
  CONSTRAINT fk_file_uploader FOREIGN KEY (uploader_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统文件表';

CREATE TABLE IF NOT EXISTS activity_result (
  id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '成果ID',
  activity_id BIGINT   NOT NULL COMMENT '活动ID',
  file_id     BIGINT   NOT NULL COMMENT '文件ID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (id),
  KEY idx_activity_id (activity_id),
  UNIQUE KEY uk_file_id (file_id),
  CONSTRAINT fk_ar_activity FOREIGN KEY (activity_id) REFERENCES activity(id),
  CONSTRAINT fk_ar_file     FOREIGN KEY (file_id)     REFERENCES sys_file(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='活动成果照片表';

-- ------------------------------------------------------------
-- 7. 课表导入
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS schedule_import (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '导入记录ID',
  student_id    BIGINT       NOT NULL COMMENT '学生ID',
  file_id       BIGINT       NOT NULL COMMENT '文件ID',
  import_status TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0=待处理,1=处理中,2=成功,3=部分成功,4=失败',
  total_count   INT          NOT NULL DEFAULT 0 COMMENT '总条数',
  success_count INT          NOT NULL DEFAULT 0 COMMENT '成功条数',
  fail_count    INT          NOT NULL DEFAULT 0 COMMENT '失败条数',
  error_message VARCHAR(500) COMMENT '整体错误信息',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '导入时间',
  PRIMARY KEY (id),
  KEY idx_student_id (student_id),
  CONSTRAINT fk_si_student FOREIGN KEY (student_id) REFERENCES student(id),
  CONSTRAINT fk_si_file    FOREIGN KEY (file_id)    REFERENCES sys_file(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='课表导入记录表';

CREATE TABLE IF NOT EXISTS schedule_import_error (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '错误ID',
  import_id     BIGINT       NOT NULL COMMENT '导入记录ID',
  row_num       INT          NOT NULL COMMENT '错误行号',
  error_type    VARCHAR(50)  NOT NULL COMMENT '错误类型',
  error_message VARCHAR(500) NOT NULL COMMENT '错误原因',
  raw_data      TEXT         COMMENT '原始数据',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_import_id (import_id),
  CONSTRAINT fk_sie_import FOREIGN KEY (import_id) REFERENCES schedule_import(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='课表导入错误明细表';

-- 标准课程表（字段以真实课表为准，Phase 9.3 补充课程编号/单双周/校区）
CREATE TABLE IF NOT EXISTS schedule_course (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '课程ID',
  student_id    BIGINT       NOT NULL COMMENT '学生ID',
  import_id     BIGINT       NOT NULL COMMENT '导入记录ID',
  course_name   VARCHAR(200) NOT NULL COMMENT '课程名称',
  course_code   VARCHAR(50)  COMMENT '课程编号',
  teacher_name  VARCHAR(100) COMMENT '教师姓名',
  weekday       TINYINT      NOT NULL COMMENT '星期(1-7)',
  start_section TINYINT      NOT NULL COMMENT '开始节次',
  end_section   TINYINT      NOT NULL COMMENT '结束节次',
  start_week    TINYINT      COMMENT '开始周次',
  end_week      TINYINT      COMMENT '结束周次',
  week_type     TINYINT      NOT NULL DEFAULT 0 COMMENT '周类型:0=全部,1=单周,2=双周',
  classroom     VARCHAR(100) COMMENT '上课地点',
  campus        VARCHAR(50)  COMMENT '校区',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_student_id (student_id),
  KEY idx_import_id (import_id),
  CONSTRAINT fk_sc_student FOREIGN KEY (student_id) REFERENCES student(id),
  CONSTRAINT fk_sc_import  FOREIGN KEY (import_id)  REFERENCES schedule_import(id),
  CONSTRAINT chk_sc_weekday CHECK (weekday BETWEEN 1 AND 7),
  CONSTRAINT chk_sc_section CHECK (start_section >= 1 AND end_section >= start_section)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='标准化课程表';

-- ------------------------------------------------------------
-- 8. 学生标签
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS student_tag (
  student_id BIGINT NOT NULL COMMENT '学生ID',
  tag_id     BIGINT NOT NULL COMMENT '标签ID',
  PRIMARY KEY (student_id, tag_id),
  KEY idx_tag_id (tag_id),
  CONSTRAINT fk_st_student FOREIGN KEY (student_id) REFERENCES student(id),
  CONSTRAINT fk_st_tag     FOREIGN KEY (tag_id)      REFERENCES tag(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生标签关联表';

-- ------------------------------------------------------------
-- 9. 微信身份绑定（微信小程序登录入口，Phase 15 新增）
--    微信身份只是 sys_user 的另一个登录入口，不参与任何业务判定；
--    角色仍由 sys_user_role 决定，登录态仍是 Redis LoginUser。
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS sys_user_wechat (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '绑定ID',
  user_id         BIGINT       NOT NULL COMMENT '关联系统用户ID',
  openid          VARCHAR(100) NOT NULL COMMENT '微信小程序openid',
  unionid         VARCHAR(100) DEFAULT NULL COMMENT '微信unionid(当前不参与业务逻辑)',
  bind_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '绑定时间',
  last_login_time DATETIME     DEFAULT NULL COMMENT '最近一次微信登录时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_openid (openid),
  UNIQUE KEY uk_user_id (user_id),
  KEY idx_unionid (unionid),
  CONSTRAINT fk_uw_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='微信身份绑定表';
