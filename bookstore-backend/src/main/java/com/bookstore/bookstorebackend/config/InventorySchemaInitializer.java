package com.bookstore.bookstorebackend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 启动时补齐旧数据库缺少的 books.stock 库存字段。
 *
 * 项目没有使用数据库迁移框架，而 CREATE TABLE IF NOT EXISTS 不会给已有表补列，
 * 所以在这里先查询 information_schema，再按需执行一次 ALTER TABLE。
 * 已有书籍的库存会统一初始化为 20；字段已存在时不做任何修改。
 */
@Component
public class InventorySchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InventorySchemaInitializer.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        Integer columnCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                  FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 'books'
                   AND COLUMN_NAME = 'stock'
                """,
                Integer.class
        );
        if (columnCount != null && columnCount == 0) {
            jdbcTemplate.execute("""
                    ALTER TABLE books
                    ADD COLUMN stock int NOT NULL DEFAULT 20 COMMENT '剩余库存，0 表示告罄'
                    AFTER is_hot
                    """);
            log.info("已为 books 表补充 stock 字段，现有书籍初始库存为 20");
        }
    }
}
