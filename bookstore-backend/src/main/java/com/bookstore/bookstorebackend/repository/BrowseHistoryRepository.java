package com.bookstore.bookstorebackend.repository;

import com.bookstore.bookstorebackend.entity.BrowseHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BrowseHistoryRepository extends JpaRepository<BrowseHistory, Long> {

    /** 某个账号的浏览记录，最新的排在最前面 */
    List<BrowseHistory> findByUsernameOrderByClickTimeDescIdDesc(String username);
}
