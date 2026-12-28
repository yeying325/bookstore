package com.bookstore.bookstorebackend.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * 浏览记录：账号每进入一次书籍详情页，就保存一条。
 *
 * 书名、作者、封面颜色在这里保存的是进入详情页时的快照，
 * 即使之后书籍被修改或删除，历史记录仍然可以完整展示。
 */
@Entity
@Table(name = "browse_history")
public class BrowseHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String username;

    /** 书籍被删除后，数据库会把该字段置空，表示原书已不存在 */
    @Column(name = "book_id")
    private Long bookId;

    @Column(name = "book_title", nullable = false, length = 100)
    private String bookTitle;

    @Column(name = "book_author", nullable = false, length = 100)
    private String bookAuthor = "";

    @Column(name = "cover_color", length = 20)
    private String coverColor;

    @Column(name = "click_time", nullable = false)
    private LocalDateTime clickTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Long getBookId() {
        return bookId;
    }

    public void setBookId(Long bookId) {
        this.bookId = bookId;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public void setBookTitle(String bookTitle) {
        this.bookTitle = bookTitle;
    }

    public String getBookAuthor() {
        return bookAuthor;
    }

    public void setBookAuthor(String bookAuthor) {
        this.bookAuthor = bookAuthor;
    }

    public String getCoverColor() {
        return coverColor;
    }

    public void setCoverColor(String coverColor) {
        this.coverColor = coverColor;
    }

    public LocalDateTime getClickTime() {
        return clickTime;
    }

    public void setClickTime(LocalDateTime clickTime) {
        this.clickTime = clickTime;
    }
}
