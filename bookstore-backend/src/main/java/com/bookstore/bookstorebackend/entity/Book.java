package com.bookstore.bookstorebackend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 书籍实体，对应数据库中的 books 表。
 * 表中的 tags 是“科幻,中国文学”这样的字符串，
 * 通过 StringListConverter 自动转换成 List<String>，前端拿到的就是数组。
 */
@Entity
@Table(name = "books")
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 100)
    private String author;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(length = 500)
    private String intro;

    @Convert(converter = StringListConverter.class)
    @Column(length = 200)
    private List<String> tags = new ArrayList<>();

    @Column(name = "cover_color", length = 20)
    private String coverColor;

    @Column(name = "is_recommend", nullable = false)
    private Boolean recommend = false;

    /** 早期手动热门标记，仅为兼容旧数据保留；热门榜单已改为按累计销量实时计算 */
    @Column(name = "is_hot", nullable = false)
    private Boolean hot = false;

    /** 剩余库存。加入购物车不扣减，只有结算成功时才扣减；0 表示告罄 */
    @Column(nullable = false)
    private Integer stock = 20;

    /**
     * 累计已售数量，来自 purchase_history_items 的实时汇总，不保存在 books 表里。
     * 仅用于接口返回给前端展示销量和计算热门榜单。
     */
    @Transient
    private Integer soldQuantity = 0;

    @Column(name = "create_time", updatable = false)
    private LocalDateTime createTime;

    @Column(name = "update_time")
    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getIntro() {
        return intro;
    }

    public void setIntro(String intro) {
        this.intro = intro;
    }

    public List<String> getTags() {
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public String getCoverColor() {
        return coverColor;
    }

    public void setCoverColor(String coverColor) {
        this.coverColor = coverColor;
    }

    public Boolean getRecommend() {
        return recommend;
    }

    public void setRecommend(Boolean recommend) {
        this.recommend = recommend;
    }

    public Boolean getHot() {
        return hot;
    }

    public void setHot(Boolean hot) {
        this.hot = hot;
    }

    public Integer getStock() {
        return stock;
    }

    public void setStock(Integer stock) {
        this.stock = stock;
    }

    public Integer getSoldQuantity() {
        return soldQuantity;
    }

    public void setSoldQuantity(Integer soldQuantity) {
        this.soldQuantity = soldQuantity == null ? 0 : soldQuantity;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}
