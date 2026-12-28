package com.bookstore.bookstorebackend.service;

import com.bookstore.bookstorebackend.entity.Book;
import com.bookstore.bookstorebackend.entity.BrowseHistory;
import com.bookstore.bookstorebackend.entity.PurchaseHistory;
import com.bookstore.bookstorebackend.entity.PurchaseHistoryItem;
import com.bookstore.bookstorebackend.entity.User;
import com.bookstore.bookstorebackend.repository.BookRepository;
import com.bookstore.bookstorebackend.repository.BrowseHistoryRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryItemRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryRepository;
import com.bookstore.bookstorebackend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 历史记录业务逻辑。普通用户和管理员共用，按 username 严格隔离。
 *
 * 两类记录分别存放、分别统计：
 * 1. 浏览记录：每进入一次书籍详情页记录一条，包含进入时的时间；
 * 2. 购买记录：只有购物车结算成功才写入，包含购买时间、金额、数量及明细。
 */
@Service
public class HistoryService {

    @Autowired
    private BrowseHistoryRepository browseHistoryRepository;

    @Autowired
    private PurchaseHistoryRepository purchaseHistoryRepository;

    @Autowired
    private PurchaseHistoryItemRepository purchaseHistoryItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookRepository bookRepository;

    /**
     * 记录一次进入书籍详情页。时间以服务器时间为准，不接受前端传入的时间。
     */
    @Transactional
    public Map<String, Object> recordBrowse(String rawUsername, Long bookId) {
        String username = requireUser(rawUsername);
        if (bookId == null || bookId <= 0) {
            throw new HistoryException(400, "书籍编号不正确");
        }
        Book book = bookRepository.findById(bookId)
                .orElseThrow(() -> new HistoryException(404, "这本书不存在，可能已经被删除"));

        BrowseHistory history = new BrowseHistory();
        history.setUsername(username);
        history.setBookId(book.getId());
        history.setBookTitle(book.getTitle());
        history.setBookAuthor(book.getAuthor() == null ? "" : book.getAuthor());
        history.setCoverColor(book.getCoverColor());
        history.setClickTime(LocalDateTime.now());
        BrowseHistory saved = browseHistoryRepository.save(history);
        return toBrowseRow(saved);
    }

    /**
     * 写入一次成功购买的记录及明细。
     *
     * 由 {@link CartService#checkout} 在同一事务中调用，因此只要结算回滚，
     * 购买记录也会一并回滚，不会出现“没结算却记了一笔”的情况。
     *
     * @param lines 本次实际买到的条目快照，名称与价格均取自结算时的数据库数据
     */
    @Transactional
    public PurchaseHistory recordPurchase(
            String username,
            List<PurchaseLine> lines,
            int totalQuantity,
            BigDecimal totalAmount,
            LocalDateTime purchaseTime) {
        PurchaseHistory history = new PurchaseHistory();
        history.setUsername(username);
        history.setPurchaseTime(purchaseTime);
        history.setItemCount(lines == null ? 0 : lines.size());
        history.setTotalQuantity(totalQuantity);
        history.setTotalAmount(totalAmount.setScale(2, RoundingMode.HALF_UP));
        PurchaseHistory saved = purchaseHistoryRepository.save(history);

        if (lines != null && !lines.isEmpty()) {
            List<PurchaseHistoryItem> items = new ArrayList<>();
            for (PurchaseLine line : lines) {
                PurchaseHistoryItem item = new PurchaseHistoryItem();
                item.setPurchaseId(saved.getId());
                item.setBookId(line.bookId());
                item.setBookTitle(line.bookTitle());
                item.setUnitPrice(line.unitPrice().setScale(2, RoundingMode.HALF_UP));
                item.setQuantity(line.quantity());
                item.setSubtotal(line.subtotal().setScale(2, RoundingMode.HALF_UP));
                items.add(item);
            }
            purchaseHistoryItemRepository.saveAll(items);
        }
        return saved;
    }

