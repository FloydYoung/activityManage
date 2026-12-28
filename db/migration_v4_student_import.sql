-- ============================================================
-- 迁移 v4：学生批量导入批次持久化 + 首次改密持久化
--
-- 说明：
--   1. sys_user 增加 must_change_password，默认 0，老用户不受影响；
--   2. student_import_batch 保存批次摘要，不保存 Excel 原文件内容；
--   3. student_import_row 保存逐行结果，临时密码只保存 AES-GCM 密文，
--      明文只通过授权凭据下载接口临时生成，不写日志、不写数据库；
--   4. 过期批次由应用定时删除，明细通过 ON DELETE CASCADE 一并清理。
-- ============================================================

ALTER TABLE sys_user
  ADD COLUMN must_change_password TINYINT NOT NULL DEFAULT 0
  COMMENT '首次登录/管理员重置后是否必须先修改密码:0=否,1=是'
  AFTER status;

CREATE TABLE IF NOT EXISTS student_import_batch (
  id                      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '批次ID',
  batch_no                VARCHAR(40)  NOT NULL COMMENT '批次公开标识(随机)',
  admin_user_id           BIGINT       NOT NULL COMMENT '创建批次的管理员ID',
  status                  VARCHAR(20)  NOT NULL DEFAULT 'PREVIEW' COMMENT 'PREVIEW/PROCESSING/COMPLETED/FAILED',
  expires_at              DATETIME     NOT NULL COMMENT '批次过期时间',
  source_filename         VARCHAR(255) DEFAULT NULL COMMENT '上传文件名(仅摘要)',
  file_size               BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小(字节)',
  file_sha256             CHAR(64)     DEFAULT NULL COMMENT '文件SHA-256摘要',
  total_count             INT          NOT NULL DEFAULT 0 COMMENT '总行数',
  success_count           INT          NOT NULL DEFAULT 0 COMMENT '成功数',
  skipped_count           INT          NOT NULL DEFAULT 0 COMMENT '跳过数',
  failed_count            INT          NOT NULL DEFAULT 0 COMMENT '失败数',
  error_message           VARCHAR(500) DEFAULT NULL COMMENT '批次级错误',
  processing_started_at   DATETIME     DEFAULT NULL COMMENT '开始确认时间',
  completed_at            DATETIME     DEFAULT NULL COMMENT '完成时间',
  credential_downloaded_at DATETIME    DEFAULT NULL COMMENT '最近一次凭据下载时间',
  credential_deleted_at   DATETIME     DEFAULT NULL COMMENT '凭据密文删除时间',
  created_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_import_batch_no (batch_no),
  KEY idx_import_batch_admin (admin_user_id, status),
  KEY idx_import_batch_expires (expires_at),
  CONSTRAINT fk_import_batch_admin FOREIGN KEY (admin_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生名单导入批次';

CREATE TABLE IF NOT EXISTS student_import_row (
  id                      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '明细ID',
  batch_id                BIGINT       NOT NULL COMMENT '批次ID',
  row_num                 INT          NOT NULL COMMENT 'Excel行号',
  student_no              VARCHAR(30)  DEFAULT NULL COMMENT '学号',
  real_name               VARCHAR(50)  DEFAULT NULL COMMENT '姓名',
  phone                   VARCHAR(20)  DEFAULT NULL COMMENT '手机号',
  major_name              VARCHAR(100) DEFAULT NULL COMMENT '专业名称',
  grade_name              VARCHAR(50)  DEFAULT NULL COMMENT '年级名称',
  class_name              VARCHAR(100) DEFAULT NULL COMMENT '班级名称',
  class_id                BIGINT       DEFAULT NULL COMMENT '解析后的班级ID',
  status                  VARCHAR(20)  NOT NULL COMMENT 'IMPORTABLE/SKIP/CONFLICT/INVALID/SUCCESS/FAILED',
  message                 VARCHAR(500) DEFAULT NULL COMMENT '预览/执行说明',
  student_id              BIGINT       DEFAULT NULL COMMENT '导入后的学生ID',
  user_id                 BIGINT       DEFAULT NULL COMMENT '导入后的账号ID',
  credential_ciphertext   TEXT         DEFAULT NULL COMMENT '临时密码AES-GCM密文(不保存明文)',
  credential_downloaded_at DATETIME    DEFAULT NULL COMMENT '凭据下载时间',
  credential_deleted_at   DATETIME     DEFAULT NULL COMMENT '凭据密文删除时间',
  created_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_import_row_batch_row (batch_id, row_num),
  KEY idx_import_row_batch_status (batch_id, status),
  CONSTRAINT fk_import_row_batch FOREIGN KEY (batch_id)
    REFERENCES student_import_batch(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生名单导入明细';
