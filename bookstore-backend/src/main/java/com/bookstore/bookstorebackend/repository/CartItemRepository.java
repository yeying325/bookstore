package com.bookstore.bookstorebackend.repository;

import com.bookstore.bookstorebackend.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    /** 某个账号的购物车，按加入顺序排列 */
    List<CartItem> findByUsernameOrderByIdAsc(String username);

    /** 查找某个账号购物车里的指定书籍 */
    CartItem findByUsernameAndBookId(String username, Long bookId);

    /** 清空某个账号的购物车 */
    void deleteByUsername(String username);

    /** 书籍被删除后，把各个购物车里的这本书一起移除 */
    void deleteByBookId(Long bookId);
}