    /**
     * 查询某个账号的完整历史：两类记录分开统计，列表均按时间倒序。
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getHistory(String rawUsername) {
        String username = requireUser(rawUsername);

        List<BrowseHistory> browseRows =
                browseHistoryRepository.findByUsernameOrderByClickTimeDescIdDesc(username);
        List<PurchaseHistory> purchaseRows =
                purchaseHistoryRepository.findByUsernameOrderByPurchaseTimeDescIdDesc(username);

        List<Map<String, Object>> browseRecords = new ArrayList<>();
        List<String> distinctBrowsedBooks = new ArrayList<>();
        for (BrowseHistory row : browseRows) {
            browseRecords.add(toBrowseRow(row));
            String identity = row.getBookId() != null
                    ? "id:" + row.getBookId()
                    : "title:" + row.getBookTitle();
            if (!distinctBrowsedBooks.contains(identity)) {
                distinctBrowsedBooks.add(identity);
            }
        }

        Map<Long, List<PurchaseHistoryItem>> itemsByPurchase = new LinkedHashMap<>();
        if (!purchaseRows.isEmpty()) {
            List<Long> purchaseIds = purchaseRows.stream()
                    .map(PurchaseHistory::getId)
                    .toList();
            itemsByPurchase = purchaseHistoryItemRepository
                    .findByPurchaseIdInOrderByPurchaseIdAscIdAsc(purchaseIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                            PurchaseHistoryItem::getPurchaseId,
                            LinkedHashMap::new,
                            Collectors.toList()
                    ));
        }

        List<Map<String, Object>> purchaseRecords = new ArrayList<>();
        int totalPurchaseQuantity = 0;
        BigDecimal totalPurchaseAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (PurchaseHistory purchase : purchaseRows) {
            int quantity = purchase.getTotalQuantity() == null ? 0 : purchase.getTotalQuantity();
            BigDecimal amount = purchase.getTotalAmount() == null
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : purchase.getTotalAmount();
            totalPurchaseQuantity += quantity;
            totalPurchaseAmount = totalPurchaseAmount.add(amount);
            purchaseRecords.add(toPurchaseRow(
                    purchase,
                    itemsByPurchase.getOrDefault(purchase.getId(), List.of())
            ));
        }

        Map<String, Object> browseStats = new LinkedHashMap<>();
        browseStats.put("totalCount", browseRows.size());
        browseStats.put("bookCount", distinctBrowsedBooks.size());
        browseStats.put("records", browseRecords);

        Map<String, Object> purchaseStats = new LinkedHashMap<>();
        purchaseStats.put("orderCount", purchaseRows.size());
        purchaseStats.put("totalQuantity", totalPurchaseQuantity);
        purchaseStats.put("totalAmount", totalPurchaseAmount.setScale(2, RoundingMode.HALF_UP));
        purchaseStats.put("records", purchaseRecords);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("username", username);
        result.put("browse", browseStats);
        result.put("purchase", purchaseStats);
        return result;
    }

    private Map<String, Object> toBrowseRow(BrowseHistory row) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", row.getId());
        item.put("bookId", row.getBookId());
        item.put("bookTitle", row.getBookTitle());
        item.put("bookAuthor", row.getBookAuthor());
        item.put("coverColor", row.getCoverColor());
        item.put("clickTime", row.getClickTime());
        return item;
    }

    private Map<String, Object> toPurchaseRow(
            PurchaseHistory purchase,
            List<PurchaseHistoryItem> items) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", purchase.getId());
        row.put("purchaseTime", purchase.getPurchaseTime());
        row.put("itemCount", purchase.getItemCount());
        row.put("totalQuantity", purchase.getTotalQuantity());
        row.put("totalAmount", purchase.getTotalAmount());

        List<Map<String, Object>> itemRows = new ArrayList<>();
        for (PurchaseHistoryItem item : items) {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("id", item.getId());
            line.put("bookId", item.getBookId());
            line.put("bookTitle", item.getBookTitle());
            line.put("unitPrice", item.getUnitPrice());
            line.put("quantity", item.getQuantity());
            line.put("subtotal", item.getSubtotal());
            itemRows.add(line);
        }
        row.put("items", itemRows);
        return row;
    }

    /** 校验账号存在，返回数据库里保存的用户名，普通用户与管理员使用同一套校验 */
    private String requireUser(String rawUsername) {
        String username = rawUsername == null ? "" : rawUsername.trim();
        if (username.isEmpty()) {
            throw new HistoryException(400, "缺少用户名，请重新登录后再试");
        }
        User user = userRepository.findByUsername(username);
        if (user == null) {
            throw new HistoryException(404, "用户不存在，请重新登录后再试");
        }
        return user.getUsername();
    }

    /** 结算时交给历史模块的一条购买明细，全部取自结算事务内的真实数据 */
    public record PurchaseLine(
            Long bookId,
            String bookTitle,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal subtotal) {
    }

    /** 历史业务校验失败，由 Controller 转成 { code, message } */
    public static class HistoryException extends RuntimeException {
        private final int code;

        public HistoryException(int code, String message) {
            super(message);
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }
}
