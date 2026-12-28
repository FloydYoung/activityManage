-- ============================================================
-- 迁移 v8：学生兴趣/技能标签一级分类
--
-- 设计：
--   1. 新增 tag_category 一级分类表（tag_type=1 兴趣，2 技能）；
--   2. tag 表增加可空 category_id，保留原 tag.id 与 student_tag 关联；
--   3. 现有标签通过名称映射到新分类，ID 不变；
--   4. 新增建议标签；重复执行只补分类/排序，不删除、不重建标签；
--   5. 另设“其他兴趣/其他技能”兜底分类，兼容旧客户端新增未分类标签。
--
-- 执行前请备份；脚本可重复执行。
-- ============================================================

CREATE TABLE IF NOT EXISTS tag_category (
  id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '分类ID',
  category_name VARCHAR(100) NOT NULL COMMENT '分类名称',
  tag_type      TINYINT      NOT NULL COMMENT '1=兴趣,2=技能',
  sort_order    INT          NOT NULL DEFAULT 0 COMMENT '展示顺序',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tag_category_type_name (tag_type, category_name),
  KEY idx_tag_category_type_sort (tag_type, sort_order),
  CONSTRAINT chk_tag_category_type CHECK (tag_type IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生标签一级分类';

DROP PROCEDURE IF EXISTS migrate_tag_category_column;
DELIMITER $$
CREATE PROCEDURE migrate_tag_category_column()
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tag' AND COLUMN_NAME = 'category_id'
  ) THEN
    ALTER TABLE tag
      ADD COLUMN category_id BIGINT NULL COMMENT '标签一级分类ID' AFTER tag_type;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tag'
      AND CONSTRAINT_NAME = 'fk_tag_category'
  ) THEN
    ALTER TABLE tag
      ADD CONSTRAINT fk_tag_category FOREIGN KEY (category_id) REFERENCES tag_category(id);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'tag' AND INDEX_NAME = 'idx_tag_category_id'
  ) THEN
    ALTER TABLE tag ADD INDEX idx_tag_category_id (category_id);
  END IF;
END$$
DELIMITER ;
CALL migrate_tag_category_column();
DROP PROCEDURE IF EXISTS migrate_tag_category_column;

-- ===== 标签分类与标签种子开始 =====
INSERT INTO tag_category (category_name, tag_type, sort_order) VALUES
('科技创新', 1, 10), ('学术竞赛', 1, 20), ('志愿公益', 1, 30),
('文学艺术', 1, 40), ('体育运动', 1, 50), ('文化交流', 1, 60),
('社会实践', 1, 70), ('组织活动', 1, 80), ('其他兴趣', 1, 99),
('编程开发', 2, 10), ('数据与人工智能', 2, 20), ('网络与信息安全', 2, 30),
('软件工程', 2, 40), ('设计制作', 2, 50), ('办公应用', 2, 60),
('表达沟通', 2, 70), ('组织管理', 2, 80), ('文体技能', 2, 90),
('其他技能', 2, 99)
ON DUPLICATE KEY UPDATE sort_order = VALUES(sort_order);

