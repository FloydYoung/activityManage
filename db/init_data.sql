-- v45 必需字典，不创建用户、授权、组织或业务。使用 mysql 批处理，任何错误断开并回滚。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
START TRANSACTION;
-- 配置主键 1 是系统约定的单例键。
INSERT INTO business_exception_config(id) SELECT 1 WHERE NOT EXISTS
 (SELECT 1 FROM business_exception_config WHERE id=1);

INSERT INTO activity_type(type_code,type_name,sort_order,status)
SELECT 'LECTURE','学术讲座',1,1
WHERE NOT EXISTS (SELECT 1 FROM activity_type WHERE type_code='LECTURE');

INSERT INTO activity_type(type_code,type_name,sort_order,status)
SELECT 'SPORTS','文体活动',2,1
WHERE NOT EXISTS (SELECT 1 FROM activity_type WHERE type_code='SPORTS');

INSERT INTO activity_type(type_code,type_name,sort_order,status)
SELECT 'VOLUNTEER','志愿服务',3,1
WHERE NOT EXISTS (SELECT 1 FROM activity_type WHERE type_code='VOLUNTEER');

INSERT INTO activity_type(type_code,type_name,sort_order,status)
SELECT 'COMPETITION','学科竞赛',4,1
WHERE NOT EXISTS (SELECT 1 FROM activity_type WHERE type_code='COMPETITION');

INSERT INTO activity_type(type_code,type_name,sort_order,status)
SELECT 'OTHER','其他',5,1
WHERE NOT EXISTS (SELECT 1 FROM activity_type WHERE type_code='OTHER');

-- base_id 是旧接口和历史快照使用的稳定编号，不是目录主键。业务外键以 scope + code 查找 id。
INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'GLOBAL',3,'ADMIN','平台系统管理员','维护组织、账号、角色及平台规则','',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='GLOBAL' AND code='ADMIN' AND base_id IS NOT NULL);

INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'GLOBAL',2,'ACTIVITY_OWNER','活动负责人','结合组织授权管理本人负责的活动','',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='GLOBAL' AND code='ACTIVITY_OWNER' AND base_id IS NOT NULL);

INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'GLOBAL',1,'STUDENT','学生','通过小程序参加活动，与学籍关联','',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='GLOBAL' AND code='STUDENT' AND base_id IS NOT NULL);

INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'ORGANIZATION',3,'ADMIN','组织管理员','在授权组织范围内管理活动及审批','SCHOOL,COLLEGE,DEPARTMENT,FUNCTIONAL_DEPARTMENT',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='ORGANIZATION' AND code='ADMIN' AND base_id IS NOT NULL);

INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'ORGANIZATION',5,'FINANCE_APPROVER','财务审批人员','经费、预算调整、采购及报销审批','SCHOOL,COLLEGE,DEPARTMENT,FUNCTIONAL_DEPARTMENT',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='ORGANIZATION' AND code='FINANCE_APPROVER' AND base_id IS NOT NULL);

INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'ORGANIZATION',6,'FINANCE_MANAGER','财务管理人员','拨付、核销、台账及结算','SCHOOL,COLLEGE,DEPARTMENT,FUNCTIONAL_DEPARTMENT',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='ORGANIZATION' AND code='FINANCE_MANAGER' AND base_id IS NOT NULL);

INSERT INTO role_directory(scope,base_id,code,name,description,types,created)
SELECT 'ORGANIZATION',2,'ACTIVITY_OWNER','负责人组织范围','仅限定活动负责人工作组织，不授予全局身份或新工作空间','SCHOOL,COLLEGE,DEPARTMENT,FUNCTIONAL_DEPARTMENT',NOW()
WHERE NOT EXISTS (SELECT 1 FROM role_directory WHERE scope='ORGANIZATION' AND code='ACTIVITY_OWNER' AND base_id IS NOT NULL);

