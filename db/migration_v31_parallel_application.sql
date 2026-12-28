-- Keep unique activity and source keys. Existing linked funds remain unchanged.
ALTER TABLE activity_fund_application MODIFY activity_id BIGINT NULL;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
 AND table_name='activity_application' AND column_name='admin_revision'),
 'SELECT 1','ALTER TABLE activity_application ADD admin_revision INT NULL');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
