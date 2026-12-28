-- ============================================================
-- 网上书店：书籍库存字段 books.stock
-- 用途：记录每本书的剩余数量；结算时扣减，0 表示告罄
-- 执行方式（在项目根目录下）：
--   mysql -uroot -p --default-character-set=utf8mb4 -e "source bookstore-backend/sql/inventory.sql"
-- 后端启动时也会自动检查并补充该字段，一般无需手动执行。
-- 脚本可重复执行，不会重置已经修改过的库存。
-- ============================================================

USE `bookstore`;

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
