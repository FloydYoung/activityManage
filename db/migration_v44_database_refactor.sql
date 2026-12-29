-- v43 -> v44，先用基线工具核验 v43，停止写入并验证整库备份，mysql 批处理禁止 --force。
-- 中断后如新旧表并存，禁止继续写入。恢复到独立库并核验 v43 摘要，切回旧程序，见 baseline.json。
-- 条件旧主键通过 activity_id + requirement_type + target_key 唯一对应。范围原 id 保持不变。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET SESSION lock_wait_timeout=10;
SELECT COUNT(*),SUM(table_name IN ('activity_major_condition','activity_grade_condition','activity_class_condition','activity_skill_condition','activity_participation_scope','activity_application_participation_scope')),SUM(table_name IN ('activity_requirement','participation_scope'))
INTO @tables44,@legacy44,@new44 FROM information_schema.tables
WHERE table_schema=DATABASE() AND table_type='BASE TABLE';
SET @upgrade=(@tables44=83 AND @legacy44=6 AND @new44=0);
SET @statement44=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='sys_file'
 AND ((@upgrade AND column_name='url' AND extra='') OR (NOT @upgrade AND column_name='url' AND extra='VIRTUAL GENERATED')))=1
 AND NOT EXISTS (SELECT 1 FROM sys_file WHERE url IS NOT NULL AND
 BINARY url NOT IN (concat('/files/activity_poster/',storage_name),concat('/files/activity_result/',storage_name))) AND @@foreign_key_checks=1 AND @@unique_checks=1 AND
 (@upgrade OR (@tables44=79 AND @legacy44=0 AND @new44=2))
 AND NOT EXISTS (SELECT 1 FROM information_schema.key_column_usage WHERE referenced_table_schema=DATABASE() AND referenced_table_name IN ('activity_major_condition','activity_grade_condition','activity_class_condition','activity_skill_condition','activity_participation_scope','activity_application_participation_scope'))
 AND NOT EXISTS (SELECT 1 FROM information_schema.triggers WHERE trigger_schema=DATABASE() AND event_object_table IN ('activity_major_condition','activity_grade_condition','activity_class_condition','activity_skill_condition','activity_participation_scope','activity_application_participation_scope')), 'SELECT DATABASE()', 'ABORT_V44_UNEXPECTED_OR_PARTIAL_SCHEMA');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'SET @ok44=(NOT EXISTS (SELECT 1 FROM activity_participation_scope JOIN activity_application_participation_scope USING(id)) AND (SELECT count(*) FROM information_schema.columns WHERE table_schema=database() AND table_name IN (''activity_major_condition'',''activity_grade_condition'',''activity_class_condition'',''activity_skill_condition'',''activity_participation_scope'',''activity_application_participation_scope''))=24)', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(NOT @upgrade OR @ok44, 'DO 0', 'ABORT_V44_SCOPE_ID_COLLISION_OR_COLUMN_DRIFT');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'CREATE TABLE `activity_requirement` (
  id bigint NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT ''报名条件主键'',
  activity_id bigint NOT NULL COMMENT ''正式活动'',
  major_id bigint NULL COMMENT ''专业条件'',
  grade_id bigint NULL COMMENT ''年级条件'',
  class_id bigint NULL COMMENT ''班级条件'',
  tag_id bigint NULL COMMENT ''技能条件，不含兴趣偏好'',
  requirement_type varchar(8) GENERATED ALWAYS AS (CASE WHEN major_id IS NOT NULL THEN ''MAJOR'' WHEN grade_id IS NOT NULL THEN ''GRADE'' WHEN class_id IS NOT NULL THEN ''CLASS'' ELSE ''SKILL'' END) VIRTUAL COMMENT ''按唯一目标推导条件类别'',
  target_key bigint GENERATED ALWAYS AS (coalesce(major_id,grade_id,class_id,tag_id)) VIRTUAL COMMENT ''同类目标去重键'',
  UNIQUE KEY uk_requirement(activity_id,requirement_type,target_key),
  CONSTRAINT ck_requirement_one CHECK ((major_id IS NOT NULL)+(grade_id IS NOT NULL)+(class_id IS NOT NULL)+(tag_id IS NOT NULL)=1),
  FOREIGN KEY (activity_id) REFERENCES activity(id),
  FOREIGN KEY (major_id) REFERENCES major(id),
  FOREIGN KEY (grade_id) REFERENCES grade(id),
  FOREIGN KEY (class_id) REFERENCES student_class(id),
  FOREIGN KEY (tag_id) REFERENCES tag(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT=''正式活动报名条件''', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'CREATE TABLE `participation_scope` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT ''立项或正式活动强制参与范围：主键'',
  `application_id` bigint DEFAULT NULL COMMENT ''立项申请'',
  `activity_id` bigint DEFAULT NULL COMMENT ''立项或正式活动强制参与范围：正式活动，关联activity'',
  `scope_type` varchar(16) NOT NULL COMMENT ''立项或正式活动强制参与范围：参与范围：SCHOOL学校、COLLEGE学院、DEPARTMENT系、CLASS班级'',
  `organization_id` bigint NOT NULL COMMENT ''立项或正式活动强制参与范围：当前强制参与组织，关联organization'',
  `class_id` bigint DEFAULT NULL COMMENT ''立项或正式活动强制参与范围：目标班级，关联student_class'',
  `organization_name_snapshot` varchar(500) NOT NULL COMMENT ''立项或正式活动强制参与范围：选择范围时的组织名称快照'',
  `target_id` bigint GENERATED ALWAYS AS (coalesce(`class_id`,`organization_id`)) STORED COMMENT ''立项或正式活动强制参与范围：范围去重目标键'',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT ''立项或正式活动强制参与范围：创建时间'',
  UNIQUE KEY uk_application_scope(application_id,scope_type,target_id),
  CONSTRAINT fk_scope_app FOREIGN KEY (application_id) REFERENCES activity_application(id) ON DELETE CASCADE,
  CONSTRAINT ck_scope_owner CHECK ((activity_id IS NULL) <> (application_id IS NULL)),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_scope` (`activity_id`,`scope_type`,`target_id`),
  KEY `idx_org` (`organization_id`),
  KEY `idx_class` (`class_id`),
  CONSTRAINT `participation_scope_ibfk_1` FOREIGN KEY (`activity_id`) REFERENCES `activity` (`id`) ON DELETE CASCADE,
  CONSTRAINT `participation_scope_ibfk_2` FOREIGN KEY (`organization_id`) REFERENCES `organization` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `participation_scope_ibfk_3` FOREIGN KEY (`class_id`) REFERENCES `student_class` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `participation_scope_chk_1` CHECK ((((`scope_type` = _utf8mb4''CLASS'') and (`class_id` is not null)) or ((`scope_type` in (_utf8mb4''COLLEGE'',_utf8mb4''DEPARTMENT'',_utf8mb4''SCHOOL'')) and (`class_id` is null))))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT=''立项或正式活动强制参与范围''', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'INSERT INTO activity_requirement(activity_id,major_id) SELECT activity_id,major_id FROM activity_major_condition', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'INSERT INTO activity_requirement(activity_id,grade_id) SELECT activity_id,grade_id FROM activity_grade_condition', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'INSERT INTO activity_requirement(activity_id,class_id) SELECT activity_id,class_id FROM activity_class_condition', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'INSERT INTO activity_requirement(activity_id,tag_id) SELECT activity_id,tag_id FROM activity_skill_condition', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'INSERT INTO participation_scope(id,activity_id,scope_type,organization_id,class_id,organization_name_snapshot,created_at) SELECT id,activity_id,scope_type,organization_id,class_id,organization_name_snapshot,created_at FROM activity_participation_scope', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'INSERT INTO participation_scope(id,application_id,scope_type,organization_id,class_id,organization_name_snapshot,created_at) SELECT id,application_id,scope_type,organization_id,class_id,organization_name_snapshot,created_at FROM activity_application_participation_scope', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'SET @ok44=(NOT EXISTS (SELECT 1 FROM activity_major_condition x LEFT JOIN activity_requirement y USING(activity_id,major_id) WHERE y.id IS NULL)
 AND NOT EXISTS (SELECT 1 FROM activity_grade_condition x LEFT JOIN activity_requirement y USING(activity_id,grade_id) WHERE y.id IS NULL)
 AND NOT EXISTS (SELECT 1 FROM activity_class_condition x LEFT JOIN activity_requirement y USING(activity_id,class_id) WHERE y.id IS NULL)
 AND NOT EXISTS (SELECT 1 FROM activity_skill_condition x LEFT JOIN activity_requirement y USING(activity_id,tag_id) WHERE y.id IS NULL)
 AND NOT EXISTS (SELECT 1 FROM activity_participation_scope x LEFT JOIN participation_scope y USING(id) WHERE y.id IS NULL OR NOT (BINARY x.activity_id <=> BINARY y.activity_id AND BINARY x.scope_type <=> BINARY y.scope_type AND BINARY x.organization_id <=> BINARY y.organization_id AND BINARY x.class_id <=> BINARY y.class_id AND BINARY x.organization_name_snapshot <=> BINARY y.organization_name_snapshot AND BINARY x.created_at <=> BINARY y.created_at AND BINARY x.target_id <=> BINARY y.target_id))
 AND NOT EXISTS (SELECT 1 FROM activity_application_participation_scope x LEFT JOIN participation_scope y USING(id) WHERE y.id IS NULL OR NOT (BINARY x.application_id <=> BINARY y.application_id AND BINARY x.scope_type <=> BINARY y.scope_type AND BINARY x.organization_id <=> BINARY y.organization_id AND BINARY x.class_id <=> BINARY y.class_id AND BINARY x.organization_name_snapshot <=> BINARY y.organization_name_snapshot AND BINARY x.created_at <=> BINARY y.created_at AND BINARY x.target_id <=> BINARY y.target_id))
 AND (SELECT COUNT(*) FROM activity_requirement)=(SELECT COUNT(*) FROM activity_major_condition)+(SELECT COUNT(*) FROM activity_grade_condition)+(SELECT COUNT(*) FROM activity_class_condition)+(SELECT COUNT(*) FROM activity_skill_condition)
 AND (SELECT COUNT(*) FROM participation_scope)=(SELECT COUNT(*) FROM activity_participation_scope)+(SELECT COUNT(*) FROM activity_application_participation_scope))', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF((NOT @upgrade OR @ok44) AND
 (SELECT COUNT(*) FROM information_schema.referential_constraints WHERE constraint_schema=DATABASE() AND table_name IN ('activity_requirement','participation_scope'))=9
 AND (SELECT COUNT(*) FROM information_schema.table_constraints WHERE constraint_schema=DATABASE() AND table_name IN ('activity_requirement','participation_scope') AND constraint_type='CHECK' AND enforced='YES')=3, 'DO 0', 'ABORT_V44_DATA_OR_CONSTRAINT_MISMATCH');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'ALTER TABLE sys_file ADD COLUMN route_kind varchar(16) CHARACTER SET ascii COLLATE ascii_bin DEFAULT NULL COMMENT ''受控文件路由类别，空值表示无展示路径'' AFTER storage_path, ADD CONSTRAINT ck_file_route CHECK (route_kind IN (''activity_poster'',''activity_result''))', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'UPDATE sys_file SET route_kind=substring_index(substring_index(url,''/'',3),''/'',-1) WHERE url IS NOT NULL', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(NOT EXISTS(SELECT 1 FROM sys_file WHERE NOT (BINARY url <=> BINARY concat('/files/',route_kind,'/',storage_name))), 'DO 0', 'ABORT_V44_URL_MISMATCH');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'ALTER TABLE sys_file DROP COLUMN url, ADD COLUMN url varchar(500) GENERATED ALWAYS AS (concat(''/files/'',route_kind,''/'',storage_name)) VIRTUAL COMMENT ''由路由类别及存储名生成，访问仍需鉴权'' AFTER route_kind', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;

SET @statement44=IF(@upgrade, 'DROP TABLE activity_major_condition,activity_grade_condition,activity_class_condition,activity_skill_condition,activity_participation_scope,activity_application_participation_scope', 'DO 0');
PREPARE step44 FROM @statement44;
EXECUTE step44;
DEALLOCATE PREPARE step44;
