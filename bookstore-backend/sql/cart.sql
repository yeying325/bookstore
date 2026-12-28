-- ============================================================
-- 网上书店：购物车表 cart_items
-- 用途：按用户名保存普通用户和管理员的购物车
-- 执行方式（在项目根目录下，先执行过 books.sql 再执行这个）：
--   mysql -uroot -p --default-character-set=utf8mb4 -e "source bookstore-backend/sql/cart.sql"
-- 脚本可以重复执行，不会清空已有购物车。
-- 后端启动时也会通过 resources/schema.sql 自动尝试创建这张表。
-- ============================================================

CREATE DATABASE IF NOT EXISTS `bookstore`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE `bookstore`;

CREATE TABLE IF NOT EXISTS `cart_items` (
  `id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '购物车条目ID',
  `username`    varchar(50) NOT NULL                COMMENT '所属用户名',
  `book_id`     bigint      NOT NULL                COMMENT '书籍ID，对应 books.id',
  `quantity`    int         NOT NULL DEFAULT 1      COMMENT '数量，1-99',
  `create_time` datetime    DEFAULT CURRENT_TIMESTAMP COMMENT '首次加入时间',
  `update_time` datetime    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  -- 同一个账号的同一本书只保留一条记录，重复加入时累加数量
  UNIQUE KEY `uk_cart_user_book` (`username`, `book_id`),
  KEY `idx_cart_username` (`username`),
  KEY `idx_cart_book_id` (`book_id`),
  -- 书被删除时，各个购物车里的这本书也一起移除
  CONSTRAINT `fk_cart_items_book` FOREIGN KEY (`book_id`) REFERENCES `books` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci
  COMMENT='用户购物车表';
