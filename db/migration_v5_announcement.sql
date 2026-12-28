-- ============================================================
-- 迁移 v5：管理员公告与定向发送
--
-- 说明：
--   1. 新增 announcement 公告主表，保存标题/正文/发送人/范围/状态/统计摘要；
--   2. 不新增公告接收人表，接收明细继续使用 sys_notice（notice_type=ANNOUNCEMENT，
--      biz_type=ANNOUNCEMENT，biz_id=announcement.id）；
--   3. 不修改 sys_notice 现有字段、索引、外键；
--   4. 第一版 status：0=草稿，1=已发送；不支持撤回/定时/有效期。
-- ============================================================

CREATE TABLE IF NOT EXISTS announcement (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '公告ID',
  title           VARCHAR(200) NOT NULL COMMENT '公告标题',
  content         TEXT         NOT NULL COMMENT '公告正文（发送时需兼容 sys_notice.content 1000 字符）',
  sender_id       BIGINT       NOT NULL COMMENT '创建公告的管理员用户ID',
  target_scope    VARCHAR(20)  NOT NULL COMMENT '范围:ALL/MAJOR/GRADE/CLASS/STUDENT',
  target_ids      TEXT         DEFAULT NULL COMMENT '范围目标ID集合(JSON数组文本；ALL为空数组)',
  target_desc     VARCHAR(500) NOT NULL DEFAULT '' COMMENT '发送范围展示说明',
  status          TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0=草稿,1=已发送',
  recipient_count INT          NOT NULL DEFAULT 0 COMMENT '实际接收人数(发送时写入)',
  sent_at         DATETIME     DEFAULT NULL COMMENT '发送时间',
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_announcement_status_time (status, create_time),
  KEY idx_announcement_sender_time (sender_id, create_time),
  CONSTRAINT fk_announcement_sender FOREIGN KEY (sender_id) REFERENCES sys_user(id),
  CONSTRAINT chk_announcement_status CHECK (status IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='管理员公告';