DROP TEMPORARY TABLE IF EXISTS tmp_tag_category_seed;
CREATE TEMPORARY TABLE tmp_tag_category_seed (
  category_name VARCHAR(100) NOT NULL,
  tag_name      VARCHAR(50) NOT NULL,
  tag_type      TINYINT NOT NULL,
  sort_order    INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO tmp_tag_category_seed (category_name, tag_name, tag_type, sort_order) VALUES
-- 兴趣：科技创新
('科技创新','人工智能',1,10),('科技创新','机器人',1,20),('科技创新','电子设计',1,30),
('科技创新','编程开发',1,40),('科技创新','网络安全',1,50),('科技创新','开源技术',1,60),
-- 兴趣：学术竞赛
('学术竞赛','数学建模',1,10),('学术竞赛','程序设计竞赛',1,20),
('学术竞赛','学科竞赛',1,30),('学术竞赛','创新创业',1,40),
-- 兴趣：志愿公益
('志愿公益','社区服务',1,10),('志愿公益','公益活动',1,20),('志愿公益','环保行动',1,30),
('志愿公益','支教服务',1,40),('志愿公益','志愿活动',1,50),
-- 兴趣：文学艺术
('文学艺术','写作',1,10),('文学艺术','书法',1,20),('文学艺术','绘画',1,30),
('文学艺术','摄影',1,40),('文学艺术','音乐',1,50),('文学艺术','舞蹈',1,60),
-- 兴趣：体育运动
('体育运动','篮球',1,10),('体育运动','足球',1,20),('体育运动','羽毛球',1,30),
('体育运动','乒乓球',1,40),('体育运动','跑步',1,50),('体育运动','健身',1,60),
-- 兴趣：文化交流
('文化交流','传统文化',1,10),('文化交流','语言学习',1,20),
('文化交流','校园文化',1,30),('文化交流','演讲活动',1,40),
-- 兴趣：社会实践
('社会实践','企业参访',1,10),('社会实践','社会调研',1,20),
('社会实践','职业体验',1,30),('社会实践','创新创业实践',1,40),
-- 兴趣：组织活动
('组织活动','学生组织',1,10),('组织活动','社团活动',1,20),
('组织活动','校园活动策划',1,30),('组织活动','团队活动',1,40),
-- 技能：编程开发
('编程开发','Java',2,10),('编程开发','Python',2,20),('编程开发','C/C++',2,30),
('编程开发','Web开发',2,40),('编程开发','移动应用开发',2,50),
('编程开发','后端开发',2,60),('编程开发','前端开发',2,70),
-- 技能：数据与人工智能
('数据与人工智能','数据分析',2,10),('数据与人工智能','数据可视化',2,20),
('数据与人工智能','机器学习',2,30),('数据与人工智能','大模型应用',2,40),
('数据与人工智能','数据库设计',2,50),
-- 技能：网络与信息安全
('网络与信息安全','网络配置',2,10),('网络与信息安全','网络运维',2,20),
('网络与信息安全','网络安全',2,30),('网络与信息安全','系统运维',2,40),
-- 技能：软件工程
('软件工程','软件测试',2,10),('软件工程','需求分析',2,20),('软件工程','系统设计',2,30),
('软件工程','项目开发',2,40),('软件工程','技术文档编写',2,50),
-- 技能：设计制作
('设计制作','UI设计',2,10),('设计制作','平面设计',2,20),('设计制作','视频剪辑',2,30),
('设计制作','摄影',2,40),('设计制作','动画制作',2,50),
-- 技能：办公应用
('办公应用','Word',2,10),('办公应用','Excel',2,20),
('办公应用','PowerPoint',2,30),('办公应用','数据处理',2,40),
-- 技能：表达沟通
('表达沟通','演讲表达',2,10),('表达沟通','沟通协调',2,20),('表达沟通','文案写作',2,30),
('表达沟通','外语交流',2,40),('表达沟通','主持',2,50),
-- 技能：组织管理
('组织管理','活动策划',2,10),('组织管理','团队管理',2,20),
('组织管理','项目管理',2,30),('组织管理','组织协调',2,40),
-- 技能：文体技能
('文体技能','乐器演奏',2,10),('文体技能','舞蹈',2,20),
('文体技能','绘画',2,30),('文体技能','球类运动',2,40);

INSERT INTO tag (tag_name, tag_type, category_id, sort_order, status)
SELECT s.tag_name, s.tag_type, c.id, s.sort_order, 1
FROM tmp_tag_category_seed s
INNER JOIN tag_category c
  ON c.tag_type = s.tag_type AND c.category_name = s.category_name
ON DUPLICATE KEY UPDATE
  category_id = VALUES(category_id),
  sort_order = IF(tag.sort_order = 0, VALUES(sort_order), tag.sort_order);

DROP TEMPORARY TABLE IF EXISTS tmp_tag_category_seed;

-- 现有初始化标签中不在建议清单内的历史名称映射
UPDATE tag t JOIN tag_category c ON c.tag_type = 1 AND c.category_name = '体育运动'
SET t.category_id = c.id WHERE t.tag_type = 1 AND t.tag_name = '运动';
UPDATE tag t JOIN tag_category c ON c.tag_type = 1 AND c.category_name = '文学艺术'
SET t.category_id = c.id WHERE t.tag_type = 1 AND t.tag_name = '阅读';
UPDATE tag t JOIN tag_category c ON c.tag_type = 1 AND c.category_name = '科技创新'
SET t.category_id = c.id WHERE t.tag_type = 1 AND t.tag_name = '编程';
UPDATE tag t JOIN tag_category c ON c.tag_type = 1 AND c.category_name = '志愿公益'
SET t.category_id = c.id WHERE t.tag_type = 1 AND t.tag_name = '志愿服务';
UPDATE tag t JOIN tag_category c ON c.tag_type = 2 AND c.category_name = '编程开发'
SET t.category_id = c.id WHERE t.tag_type = 2 AND t.tag_name = '编程';
UPDATE tag t JOIN tag_category c ON c.tag_type = 2 AND c.category_name = '表达沟通'
SET t.category_id = c.id WHERE t.tag_type = 2 AND t.tag_name = '演讲';
UPDATE tag t JOIN tag_category c ON c.tag_type = 2 AND c.category_name = '表达沟通'
SET t.category_id = c.id WHERE t.tag_type = 2 AND t.tag_name = '写作';

-- 任何尚未归类的旧标签进入兜底分类，保证学生端没有“漂浮”标签
UPDATE tag t JOIN tag_category c
  ON c.tag_type = t.tag_type
 AND c.category_name = CASE WHEN t.tag_type = 1 THEN '其他兴趣' ELSE '其他技能' END
SET t.category_id = c.id
WHERE t.category_id IS NULL;
-- ===== 标签分类与标签种子结束 =====