-- 标签与分类没有不可变编码。仅在整个字典为空时成套建立，避免管理员改名后再次生成旧名称。
SET @seed_tags = NOT EXISTS(SELECT 1 FROM tag_category) AND NOT EXISTS(SELECT 1 FROM tag);

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'科技创新',10
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='科技创新');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'学术竞赛',20
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='学术竞赛');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'志愿公益',30
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='志愿公益');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'文学艺术',40
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='文学艺术');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'体育运动',50
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='体育运动');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'文化交流',60
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='文化交流');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'社会实践',70
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='社会实践');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'组织活动',80
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='组织活动');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 1,'其他兴趣',99
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=1 AND category_name='其他兴趣');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'编程开发',10
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='编程开发');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'数据与人工智能',20
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='数据与人工智能');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'网络与信息安全',30
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='网络与信息安全');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'软件工程',40
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='软件工程');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'设计制作',50
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='设计制作');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'办公应用',60
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='办公应用');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'表达沟通',70
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='表达沟通');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'组织管理',80
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='组织管理');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'文体技能',90
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='文体技能');

INSERT INTO tag_category(tag_type,category_name,sort_order)
SELECT 2,'其他技能',99
WHERE @seed_tags AND NOT EXISTS (SELECT 1 FROM tag_category WHERE tag_type=2 AND category_name='其他技能');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'运动',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='运动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'音乐',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='音乐');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'摄影',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='摄影');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'阅读',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='阅读');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'编程',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='编程');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'志愿服务',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='志愿公益'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='志愿服务');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'编程',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='编程');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'摄影',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='设计制作'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='摄影');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'演讲',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='演讲');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'写作',0,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='写作');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'平面设计',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='设计制作'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='平面设计');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'数据分析',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='数据与人工智能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='数据分析');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'人工智能',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='人工智能');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'机器人',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='机器人');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'电子设计',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='电子设计');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'编程开发',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='编程开发');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'网络安全',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='网络安全');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'开源技术',60,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='科技创新'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='开源技术');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'数学建模',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='学术竞赛'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='数学建模');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'程序设计竞赛',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='学术竞赛'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='程序设计竞赛');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'学科竞赛',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='学术竞赛'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='学科竞赛');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'创新创业',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='学术竞赛'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='创新创业');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'社区服务',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='志愿公益'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='社区服务');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'公益活动',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='志愿公益'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='公益活动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'环保行动',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='志愿公益'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='环保行动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'支教服务',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='志愿公益'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='支教服务');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'志愿活动',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='志愿公益'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='志愿活动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'写作',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='写作');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'书法',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='书法');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'绘画',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='绘画');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'舞蹈',60,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文学艺术'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='舞蹈');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'篮球',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='篮球');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'足球',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='足球');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'羽毛球',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='羽毛球');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'乒乓球',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='乒乓球');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'跑步',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='跑步');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'健身',60,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='体育运动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='健身');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'传统文化',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文化交流'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='传统文化');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'语言学习',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文化交流'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='语言学习');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'校园文化',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文化交流'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='校园文化');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'演讲活动',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='文化交流'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='演讲活动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'企业参访',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='社会实践'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='企业参访');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'社会调研',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='社会实践'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='社会调研');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'职业体验',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='社会实践'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='职业体验');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'创新创业实践',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='社会实践'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='创新创业实践');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'学生组织',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='组织活动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='学生组织');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'社团活动',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='组织活动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='社团活动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'校园活动策划',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='组织活动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='校园活动策划');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 1,'团队活动',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=1 AND c.category_name='组织活动'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=1 AND tag_name='团队活动');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'Java',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='Java');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'Python',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='Python');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'C/C++',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='C/C++');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'Web开发',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='Web开发');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'移动应用开发',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='移动应用开发');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'后端开发',60,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='后端开发');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'前端开发',70,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='编程开发'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='前端开发');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'数据可视化',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='数据与人工智能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='数据可视化');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'机器学习',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='数据与人工智能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='机器学习');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'大模型应用',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='数据与人工智能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='大模型应用');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'数据库设计',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='数据与人工智能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='数据库设计');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'网络配置',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='网络与信息安全'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='网络配置');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'网络运维',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='网络与信息安全'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='网络运维');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'网络安全',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='网络与信息安全'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='网络安全');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'系统运维',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='网络与信息安全'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='系统运维');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'软件测试',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='软件工程'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='软件测试');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'需求分析',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='软件工程'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='需求分析');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'系统设计',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='软件工程'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='系统设计');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'项目开发',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='软件工程'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='项目开发');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'技术文档编写',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='软件工程'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='技术文档编写');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'UI设计',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='设计制作'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='UI设计');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'视频剪辑',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='设计制作'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='视频剪辑');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'动画制作',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='设计制作'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='动画制作');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'Word',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='办公应用'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='Word');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'Excel',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='办公应用'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='Excel');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'PowerPoint',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='办公应用'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='PowerPoint');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'数据处理',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='办公应用'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='数据处理');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'演讲表达',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='演讲表达');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'沟通协调',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='沟通协调');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'文案写作',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='文案写作');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'外语交流',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='外语交流');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'主持',50,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='表达沟通'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='主持');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'活动策划',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='组织管理'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='活动策划');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'团队管理',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='组织管理'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='团队管理');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'项目管理',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='组织管理'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='项目管理');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'组织协调',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='组织管理'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='组织协调');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'乐器演奏',10,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='文体技能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='乐器演奏');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'舞蹈',20,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='文体技能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='舞蹈');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'绘画',30,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='文体技能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='绘画');

