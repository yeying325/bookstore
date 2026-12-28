package com.bookstore.bookstorebackend.repository;

import com.bookstore.bookstorebackend.entity.Book;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BookRepository extends JpaRepository<Book, Long> {

    /** 全部书籍，按 id 升序（首页用） */
    List<Book> findAllByOrderByIdAsc();

    /** 推荐书籍（“推荐”页用） */
    List<Book> findByRecommendTrueOrderByIdAsc();

    /** 热门书籍（“热门”页用） */
    List<Book> findByHotTrueOrderByIdAsc();

    /**
     * 原子扣减库存：只有剩余库存足够时才更新，避免并发结算把库存扣成负数。
     *
     * @return 1=扣减成功，0=库存不足或书籍不存在
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update Book b
               set b.stock = b.stock - :quantity,
                   b.updateTime = :updateTime
             where b.id = :bookId
               and b.stock >= :quantity
            """)
    int deductStock(
            @Param("bookId") Long bookId,
            @Param("quantity") int quantity,
            @Param("updateTime") LocalDateTime updateTime
    );
}
