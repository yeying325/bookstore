package com.bookstore.bookstorebackend.repository;

import com.bookstore.bookstorebackend.entity.PurchaseHistoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PurchaseHistoryItemRepository extends JpaRepository<PurchaseHistoryItem, Long> {

    /** 一次查出多笔购买的明细，避免逐笔查询 */
    List<PurchaseHistoryItem> findByPurchaseIdInOrderByPurchaseIdAscIdAsc(Collection<Long> purchaseIds);

    /** 全部购买明细，按所属购买记录和明细编号排序（管理员数据统计用） */
    List<PurchaseHistoryItem> findAllByOrderByPurchaseIdAscIdAsc();

    /** 按书籍汇总累计已售数量，只统计仍能对应到书籍的明细 */
    @Query("""
            select i.bookId as bookId, sum(i.quantity) as soldQuantity
              from PurchaseHistoryItem i
             where i.bookId is not null
             group by i.bookId
            """)
    List<BookSalesSummary> summarizeSoldQuantities();

    /** 某本书的累计已售数量，没有售出记录时返回 0 */
    @Query("""
            select coalesce(sum(i.quantity), 0)
              from PurchaseHistoryItem i
             where i.bookId = :bookId
            """)
    Long sumSoldQuantityByBookId(@Param("bookId") Long bookId);
}