INSERT INTO tag(tag_type,tag_name,sort_order,category_id)
SELECT 2,'球类运动',40,c.id FROM tag_category c
WHERE @seed_tags AND c.tag_type=2 AND c.category_name='文体技能'
 AND NOT EXISTS (SELECT 1 FROM tag WHERE tag_type=2 AND tag_name='球类运动');

-- 内置身份映射来自字典，按模块、页面、操作的依赖顺序写入。已存在的权限一律不改。

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:home',NULL,'工作台','MODULE','ORGANIZATION','','仅用于分组',0,0,1,0
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:home');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:org',NULL,'组织架构','MODULE','ORGANIZATION','','仅用于分组',0,0,1,6
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:org');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:access',NULL,'账号与权限','MODULE','ORGANIZATION','','仅用于分组',0,0,1,12
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:access');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:school',NULL,'学籍管理','MODULE','ORGANIZATION','','仅用于分组',0,0,1,28
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:school');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:project',NULL,'立项与审批','MODULE','ORGANIZATION','','仅用于分组',0,0,1,40
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:project');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:events',NULL,'活动管理','MODULE','ORGANIZATION','','仅用于分组',0,0,1,49
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:events');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:resource',NULL,'场地管理','MODULE','ORGANIZATION','','仅用于分组',0,0,1,63
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:resource');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:participation',NULL,'报名与签到','MODULE','ORGANIZATION','','仅用于分组',0,0,1,75
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:participation');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:results',NULL,'总结与成果','MODULE','ORGANIZATION','','仅用于分组',0,0,1,91
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:results');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:money',NULL,'财务业务','MODULE','ORGANIZATION','','仅用于分组',0,0,1,101
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:money');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:analysis',NULL,'统计分析','MODULE','ORGANIZATION','','仅用于分组',0,0,1,116
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:analysis');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'module:platform',NULL,'系统配置与审计','MODULE','ORGANIZATION','','仅用于分组',0,0,1,120
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='module:platform');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'home:view','module:home','查看首页','PAGE','BOTH','GLOBAL:ADMIN,ORGANIZATION:ADMIN,GLOBAL:ACTIVITY_OWNER,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','限当前工作空间、组织授权、本人活动归属或对应业务资格',0,1,1,1
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='home:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'alert:view','module:home','查看业务异常','PAGE','BOTH','ORGANIZATION:ADMIN,GLOBAL:ACTIVITY_OWNER,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,4
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='alert:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'organization:view','module:org','查看组织架构','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,7
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='organization:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:user:view','module:access','查看用户账号','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,13
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:user:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:role:view','module:access','查看系统角色','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,19
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:role:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:orgrole:view','module:access','查看组织角色','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,22
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:orgrole:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'special:view','module:access','查看专项授权','PAGE','BOTH','GLOBAL:ADMIN,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,27
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='special:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:view','module:school','查看学生账号','PAGE','BOTH','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,1,1,29
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'academic:view','module:school','查看专业归属','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,36
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='academic:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:view','module:project','查看立项申请','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,1,1,41
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'planner:view','module:project','查看AI活动策划','PAGE','GLOBAL','GLOBAL:ACTIVITY_OWNER','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,48
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='planner:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:view','module:events','查看活动列表','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,50
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'amendment:view','module:events','查看活动变更','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,59
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='amendment:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'lifecycle:view','module:events','查看生命周期档案','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','按活动归属和组织授权，财务信息单独校验',1,1,1,62
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='lifecycle:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:view','module:resource','查看场地查询','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',0,1,1,64
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:rule:view','module:resource','查看场地规则','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,72
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:rule:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'registration:view','module:participation','查看报名名单','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,76
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='registration:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:view','module:participation','查看签到名单','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,79
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:view','module:results','查看执行记录','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限活动归属、主办组织或专项节点，禁止自验',1,1,1,92
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'feedback:view','module:results','查看学生评价','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,99
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='feedback:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:view','module:money','查看预算进度','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,102
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'statistics:view','module:analysis','查看活动统计','PAGE','ORGANIZATION','ORGANIZATION:ADMIN','按组织层级及数据范围，不含职能部门组织统计',0,1,1,117
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='statistics:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'quality:view','module:analysis','查看活动质量分析','PAGE','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','财务仅经费分析，金额另校验财务资格',0,1,1,119
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='quality:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:view','module:platform','查看系统设置','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,121
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'rule:view','module:platform','查看业务规则','PAGE','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,130
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='rule:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'participation:view','module:participation','报名与考勤统计','PAGE','BOTH','','仅限当前操作授权范围',0,1,1,150
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='participation:view');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'home:todo','home:view','我的待办','ACTION','BOTH','GLOBAL:ADMIN,ORGANIZATION:ADMIN,GLOBAL:ACTIVITY_OWNER,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','限当前工作空间、组织授权、本人活动归属或对应业务资格',0,1,1,2
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='home:todo');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'home:notice','home:view','站内通知','ACTION','BOTH','GLOBAL:ADMIN,ORGANIZATION:ADMIN,GLOBAL:ACTIVITY_OWNER,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','限当前工作空间、组织授权、本人活动归属或对应业务资格',0,1,1,3
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='home:notice');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'alert:handle','alert:view','处理异常','ACTION','BOTH','ORGANIZATION:ADMIN,GLOBAL:ACTIVITY_OWNER,ORGANIZATION:FINANCE_APPROVER,ORGANIZATION:FINANCE_MANAGER','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,5
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='alert:handle');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'organization:create','organization:view','新增组织','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,8
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='organization:create');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'organization:update','organization:view','编辑组织','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,9
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='organization:update');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'organization:status','organization:view','启停组织','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,10
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='organization:status');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'organization:delete','organization:view','删除组织','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,11
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='organization:delete');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:user:create','system:user:view','新增账号','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,14
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:user:create');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:user:update','system:user:view','编辑账号','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,15
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:user:update');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:user:status','system:user:view','启停账号','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,16
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:user:status');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:user:password','system:user:view','重置密码','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,17
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:user:password');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:user:assign','system:user:view','分配全局角色','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,18
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:user:assign');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:role:manage','system:role:view','维护系统角色','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,20
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:role:manage');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:role:configure','system:role:view','配置角色权限','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,21
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:role:configure');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:orgrole:manage','system:orgrole:view','维护组织角色','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,23
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:orgrole:manage');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:orgrole:configure','system:orgrole:view','配置组织角色权限','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,24
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:orgrole:configure');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:orgrole:grant','system:orgrole:view','组织归属及授权','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,25
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:orgrole:grant');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'system:orgrole:history','system:orgrole:view','授权历史','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,26
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='system:orgrole:history');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:create','student:view','新增学生','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,30
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:create');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:update','student:view','编辑学生','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,31
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:update');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:profile','student:view','学生综合档案','ACTION','BOTH','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,1,1,32
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:profile');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:check','student:view','学籍一致性检查','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,33
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:check');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:import','student:view','导入学生','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,34
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:import');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'academic:major','academic:view','专业管理','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,37
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='academic:major');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'academic:grade','academic:view','年级管理','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,38
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='academic:grade');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'academic:class','academic:view','班级管理','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,39
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='academic:class');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:create','application:view','新建立项','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,0,1,42
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:create');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:update','application:view','编辑申请','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,0,1,43
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:update');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:submit','application:view','提交申请','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,0,1,44
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:submit');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:withdraw','application:view','撤回申请','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,0,1,45
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:withdraw');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:approve','application:view','行政审批','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,0,1,46
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:approve');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:history','application:view','审批记录','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','立项需负责人组织授权，审批限当前节点且禁止自审。平台仅限规则明确例外',1,1,1,47
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:history');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:transfer','activity:view','转交活动负责人','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','仅限授权组织和可转交活动',1,0,1,49
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:transfer');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:create','activity:view','创建活动','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,51
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:create');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:update','activity:view','编辑活动','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,52
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:update');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:publish','activity:view','发布活动','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,53
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:publish');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:cancel','activity:view','取消活动','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,54
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:cancel');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:audit','activity:view','活动审核','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,55
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:audit');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:conditions','activity:view','参与条件','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,56
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:conditions');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:export','activity:view','导出活动','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,57
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:export');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'activity:prepare','activity:view','筹备清单','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,58
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='activity:prepare');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'amendment:submit','amendment:view','申请变更','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,60
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='amendment:submit');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'amendment:approve','amendment:view','变更审批','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,61
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='amendment:approve');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:calendar','venue:view','场地日历','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',0,1,1,65
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:calendar');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:booking','venue:view','查看预约','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',0,1,1,66
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:booking');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:create','venue:view','新增场地','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',0,1,1,67
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:create');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:update','venue:view','编辑场地','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',0,1,1,68
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:update');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:disable','venue:view','停用场地','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',1,1,1,69
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:disable');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:block','venue:view','场地维护','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',1,1,1,70
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:block');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:adjust','venue:view','调整预约','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','场地维护限校级管理授权，预约按活动范围',1,0,1,71
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:adjust');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:rule:campus','venue:rule:view','校区管理','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,73
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:rule:campus');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:rule:category','venue:rule:view','场地分类','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,74
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:rule:category');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'registration:cancel','registration:view','代取消报名','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,77
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='registration:cancel');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'registration:export','registration:view','导出名单','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,78
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='registration:export');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:start','attendance:view','发起签到','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,80
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:start');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:checkout','attendance:view','发起签退','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,81
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:checkout');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:qr','attendance:view','展示动态二维码','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,82
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:qr');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:extend','attendance:view','延长场次','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,83
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:extend');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:close','attendance:view','关闭场次','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,84
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:close');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:supplement','attendance:view','补签到','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,85
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:supplement');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:supplementout','attendance:view','补签退','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,86
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:supplementout');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:revoke','attendance:view','撤销签到','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,87
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:revoke');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:revokeout','attendance:view','撤销签退','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,0,1,88
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:revokeout');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:history','attendance:view','操作历史','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,89
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:history');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:export','attendance:view','导出签到','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,90
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:export');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:manage','execution:view','维护执行记录','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','限活动归属、主办组织或专项节点，禁止自验',1,1,1,93
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:manage');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:summary','execution:view','提交总结','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','限活动归属、主办组织或专项节点，禁止自验',1,0,1,94
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:summary');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:upload','execution:view','上传成果','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','限活动归属、主办组织或专项节点，禁止自验',1,1,1,95
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:upload');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:accept','execution:view','成果验收','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','限活动归属、主办组织或专项节点，禁止自验',1,0,1,96
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:accept');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:archive','execution:view','综合归档','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','限活动归属、主办组织或专项节点，禁止自验',1,0,1,97
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:archive');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:correct','execution:view','档案更正','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','限活动归属、主办组织或专项节点，禁止自验',1,0,1,98
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:correct');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'feedback:analyze','feedback:view','AI评价分析','ACTION','BOTH','GLOBAL:ACTIVITY_OWNER,ORGANIZATION:ADMIN','限当前工作空间、组织授权、本人活动归属或对应业务资格',1,1,1,100
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='feedback:analyze');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:approve','finance:view','经费审批','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_APPROVER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,103
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:approve');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:adjust','finance:view','预算调整申请','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,104
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:adjust');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:review','finance:view','调整审批','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_APPROVER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,105
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:review');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:disburse','finance:view','经费拨付','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_MANAGER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,106
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:disburse');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:purchase','finance:view','采购申请','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,107
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:purchase');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:procurement','finance:view','采购审批','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_APPROVER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,108
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:procurement');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:upload','finance:view','发票上传','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,109
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:upload');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:invoice','finance:view','发票管理','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_MANAGER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,110
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:invoice');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:claim','finance:view','报销申请','ACTION','GLOBAL','GLOBAL:ACTIVITY_OWNER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,111
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:claim');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:reimburse','finance:view','报销审批','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_APPROVER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,112
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:reimburse');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:pay','finance:view','财务核销','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_MANAGER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,113
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:pay');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:settle','finance:view','财务结算','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_MANAGER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,114
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:settle');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'finance:ledger','finance:view','财务台账','ACTION','ORGANIZATION','ORGANIZATION:FINANCE_MANAGER','负责人仅本人申请，审批限财务节点且禁止自审，拨付核销限财务管理',1,0,1,115
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='finance:ledger');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'statistics:organization','statistics:view','组织统计','ACTION','ORGANIZATION','ORGANIZATION:ADMIN','按组织层级及数据范围，不含职能部门组织统计',0,1,1,118
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='statistics:organization');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:type','config:view','活动类型','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,122
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:type');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:tag','config:view','标签管理','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,123
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:tag');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:category','config:view','标签分类','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,124
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:category');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:notice','config:view','通知公告','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,125
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:notice');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:alert','config:view','异常提醒设置','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,126
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:alert');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:health','config:view','配置健康检查','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,127
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:health');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:integrity','config:view','数据完整性检查','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,128
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:integrity');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'config:audit','config:view','组织授权历史','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,129
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='config:audit');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'rule:project','rule:view','立项审批规则','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,131
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='rule:project');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'rule:personnel','rule:view','审批人员','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,132
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='rule:personnel');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'rule:audit','rule:view','活动审核规则','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,133
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='rule:audit');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'rule:finance','rule:view','财务审批规则','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,134
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='rule:finance');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'rule:acceptance','rule:view','验收规则','ACTION','GLOBAL','GLOBAL:ADMIN','仅平台管理工作空间及有效全局管理员',1,0,1,135
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='rule:acceptance');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'attendance:sessions','attendance:view','签到场次历史','ACTION','BOTH','','仅限当前操作授权范围',0,1,1,151
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='attendance:sessions');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'execution:download','execution:view','成果附件下载','ACTION','BOTH','','仅限当前操作授权范围',1,1,1,152
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='execution:download');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'alert:history','alert:view','异常处理历史','ACTION','BOTH','','仅限当前操作授权范围',0,1,1,153
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='alert:history');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'statistics:export','statistics:view','年度统计导出','ACTION','ORGANIZATION','','仅限当前操作授权范围',1,1,1,154
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='statistics:export');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'student:export','student:view','班级参与统计导出','ACTION','ORGANIZATION','','仅限当前操作授权范围',1,1,1,155
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='student:export');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'amendment:receipts','amendment:view','变更通知统计','ACTION','BOTH','','仅限当前操作授权范围',0,1,1,156
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='amendment:receipts');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'venue:usage','venue:view','场地使用统计','ACTION','ORGANIZATION','','仅限当前操作授权范围',0,1,1,157
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='venue:usage');

INSERT INTO function_permission(code,parent_code,title,kind,scope,builtin_roles,requirement,is_sensitive,configurable,enabled,sort_order)
SELECT 'application:plan','application:view','活动实施方案','ACTION','BOTH','','仅限当前操作授权范围',0,1,1,158
WHERE NOT EXISTS (SELECT 1 FROM function_permission WHERE code='application:plan');

COMMIT;
