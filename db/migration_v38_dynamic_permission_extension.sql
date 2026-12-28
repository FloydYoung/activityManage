-- v38 不改变任何既有分配。若存在历史潜在授权，须先由管理员复核后再部署。
SET @v38_pending=(SELECT COUNT(*) FROM directory_permission WHERE permission_code IN ('home:notice','venue:create','venue:update','venue:disable','venue:block','student:view','student:profile','alert:view','execution:upload','execution:manage'));
SET @v38_check=IF(@v38_pending=0 OR EXISTS(SELECT 1 FROM function_permission WHERE code='participation:view'),'SELECT 1','SIGNAL SQLSTATE ''45000'' SET MESSAGE_TEXT=''Review existing grants before enabling v38''');
PREPARE v38 FROM @v38_check;
EXECUTE v38;
DEALLOCATE PREPARE v38;
START TRANSACTION;
UPDATE function_permission SET configurable=1 WHERE code IN ('alert:view','execution:upload','execution:manage','venue:disable','venue:block');
UPDATE function_permission SET configurable=1,scope='BOTH' WHERE code IN ('student:view','student:profile');
INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,sort_order) VALUES
('participation:view','module:participation','报名与考勤统计','PAGE','BOTH','','仅限当前操作授权范围',0,1,150),
('attendance:sessions','attendance:view','签到场次历史','ACTION','BOTH','','仅限当前操作授权范围',0,1,151),
('execution:download','execution:view','成果附件下载','ACTION','BOTH','','仅限当前操作授权范围',1,1,152),
('alert:history','alert:view','异常处理历史','ACTION','BOTH','','仅限当前操作授权范围',0,1,153),
('statistics:export','statistics:view','年度统计导出','ACTION','ORGANIZATION','','仅限当前操作授权范围',1,1,154),
('student:export','student:view','班级参与统计导出','ACTION','ORGANIZATION','','仅限当前操作授权范围',1,1,155),
('amendment:receipts','amendment:view','变更通知统计','ACTION','BOTH','','仅限当前操作授权范围',0,1,156),
('venue:usage','venue:view','场地使用统计','ACTION','ORGANIZATION','','仅限当前操作授权范围',0,1,157),
('application:plan','application:view','活动实施方案','ACTION','BOTH','','仅限当前操作授权范围',0,1,158)
ON DUPLICATE KEY UPDATE code=function_permission.code;
COMMIT;
