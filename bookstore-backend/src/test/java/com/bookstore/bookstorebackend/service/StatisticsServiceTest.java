package com.bookstore.bookstorebackend.service;

import com.bookstore.bookstorebackend.entity.Book;
import com.bookstore.bookstorebackend.entity.PurchaseHistory;
import com.bookstore.bookstorebackend.entity.PurchaseHistoryItem;
import com.bookstore.bookstorebackend.repository.BookRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryItemRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatisticsServiceTest {

    @Mock
    private PurchaseHistoryRepository purchaseHistoryRepository;

    @Mock
    private PurchaseHistoryItemRepository purchaseHistoryItemRepository;

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private StatisticsService statisticsService;

    @Test
    @SuppressWarnings("unchecked")
    void statisticsSeparatesTagSalesAndBuildsAccountPurchaseDetails() {
        LocalDateTime olderTime = LocalDateTime.of(2026, 9, 1, 10, 30, 5);
        LocalDateTime newerTime = LocalDateTime.of(2026, 9, 2, 14, 5, 30);
        PurchaseHistory older = purchase(10L, "tom", olderTime, 2, 4, "139.00");
        PurchaseHistory newer = purchase(20L, "lily", newerTime, 2, 3, "126.00");
        when(purchaseHistoryRepository.findAllByOrderByPurchaseTimeDescIdDesc())
                .thenReturn(List.of(newer, older));
        when(purchaseHistoryItemRepository.findAllByOrderByPurchaseIdAscIdAsc())
                .thenReturn(List.of(
                        item(101L, 10L, 1L, "三体", "38.00", 3, "114.00"),
                        item(102L, 10L, 2L, "活着", "25.00", 1, "25.00"),
                        item(201L, 20L, 4L, "解忧杂货店", "42.00", 2, "84.00"),
                        item(202L, 20L, null, "已经下架的书", "42.00", 1, "42.00")
                ));
        when(bookRepository.findAllById(any())).thenReturn(List.of(
                book(1L, "三体", "科幻", "中国文学"),
                book(2L, "活着", "文学", "文学", "人生"),
                book(4L, "解忧杂货店")
        ));

        Map<String, Object> data = statisticsService.getStatistics();

        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(2, summary.get("orderCount"));
        assertEquals(7, summary.get("totalQuantity"));
        assertEquals(new BigDecimal("265.00"), summary.get("totalAmount"));
        assertEquals(2, summary.get("buyerCount"));

        List<Map<String, Object>> tags = (List<Map<String, Object>>) data.get("tagStats");
        assertEquals(6, tags.size());
        // 三体卖出 3 本、有 2 个标签：每个标签都完整统计 3 本，不做均分
        assertQuantity(3, tag(tags, "科幻").get("salesQuantity"));
        assertQuantity(3, tag(tags, "中国文学").get("salesQuantity"));
        // 重复标签只算一次；活着卖出 1 本，“文学”和“人生”各完整统计 1 本
        assertQuantity(1, tag(tags, "文学").get("salesQuantity"));
        assertQuantity(1, tag(tags, "人生").get("salesQuantity"));
        // 无标签和已下架分别按整本归入单独分类
        assertQuantity(2, tag(tags, "未分类").get("salesQuantity"));
        assertQuantity(1, tag(tags, "已下架").get("salesQuantity"));

        // 标签销量合计为 3 + 3 + 1 + 1 + 2 + 1 = 11，可大于实际售出的 7 本
        long totalTagSales = tags.stream()
                .map(row -> (Long) row.get("salesQuantity"))
                .mapToLong(Long::longValue)
                .sum();
        assertEquals(11L, totalTagSales);
        assertEquals(7, summary.get("totalQuantity"));
        // 占比分母使用标签销量合计 11：科幻 3/11 = 27.27%
        assertDecimal("27.27", tag(tags, "科幻").get("percentage"));
        assertDecimal("27.27", tag(tags, "中国文学").get("percentage"));
        assertDecimal("18.18", tag(tags, "未分类").get("percentage"));
        assertDecimal("9.09", tag(tags, "文学").get("percentage"));
        assertDecimal("9.09", tag(tags, "人生").get("percentage"));
        assertDecimal("9.09", tag(tags, "已下架").get("percentage"));

        BigDecimal percentageTotal = tags.stream()
                .map(row -> (BigDecimal) row.get("percentage"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        // 每个标签独立四舍五入保留两位小数，展示值合计允许有 0.01 的舍入差
        assertTrue(percentageTotal.compareTo(new BigDecimal("99.99")) >= 0
                && percentageTotal.compareTo(new BigDecimal("100.01")) <= 0);

        List<Map<String, Object>> details =
                (List<Map<String, Object>>) data.get("purchaseDetails");
        assertEquals(2, details.size());
        assertEquals("lily", details.get(0).get("username"));
        assertEquals(newerTime, details.get(0).get("purchaseTime"));
        assertEquals(new BigDecimal("126.00"), details.get(0).get("totalAmount"));
        List<Map<String, Object>> lilyItems =
                (List<Map<String, Object>>) details.get(0).get("items");
        assertEquals(2, lilyItems.size());
        assertEquals("解忧杂货店", lilyItems.get(0).get("bookTitle"));
        assertDecimal("84.00", lilyItems.get(0).get("subtotal"));
        assertEquals("已经下架的书", lilyItems.get(1).get("bookTitle"));

        assertEquals("tom", details.get(1).get("username"));
        assertEquals(olderTime, details.get(1).get("purchaseTime"));
        List<Map<String, Object>> tomItems =
                (List<Map<String, Object>>) details.get(1).get("items");
        assertEquals(3, tomItems.get(0).get("quantity"));
        assertDecimal("38.00", tomItems.get(0).get("unitPrice"));
        assertDecimal("114.00", tomItems.get(0).get("subtotal"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void statisticsForNoSalesReturnsZeroSummaryAndEmptyLists() {
        when(purchaseHistoryRepository.findAllByOrderByPurchaseTimeDescIdDesc()).thenReturn(List.of());
        when(purchaseHistoryItemRepository.findAllByOrderByPurchaseIdAscIdAsc()).thenReturn(List.of());

        Map<String, Object> data = statisticsService.getStatistics();

        Map<String, Object> summary = (Map<String, Object>) data.get("summary");
        assertEquals(0, summary.get("orderCount"));
        assertEquals(0, summary.get("totalQuantity"));
        assertEquals(new BigDecimal("0.00"), summary.get("totalAmount"));
        assertEquals(0, summary.get("buyerCount"));
        assertTrue(((List<?>) data.get("tagStats")).isEmpty());
        assertTrue(((List<?>) data.get("purchaseDetails")).isEmpty());
        verifyNoInteractions(bookRepository);
    }

    private Map<String, Object> tag(List<Map<String, Object>> rows, String name) {
        return rows.stream()
                .filter(row -> name.equals(row.get("tag")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少标签：" + name));
    }

    private void assertDecimal(String expected, Object actual) {
        assertEquals(0, new BigDecimal(expected).compareTo((BigDecimal) actual),
                "期望 " + expected + "，实际 " + actual);
    }

    private void assertQuantity(long expected, Object actual) {
        assertEquals(expected, ((Number) actual).longValue());
    }

    private PurchaseHistory purchase(
            Long id, String username, LocalDateTime time, int itemCount, int quantity, String amount) {
        PurchaseHistory row = new PurchaseHistory();
        row.setId(id);
        row.setUsername(username);
        row.setPurchaseTime(time);
        row.setItemCount(itemCount);
        row.setTotalQuantity(quantity);
        row.setTotalAmount(new BigDecimal(amount));
        return row;
    }

    private PurchaseHistoryItem item(
            Long id, Long purchaseId, Long bookId, String title,
            String unitPrice, int quantity, String subtotal) {
        PurchaseHistoryItem item = new PurchaseHistoryItem();
        item.setId(id);
        item.setPurchaseId(purchaseId);
        item.setBookId(bookId);
        item.setBookTitle(title);
        item.setUnitPrice(new BigDecimal(unitPrice));
        item.setQuantity(quantity);
        item.setSubtotal(new BigDecimal(subtotal));
        return item;
    }

    private Book book(Long id, String title, String... tags) {
        Book book = new Book();
        book.setId(id);
        book.setTitle(title);
        book.setTags(List.of(tags));
        return book;
    }
}
