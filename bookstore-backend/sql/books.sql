-- ============================================================
-- 网上书店：书籍信息表 books
-- 用途：存放书名、作者、价格、简介、标签等信息，供后端 JPA 调用
-- 执行方式（在项目根目录下）：
--   mysql -uroot -p --default-character-set=utf8mb4 -e "source bookstore-backend/sql/books.sql"
-- 脚本可以重复执行：表不存在时创建，示例数据按 id 覆盖更新
--
-- 书籍详情页的“评价”功能还需要 reviews 表，请接着执行：
--   mysql -uroot -p --default-character-set=utf8mb4 -e "source bookstore-backend/sql/reviews.sql"
-- ============================================================

CREATE DATABASE IF NOT EXISTS `bookstore`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `bookstore`;

CREATE TABLE IF NOT EXISTS `books` (
  `id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '书籍ID',
  `title`        varchar(100) NOT NULL                COMMENT '书名',
  `author`       varchar(100) NOT NULL                COMMENT '作者',
  `price`        decimal(10,2) NOT NULL DEFAULT 0.00  COMMENT '价格（元）',
  `intro`        varchar(500) DEFAULT NULL            COMMENT '简介',
  `tags`         varchar(200) DEFAULT NULL            COMMENT '标签，多个标签用英文逗号分隔',
  `cover_color`  varchar(20)  DEFAULT '#5e81ac'       COMMENT '封面背景色（前端卡片封面用）',
  `is_recommend` tinyint(1)   NOT NULL DEFAULT 0      COMMENT '是否推荐：1=在“推荐”页展示',
  `is_hot`       tinyint(1)   NOT NULL DEFAULT 0      COMMENT '是否热门：1=在“热门”页展示',
  `stock`        int          NOT NULL DEFAULT 20     COMMENT '剩余库存，0 表示告罄',
  `create_time`  datetime     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`  datetime     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_title` (`title`)
) ENGINE=InnoDB
  AUTO_INCREMENT=1
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='书籍信息表';

-- 兼容旧版 books 表：已有表不会因 CREATE TABLE IF NOT EXISTS 自动多出新列
SET @stock_column_exists = (
  SELECT COUNT(*)
    FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'books'
     AND COLUMN_NAME = 'stock'
);
SET @add_stock_sql = IF(
  @stock_column_exists = 0,
  'ALTER TABLE `books` ADD COLUMN `stock` int NOT NULL DEFAULT 20 COMMENT ''剩余库存，0 表示告罄'' AFTER `is_hot`',
  'SELECT ''books.stock already exists'' AS migration_status'
);
PREPARE add_stock_statement FROM @add_stock_sql;
EXECUTE add_stock_statement;
DEALLOCATE PREPARE add_stock_statement;

-- 初始书架：20 本书，涵盖文学、历史、心理学、经济、哲学与科普等类别
-- 首页展示全部书籍；“推荐”页除按偏好匹配外，还会展示 is_recommend = 1 的书
-- 新增行避开 id 9，防止重复执行脚本时覆盖已有部署中管理员自行添加的书籍
INSERT INTO `books`
  (`id`, `title`, `author`, `price`, `intro`, `tags`, `cover_color`, `is_recommend`, `is_hot`, `stock`)
VALUES
  (1, '三体', '刘慈欣', 38.00, '中国科幻文学里程碑之作。', '科幻,中国文学', '#5e81ac', 1, 1, 20),
  (2, '活着', '余华', 25.00, '讲述了人是为了活着本身而活着的。', '文学,人生', '#a3be8c', 1, 0, 20),
  (3, '百年孤独', '马尔克斯', 55.00, '魔幻现实主义文学的代表作。', '文学,经典', '#ebcb8b', 0, 1, 20),
  (4, '解忧杂货店', '东野圭吾', 42.00, '现代人内心流失的东西，这家杂货店能帮你找回。', '治愈,推理', '#bf616a', 1, 1, 20),
  (5, '你当像鸟飞往你的山', '塔拉·韦斯特弗', 49.00, '教育意味着获得不同的视角，理解不同的人。', '成长,传记', '#b48ead', 0, 0, 20),
  (6, '围城', '钱钟书', 39.00, '一部妙趣横生又耐人寻味的现代文学经典，写尽婚姻与人生的围城困境。', '文学,经典,中国文学', '#9b6b5b', 1, 0, 20),
  (7, '平凡的世界', '路遥', 108.00, '在时代变迁中，一群普通人以劳动与坚韧追寻生活的尊严和理想。', '文学,中国文学,人生', '#8a704c', 0, 0, 20),
  (8, '白夜行', '东野圭吾', 39.50, '一桩悬而未决的命案，牵引出跨越十九年的人性与命运纠葛。', '推理,悬疑,日本文学', '#4b5d78', 0, 0, 20),
  (10, '小王子', '安托万·德·圣-埃克苏佩里', 32.00, '来自 B612 星球的小王子，带我们重新看见爱、友谊与生命中最重要的事。', '文学,治愈,成长', '#3f7f83', 1, 0, 20),
  (11, '人类简史', '尤瓦尔·赫拉利', 68.00, '从认知革命到科技革命，以宏大视角讲述智人如何塑造今天的世界。', '历史,人类学,社科', '#a65d67', 1, 0, 20),
  (12, '万历十五年', '黄仁宇', 46.00, '以 1587 年为切片，从人物与制度入手，透视明代兴衰的历史逻辑。', '历史,中国历史,经典', '#8b6f47', 0, 0, 20),
  (13, '中国历代政治得失', '钱穆', 36.00, '扼要梳理汉、唐、宋、明、清五代的政治制度，理解传统中国的治理智慧。', '历史,中国历史,政治', '#7b5b62', 0, 0, 20),
  (14, '乡土中国', '费孝通', 28.00, '从差序格局到礼治秩序，读懂中国传统乡土社会的结构与肌理。', '社会学,社科,经典', '#6b8e8a', 0, 0, 20),
  (15, '思考，快与慢', '丹尼尔·卡尼曼', 69.00, '诺贝尔经济学奖得主带你认识大脑的两套思维系统，以及我们如何做出判断与选择。', '心理学,认知科学,决策', '#5f7899', 0, 0, 20),
  (16, '被讨厌的勇气', '岸见一郎、古贺史健', 39.80, '通过哲人与青年的对话，走近阿德勒心理学，学习如何在人际关系中获得自由。', '心理学,哲学,成长', '#b06b5e', 1, 0, 20),
  (17, '置身事内：中国政府与经济发展', '兰小欢', 65.00, '从地方政府投融资与产业升级切入，理解中国经济运行的底层逻辑。', '经济,社科,中国发展', '#687f5e', 0, 0, 20),
  (18, '苏菲的世界', '乔斯坦·贾德', 49.00, '一封神秘来信开启哲学启蒙之旅，跟随少女苏菲领略西方哲学史上的璀璨群星。', '哲学,成长,经典', '#79699a', 1, 0, 20),
  (19, '时间简史', '史蒂芬·霍金', 45.00, '从宇宙大爆炸到黑洞，霍金用清晰而富有诗意的语言讲述时间与宇宙的奥秘。', '科普,物理,宇宙', '#3e6485', 0, 0, 20),
  (20, '万物简史', '比尔·布莱森', 58.00, '从宇宙诞生到人类文明，以幽默笔触讲述科学发现的奇妙历程。', '科普,自然科学,科学史', '#4d8571', 0, 0, 20),
  (21, '月亮与六便士', '威廉·萨默塞特·毛姆', 35.00, '一个人到中年突然弃家学画，在理想与现实之间踏上孤独的追寻之路。', '文学,经典,艺术', '#a9704f', 0, 0, 20)
AS new
ON DUPLICATE KEY UPDATE
  `title`        = new.`title`,
  `author`       = new.`author`,
  `price`        = new.`price`,
  `intro`        = new.`intro`,
  `tags`         = new.`tags`,
  `cover_color`  = new.`cover_color`,
  `is_recommend` = new.`is_recommend`,
  `is_hot`       = new.`is_hot`;
