-- 仅开放有范围保护的自定义权限配置，保留敏感标记、不新增授权。
UPDATE function_permission SET configurable=1 WHERE configurable=0 AND is_sensitive=1
 AND code IN ('activity:view','activity:update','activity:export','application:view','application:history','amendment:view','registration:view','attendance:view','attendance:history','execution:view','lifecycle:view','feedback:view','planner:view','feedback:analyze','registration:export','attendance:export');
