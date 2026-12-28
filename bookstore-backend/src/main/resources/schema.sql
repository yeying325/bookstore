-- 应用启动时自动执行的增量建表脚本。
-- 使用 IF NOT EXISTS，不会修改或清空已有数据；也可手动执行 sql/cart.sql。
CREATE TABLE IF NOT EXISTS `cart_items` (
  `id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '购物车条目ID',
  `username`    varchar(50) NOT NULL                COMMENT '所属用户名',
  `book_id`     bigint      NOT NULL                COMMENT '书籍ID，对应 books.id',
  `quantity`    int         NOT NULL DEFAULT 1      COMMENT '数量，1-99',
  `create_time` datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '首次加入时间',
  `update_time` datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cart_user_book` (`username`, `book_id`),
  KEY `idx_cart_username` (`username`),
  KEY `idx_cart_book_id` (`book_id`),
  CONSTRAINT `fk_cart_items_book` FOREIGN KEY (`book_id`) REFERENCES `books` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='用户购物车表';

-- 浏览记录：账号每进入一次书籍详情页新增一条。
-- book_id 在书籍被删除时置空，书名等快照字段保留，历史不会随书籍删除而丢失。
CREATE TABLE IF NOT EXISTS `browse_history` (
  `id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '浏览记录ID',
  `username`     varchar(50)  NOT NULL                COMMENT '所属用户名，普通用户与管理员共用',
  `book_id`      bigint       DEFAULT NULL            COMMENT '书籍ID，书籍被删除后置空',
  `book_title`   varchar(100) NOT NULL                COMMENT '进入详情页时的书名快照',
  `book_author`  varchar(100) NOT NULL DEFAULT ''     COMMENT '进入详情页时的作者快照',
  `cover_color`  varchar(20)  DEFAULT NULL            COMMENT '进入详情页时的封面颜色快照',
  `click_time`   datetime     NOT NULL                COMMENT '进入详情页的时间（服务器时间）',
  PRIMARY KEY (`id`),
  KEY `idx_browse_user_time` (`username`, `click_time`),
  KEY `idx_browse_book_id` (`book_id`),
  CONSTRAINT `fk_browse_history_user` FOREIGN KEY (`username`) REFERENCES `users` (`username`) ON DELETE CASCADE,
  CONSTRAINT `fk_browse_history_book` FOREIGN KEY (`book_id`) REFERENCES `books` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='书籍详情浏览记录表';

-- 购买记录：一次成功结算对应一条，记录购买时间、总件数、总金额。
CREATE TABLE IF NOT EXISTS `purchase_history` (
  `id`              bigint        NOT NULL AUTO_INCREMENT COMMENT '购买记录ID（一次结算一条）',
  `username`        varchar(50)   NOT NULL                COMMENT '购买账号',
  `purchase_time`   datetime      NOT NULL                COMMENT '结算成功（购买）时间',
  `item_count`      int           NOT NULL DEFAULT 0      COMMENT '购买书籍种类数',
  `total_quantity`  int           NOT NULL DEFAULT 0      COMMENT '购买商品总件数',
  `total_amount`    decimal(16,2) NOT NULL DEFAULT 0.00   COMMENT '购买总金额',
  PRIMARY KEY (`id`),
  KEY `idx_purchase_user_time` (`username`, `purchase_time`),
  CONSTRAINT `fk_purchase_history_user` FOREIGN KEY (`username`) REFERENCES `users` (`username`) ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='购买历史表';

-- 购买明细：保存每笔购买中的书名、单价、数量、小计快照。
CREATE TABLE IF NOT EXISTS `purchase_history_items` (
  `id`           bigint        NOT NULL AUTO_INCREMENT COMMENT '购买明细ID',
  `purchase_id`  bigint        NOT NULL                COMMENT '所属购买记录，对应 purchase_history.id',
  `book_id`      bigint        DEFAULT NULL            COMMENT '书籍ID，书籍被删除后置空',
  `book_title`   varchar(100)  NOT NULL                COMMENT '购买时的书名快照',
  `unit_price`   decimal(10,2) NOT NULL                COMMENT '购买时的单价快照',
  `quantity`     int           NOT NULL                COMMENT '购买数量',
  `subtotal`     decimal(16,2) NOT NULL                COMMENT '该条目小计 = 单价 × 数量',
  PRIMARY KEY (`id`),
  KEY `idx_purchase_item_purchase` (`purchase_id`),
  KEY `idx_purchase_item_book` (`book_id`),
  CONSTRAINT `fk_purchase_item_history` FOREIGN KEY (`purchase_id`) REFERENCES `purchase_history` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_purchase_item_book` FOREIGN KEY (`book_id`) REFERENCES `books` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='购买历史明细表';
