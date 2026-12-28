USE activity_manage;

SET @v23_sql = IF(
  EXISTS (SELECT 1 FROM information_schema.columns
          WHERE table_schema = DATABASE() AND table_name = 'activity_application' AND column_name = 'force_participation'),
  'SELECT 1',
  'ALTER TABLE activity_application ADD COLUMN force_participation TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否强制参与'''
);
PREPARE v23_stmt FROM @v23_sql;
EXECUTE v23_stmt;
DEALLOCATE PREPARE v23_stmt;

SET @v23_sql = IF(
  EXISTS (SELECT 1 FROM information_schema.columns
          WHERE table_schema = DATABASE() AND table_name = 'activity' AND column_name = 'force_participation'),
  'SELECT 1',
  'ALTER TABLE activity ADD COLUMN force_participation TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否强制参与'''
);
PREPARE v23_stmt FROM @v23_sql;
EXECUTE v23_stmt;
DEALLOCATE PREPARE v23_stmt;
