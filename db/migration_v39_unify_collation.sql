-- v38 → v39。仅用 mysql 批处理，遇错立即停止，不使用 --force。
-- 先停写并完整备份，在恢复库演练并确认无唯一键冲突。DDL 隐式提交。
-- 中断时检查下列剩余表及字段，核对定义后可重跑；完整恢复使用独立空库导入迁移前备份。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET SESSION lock_wait_timeout=15;
SELECT DATABASE() AS target_schema, @@collation_database AS db_collation;
SELECT table_name,table_collation FROM information_schema.tables
 WHERE table_schema=DATABASE() AND table_collation='utf8mb4_unicode_ci';
SELECT c.table_name,column_name FROM information_schema.columns c JOIN information_schema.tables t
 USING(table_schema,table_name) WHERE c.table_schema=DATABASE() AND table_type='BASE TABLE'
 AND collation_name='utf8mb4_unicode_ci';
SET @valid = @@foreign_key_checks=1 AND @@collation_database IN ('utf8mb4_unicode_ci','utf8mb4_0900_ai_ci')
 AND (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE')=88
 AND (SELECT COUNT(*) FROM information_schema.columns c JOIN information_schema.tables t USING(table_schema,table_name)
      WHERE c.table_schema=DATABASE() AND table_type='BASE TABLE')=787
 AND (SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND collation_name='ascii_bin'
      AND (table_name,column_name) IN (('organization','org_type'),('activity_organization','organization_role')))=2
 AND (SELECT COUNT(*) FROM function_permission WHERE code IN ('venue:usage','application:plan','attendance:sessions'))=3;
SET @ddl=IF(@valid,'SELECT 1','ABORT__CHECK_V38_BASELINE');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `activity_name` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''活动名称'',
  MODIFY COLUMN `description` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT ''活动简介'',
  MODIFY COLUMN `location` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''活动地点'',
  MODIFY COLUMN `cancel_reason` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''取消原因(取消时必填)'',
  MODIFY COLUMN `attendance_mode` enum(''CHECK_IN_ONLY'',''CHECK_IN_OUT'') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT ''CHECK_IN_ONLY''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_application' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_application`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `application_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `activity_location` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL,
  MODIFY COLUMN `application_status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT ''DRAFT'',
  MODIFY COLUMN `attendance_mode` enum(''CHECK_IN_ONLY'',''CHECK_IN_OUT'') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT ''CHECK_IN_ONLY''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_application_attachment' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_application_attachment`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `category` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_application_budget' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_application_budget`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `budget_item` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `unit` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `purpose` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL,
  MODIFY COLUMN `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_application_history' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_application_history`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `operation` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `application_status` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_application_undertaking' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_application_undertaking`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_attendance_session' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_attendance_session`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `kind` enum(''CHECK_IN'',''CHECK_OUT'') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_audit' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_audit`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `reject_reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''驳回原因''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_change_log' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_change_log`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `batch_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''同一次操作的批次号'',
  MODIFY COLUMN `change_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''变更类型:POSTPONE/KEY_CHANGE/CANCEL/ARCHIVE/ATTENDANCE_CORRECTION'',
  MODIFY COLUMN `field_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''变更字段(关键信息变更时使用)'',
  MODIFY COLUMN `old_value` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''变更前值'',
  MODIFY COLUMN `new_value` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''变更后值'',
  MODIFY COLUMN `reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''操作原因''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_class_condition' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_class_condition`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_grade_condition' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_grade_condition`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_interest_tag' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_interest_tag`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_major_condition' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_major_condition`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_organization' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_organization`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_result' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_result`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_skill_condition' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_skill_condition`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='activity_type' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `activity_type`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `type_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''类型编码'',
  MODIFY COLUMN `type_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''类型名称''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='announcement' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `announcement`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''公告标题'',
  MODIFY COLUMN `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''公告正文（发送时需兼容 sys_notice.content 1000 字符）'',
  MODIFY COLUMN `target_scope` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''范围:ALL/MAJOR/GRADE/CLASS/STUDENT'',
  MODIFY COLUMN `target_ids` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT ''范围目标ID集合(JSON数组文本；ALL为空数组)'',
  MODIFY COLUMN `target_desc` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT '''' COMMENT ''发送范围展示说明''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='attendance' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `attendance`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `check_method` enum(''MANUAL'',''QR'') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT ''MANUAL'',
  MODIFY COLUMN `checkout_method` enum(''MANUAL'',''QR'') CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='attendance_operation' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `attendance_operation`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `action` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='evaluation' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `evaluation`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `content` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''评价内容''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='grade' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `grade`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `grade_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''年级名称(如2023级)''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='major' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `major`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `major_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''专业编码'',
  MODIFY COLUMN `major_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''专业名称''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='organization' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `organization`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `org_code` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `org_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  MODIFY COLUMN `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='registration' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `registration`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `cancel_reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''鍙栨秷鍘熷洜(瀛︾敓鍙栨秷/绠＄悊鍛樹唬鍙栨秷/寤舵湡鍐茬獊鑷姩鍙栨秷)'',
  MODIFY COLUMN `source_type` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT ''SELF''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='schedule_course' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `schedule_course`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `course_name` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''课程名称'',
  MODIFY COLUMN `course_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''课程编号'',
  MODIFY COLUMN `teacher_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''教师姓名'',
  MODIFY COLUMN `classroom` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''上课地点'',
  MODIFY COLUMN `campus` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''校区''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='schedule_import' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `schedule_import`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''整体错误信息''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='schedule_import_error' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `schedule_import_error`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `error_type` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''错误类型'',
  MODIFY COLUMN `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''错误原因'',
  MODIFY COLUMN `raw_data` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT ''原始数据''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='student' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `student`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `student_no` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''学号''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='student_class' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `student_class`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `class_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''班级名称''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='student_import_batch' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `student_import_batch`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `batch_no` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''鎵规鍏紑鏍囪瘑(闅忔満)'',
  MODIFY COLUMN `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT ''PREVIEW'' COMMENT ''PREVIEW/PROCESSING/COMPLETED/FAILED'',
  MODIFY COLUMN `source_filename` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''涓婁紶鏂囦欢鍚�(浠呮憳瑕�)'',
  MODIFY COLUMN `file_sha256` char(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''鏂囦欢SHA-256鎽樿'',
  MODIFY COLUMN `error_message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''鎵规绾ч敊璇�''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='student_import_row' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `student_import_row`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `student_no` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''瀛﹀彿'',
  MODIFY COLUMN `real_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''濮撳悕'',
  MODIFY COLUMN `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''鎵嬫満鍙�'',
  MODIFY COLUMN `major_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''涓撲笟鍚嶇О'',
  MODIFY COLUMN `grade_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''骞寸骇鍚嶇О'',
  MODIFY COLUMN `class_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''鐝骇鍚嶇О'',
  MODIFY COLUMN `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''IMPORTABLE/SKIP/CONFLICT/INVALID/SUCCESS/FAILED'',
  MODIFY COLUMN `message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''棰勮/鎵ц璇存槑'',
  MODIFY COLUMN `credential_ciphertext` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci COMMENT ''涓存椂瀵嗙爜AES-GCM瀵嗘枃(涓嶄繚瀛樻槑鏂�)''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='student_tag' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `student_tag`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_file' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_file`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `original_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''原始文件名'',
  MODIFY COLUMN `storage_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''存储文件名'',
  MODIFY COLUMN `storage_path` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''存储路径'',
  MODIFY COLUMN `url` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''访问URL'',
  MODIFY COLUMN `content_type` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''文件类型''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_notice' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_notice`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `notice_type` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''通知类型'',
  MODIFY COLUMN `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''标题'',
  MODIFY COLUMN `content` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''内容'',
  MODIFY COLUMN `biz_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''关联业务类型:ACTIVITY/REGISTRATION''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_role' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_role`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `role_code` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''角色编码'',
  MODIFY COLUMN `role_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''角色名称'',
  MODIFY COLUMN `description` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''角色描述''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_user' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_user`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `username` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''登录账号'',
  MODIFY COLUMN `password` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''密码(BCrypt哈希)'',
  MODIFY COLUMN `real_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''真实姓名'',
  MODIFY COLUMN `phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''手机号'',
  MODIFY COLUMN `email` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''邮箱''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_user_organization' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_user_organization`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_user_organization_role' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_user_organization_role`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_user_role' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_user_role`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='sys_user_wechat' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `sys_user_wechat`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `openid` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''微信小程序openid'',
  MODIFY COLUMN `unionid` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''微信unionid(当前不参与业务逻辑)''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='tag' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `tag`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `tag_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''标签名称'',
  MODIFY COLUMN `description` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT ''学生提交时的补充说明''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;

SET @ddl=IF(EXISTS(SELECT 1 FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='tag_category' AND table_collation='utf8mb4_unicode_ci'),
'ALTER TABLE `tag_category`
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci,
  MODIFY COLUMN `category_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT ''分类名称''','DO 0');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;
ALTER DATABASE CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET @ddl=IF((SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_collation='utf8mb4_0900_ai_ci')=88
 AND (SELECT COUNT(*) FROM information_schema.columns c JOIN information_schema.tables t USING(table_schema,table_name)
 WHERE c.table_schema=DATABASE() AND table_type='BASE TABLE' AND collation_name='utf8mb4_0900_ai_ci')=197,
 'SELECT DATABASE() AS v39_complete','ABORT__INCOMPLETE_V39');
PREPARE v39 FROM @ddl;
EXECUTE v39;
DEALLOCATE PREPARE v39;
