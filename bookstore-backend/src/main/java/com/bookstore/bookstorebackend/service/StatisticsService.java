package com.bookstore.bookstorebackend.service;

import com.bookstore.bookstorebackend.entity.Book;
import com.bookstore.bookstorebackend.entity.PurchaseHistory;
import com.bookstore.bookstorebackend.entity.PurchaseHistoryItem;
import com.bookstore.bookstorebackend.repository.BookRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryItemRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 管理员数据统计：汇总所有账号的成功购买记录。
 *
 * 1. 标签售卖占比：按购买明细中的实际数量统计各标签占比；
 *    一本书有多个标签时，每卖出一本，每个标签都完整计 1 本，不做均分。
 *    因此各标签销量之和可能大于实际售出件数，占比以标签销量合计作为分母。
 *    没有标签的书籍归入“未分类”，已下架（购买明细失去书籍关联）的归入“已下架”。
 * 2. 购买明细：逐笔返回账号、购买时间、书籍、单价、数量、小计和整单合计。
 */
@Service
public class StatisticsService {

    public static final String UNCATEGORIZED_TAG = "未分类";
    public static final String REMOVED_BOOK_TAG = "已下架";

    @Autowired
    private PurchaseHistoryRepository purchaseHistoryRepository;

    @Autowired
    private PurchaseHistoryItemRepository purchaseHistoryItemRepository;

    @Autowired
    private BookRepository bookRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> getStatistics() {
        List<PurchaseHistory> purchases =
                purchaseHistoryRepository.findAllByOrderByPurchaseTimeDescIdDesc();
        List<PurchaseHistoryItem> items =
                purchaseHistoryItemRepository.findAllByOrderByPurchaseIdAscIdAsc();

        Map<String, Object> summary = buildSummary(purchases);
        List<Map<String, Object>> tagStats = buildTagStats(items);
        List<Map<String, Object>> purchaseDetails = buildPurchaseDetails(purchases, items);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", summary);
        result.put("tagStats", tagStats);
        result.put("purchaseDetails", purchaseDetails);
        return result;
    }

    private Map<String, Object> buildSummary(List<PurchaseHistory> purchases) {
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        Set<String> buyers = new LinkedHashSet<>();

        for (PurchaseHistory purchase : purchases) {
            totalQuantity += purchase.getTotalQuantity() == null ? 0 : purchase.getTotalQuantity();
            if (purchase.getTotalAmount() != null) {
                totalAmount = totalAmount.add(purchase.getTotalAmount());
            }
            if (purchase.getUsername() != null && !purchase.getUsername().isBlank()) {
                buyers.add(purchase.getUsername());
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("orderCount", purchases.size());
        summary.put("totalQuantity", totalQuantity);
        summary.put("totalAmount", totalAmount.setScale(2, RoundingMode.HALF_UP));
        summary.put("buyerCount", buyers.size());
        return summary;
    }

    private List<Map<String, Object>> buildTagStats(List<PurchaseHistoryItem> items) {
        if (items.isEmpty()) {
            return List.of();
        }

        Set<Long> bookIds = items.stream()
                .map(PurchaseHistoryItem::getBookId)
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, Book> booksById = bookIds.isEmpty()
                ? Map.of()
                : bookRepository.findAllById(bookIds).stream()
                        .collect(Collectors.toMap(Book::getId, book -> book, (first, second) -> first));

        // 一本书有几个标签，每卖出一本，它的每个标签都完整累计这本的数量
        Map<String, Long> salesByTag = new LinkedHashMap<>();
        for (PurchaseHistoryItem item : items) {
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            if (quantity <= 0) {
                continue;
            }
            List<String> tags = resolveTags(item, booksById);
            for (String tag : tags) {
                salesByTag.merge(tag, (long) quantity, Long::sum);
            }
        }

        long totalTagSales = salesByTag.values().stream()
                .mapToLong(Long::longValue)
                .sum();
        if (totalTagSales <= 0) {
            return List.of();
        }

        List<Map.Entry<String, Long>> sorted = new ArrayList<>(salesByTag.entrySet());
        sorted.sort((left, right) -> {
            int bySales = Long.compare(right.getValue(), left.getValue());
            return bySales != 0 ? bySales : left.getKey().compareTo(right.getKey());
        });

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<String, Long> entry : sorted) {
            long tagSales = entry.getValue();
            // 占比分母是所有标签自己的销量之和；多标签书会在每个标签下完整计入
            BigDecimal percentage = BigDecimal.valueOf(tagSales)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(totalTagSales), 2, RoundingMode.HALF_UP);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tag", entry.getKey());
            row.put("salesQuantity", tagSales);
            row.put("percentage", percentage);
            rows.add(row);
        }
        return rows;
    }

    /**
     * 找到一件购买明细对应的标签：
     * 已经下架的书籍没有当前标签可用，单独归类；没有设置标签的书籍归为未分类。
     * 同一本书重复设置相同标签时只统计一次。
     */
    private List<String> resolveTags(PurchaseHistoryItem item, Map<Long, Book> booksById) {
        if (item.getBookId() == null) {
            return List.of(REMOVED_BOOK_TAG);
        }
        Book book = booksById.get(item.getBookId());
        if (book == null) {
            return List.of(REMOVED_BOOK_TAG);
        }
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        if (book.getTags() != null) {
            for (String tag : book.getTags()) {
                if (tag != null && !tag.isBlank()) {
                    cleaned.add(tag.trim());
                }
            }
        }
        return cleaned.isEmpty() ? List.of(UNCATEGORIZED_TAG) : new ArrayList<>(cleaned);
    }

    private List<Map<String, Object>> buildPurchaseDetails(
            List<PurchaseHistory> purchases,
            List<PurchaseHistoryItem> allItems) {
        Map<Long, List<PurchaseHistoryItem>> itemsByPurchase = allItems.stream()
                .collect(Collectors.groupingBy(
                        PurchaseHistoryItem::getPurchaseId,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        List<Map<String, Object>> details = new ArrayList<>();
        for (PurchaseHistory purchase : purchases) {
            Map<String, Object> order = new LinkedHashMap<>();
            order.put("purchaseId", purchase.getId());
            order.put("username", purchase.getUsername());
            order.put("purchaseTime", purchase.getPurchaseTime());
            order.put("itemCount", purchase.getItemCount());
            order.put("totalQuantity", purchase.getTotalQuantity());
            order.put("totalAmount", purchase.getTotalAmount());

            List<Map<String, Object>> itemRows = new ArrayList<>();
            for (PurchaseHistoryItem item : itemsByPurchase.getOrDefault(purchase.getId(), List.of())) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", item.getId());
                row.put("bookId", item.getBookId());
                row.put("bookTitle", item.getBookTitle());
                row.put("unitPrice", item.getUnitPrice());
                row.put("quantity", item.getQuantity());
                row.put("subtotal", item.getSubtotal());
                itemRows.add(row);
            }
            order.put("items", itemRows);
            details.add(order);
        }
        return details;
    }
}
