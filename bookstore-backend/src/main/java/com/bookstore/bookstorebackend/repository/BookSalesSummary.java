package com.bookstore.bookstorebackend.repository;

/**
 * 每本书的累计销量汇总，用于首页热门榜单和后台销量展示。
 * soldQuantity 是购买明细中该书所有购买数量之和。
 */
public interface BookSalesSummary {
    Long getBookId();

    Long getSoldQuantity();
}
