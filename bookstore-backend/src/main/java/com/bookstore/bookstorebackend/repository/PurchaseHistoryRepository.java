package com.bookstore.bookstorebackend.repository;

import com.bookstore.bookstorebackend.entity.PurchaseHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PurchaseHistoryRepository extends JpaRepository<PurchaseHistory, Long> {

    /** 某个账号的购买记录，最新购买的排在最前面 */
    List<PurchaseHistory> findByUsernameOrderByPurchaseTimeDescIdDesc(String username);

    /** 全部账号的购买记录，最新购买的排在最前面（管理员数据统计用） */
    List<PurchaseHistory> findAllByOrderByPurchaseTimeDescIdDesc();
}
