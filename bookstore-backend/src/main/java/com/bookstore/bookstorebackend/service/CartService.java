package com.bookstore.bookstorebackend.service;

import com.bookstore.bookstorebackend.entity.Book;
import com.bookstore.bookstorebackend.entity.CartItem;
import com.bookstore.bookstorebackend.entity.User;
import com.bookstore.bookstorebackend.repository.BookRepository;
import com.bookstore.bookstorebackend.repository.CartItemRepository;
import com.bookstore.bookstorebackend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 购物车业务逻辑。
 *
 * 购物车保存在 MySQL 的 cart_items 表里，按 username 区分账号。
 * 返回给前端时，会把每本书的最新名称、价格、封面等信息一起带上，
 * 并计算单本小计、商品总件数和总金额。
 */
@Service
public class CartService {

    /** 同一本书在一次购物车里最多放 99 本，避免误点或异常请求 */
    public static final int MAX_QUANTITY_PER_BOOK = 99;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private HistoryService historyService;

    /** 查看某个账号的购物车 */
    @Transactional(readOnly = true)
    public Map<String, Object> getCart(String username) {
        String canonicalUsername = requireUser(username);
        return buildCart(canonicalUsername);
    }

    /**
     * 加入购物车：没有这本书就新增一条，已经存在就把数量累加。
     *
     * @param quantity 本次加入的数量，不传时默认 1
     */
    @Transactional
    public Map<String, Object> addItem(String username, Long bookId, Integer quantity) {
        String canonicalUsername = requireUser(username);
        Book book = requireBook(bookId);
        int addQuantity = quantity == null ? 1 : quantity;
        validateQuantity(addQuantity);

        CartItem existing = cartItemRepository.findByUsernameAndBookId(canonicalUsername, bookId);
        int newQuantity = (existing == null ? 0 : existing.getQuantity()) + addQuantity;
        if (newQuantity > MAX_QUANTITY_PER_BOOK) {
            throw new CartException(400, "同一本书最多加入 " + MAX_QUANTITY_PER_BOOK + " 本");
        }
        int stock = stockOf(book);
        if (newQuantity > stock) {
            throw inventoryError(book, stock);
        }

        LocalDateTime now = LocalDateTime.now();
        if (existing == null) {
            CartItem item = new CartItem();
            item.setUsername(canonicalUsername);
            item.setBookId(bookId);
            item.setQuantity(addQuantity);
            item.setCreateTime(now);
            item.setUpdateTime(now);
            cartItemRepository.save(item);
        } else {
            existing.setQuantity(newQuantity);
            existing.setUpdateTime(now);
            cartItemRepository.save(existing);
        }
        return buildCart(canonicalUsername);
    }

    /** 直接修改某本书的数量 */
    @Transactional
    public Map<String, Object> updateQuantity(String username, Long bookId, Integer quantity) {
        String canonicalUsername = requireUser(username);
        Book book = requireBook(bookId);
        validateQuantity(quantity);
        int stock = stockOf(book);
        if (quantity > stock) {
            throw inventoryError(book, stock);
        }

        CartItem item = cartItemRepository.findByUsernameAndBookId(canonicalUsername, bookId);
        if (item == null) {
            throw new CartException(404, "购物车里没有这本书");
        }
        item.setQuantity(quantity);
        item.setUpdateTime(LocalDateTime.now());
        cartItemRepository.save(item);
        return buildCart(canonicalUsername);
    }

    /** 从购物车移除一本书（重复删除也视为成功） */
    @Transactional
    public Map<String, Object> removeItem(String username, Long bookId) {
        String canonicalUsername = requireUser(username);
        if (bookId == null || bookId <= 0) {
            throw new CartException(400, "书籍编号不正确");
        }
        CartItem item = cartItemRepository.findByUsernameAndBookId(canonicalUsername, bookId);
        if (item != null) {
            cartItemRepository.delete(item);
        }
        return buildCart(canonicalUsername);
    }

    /** 清空某个账号的购物车 */
    @Transactional
    public Map<String, Object> clearCart(String username) {
        String canonicalUsername = requireUser(username);
        cartItemRepository.deleteByUsername(canonicalUsername);
        return buildCart(canonicalUsername);
    }

    /**
     * 结算购物车里勾选的书籍。
     *
     * 金额全部以后端数据库里的最新书价为准，返回本次结算明细和剩余购物车。
     * 只要有一本所选书籍已经不在购物车里，或者库存不足，就拒绝整笔结算。
     * 库存使用带条件的原子更新逐本扣减，任何一本失败都会抛异常回滚整个事务；
     * 删除购物车条目、金额统计和库存扣减在同一次事务里完成。
     */
    @Transactional
    public Map<String, Object> checkout(String username, List<Long> bookIds) {
        String canonicalUsername = requireUser(username);
        if (bookIds == null || bookIds.isEmpty()) {
            throw new CartException(400, "请先选择要结算的书籍");
        }

        Set<Long> selectedIds = new LinkedHashSet<>();
        for (Long bookId : bookIds) {
            if (bookId == null || bookId <= 0) {
                throw new CartException(400, "所选书籍编号不正确");
            }
            selectedIds.add(bookId);
        }

        List<CartItem> allItems = cartItemRepository.findByUsernameOrderByIdAsc(canonicalUsername);
        Set<Long> availableIds = allItems.stream()
                .map(CartItem::getBookId)
                .collect(Collectors.toSet());
        if (!availableIds.containsAll(selectedIds)) {
            throw new CartException(404, "所选书籍已不在购物车中，请刷新后重试");
        }

        Map<Long, Book> booksById = loadBooks(allItems);
        List<CartItem> purchasedItems = allItems.stream()
                .filter(item -> selectedIds.contains(item.getBookId()))
                .toList();
        List<CartItem> remainingItems = allItems.stream()
                .filter(item -> !selectedIds.contains(item.getBookId()))
                .toList();

        Map<String, Object> checkoutSummary = summarize(purchasedItems, booksById);
        if ((int) checkoutSummary.get("itemCount") != selectedIds.size()) {
            throw new CartException(404, "所选书籍不存在，可能已经被管理员删除");
        }

        // 先整体检查一遍，常见库存不足直接给出具体剩余数量，不执行任何更新
        for (CartItem item : purchasedItems) {
            Book book = booksById.get(item.getBookId());
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            int stock = stockOf(book);
            if (quantity > stock) {
                throw inventoryError(book, stock);
            }
        }

        // 再逐本原子扣减；若并发结算在两步之间抢走库存，异常会回滚整个事务
        LocalDateTime stockUpdateTime = LocalDateTime.now();
        for (CartItem item : purchasedItems) {
            Book book = booksById.get(item.getBookId());
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            if (bookRepository.deductStock(book.getId(), quantity, stockUpdateTime) != 1) {
                throw new CartException(409, "《" + book.getTitle() + "》库存不足，请刷新购物车后重试");
            }
        }

        cartItemRepository.deleteAll(purchasedItems);

        // 购买历史与库存扣减、购物车移除处于同一事务：
        // 结算成功才留下记录，结算失败则整笔回滚，不会出现虚假的购买记录。
        LocalDateTime purchaseTime = LocalDateTime.now();
        List<HistoryService.PurchaseLine> purchaseLines = new ArrayList<>();
        for (CartItem item : purchasedItems) {
            Book book = booksById.get(item.getBookId());
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            BigDecimal unitPrice = book.getPrice() == null
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : book.getPrice();
            purchaseLines.add(new HistoryService.PurchaseLine(
                    book.getId(),
                    book.getTitle(),
                    unitPrice,
                    quantity,
                    calculateSubtotal(book, quantity)
            ));
        }
        historyService.recordPurchase(
                canonicalUsername,
                purchaseLines,
                (int) checkoutSummary.get("totalQuantity"),
                (BigDecimal) checkoutSummary.get("totalAmount"),
                purchaseTime
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("checkout", checkoutSummary);
        result.put("cart", buildCartView(remainingItems, booksById));
        return result;
    }

    /** 校验账号存在，返回数据库里保存的用户名，保证按账号隔离 */
    private String requireUser(String rawUsername) {
        String username = rawUsername == null ? "" : rawUsername.trim();
        if (username.isEmpty()) {
            throw new CartException(400, "缺少用户名，请重新登录后再试");
        }
        User user = userRepository.findByUsername(username);
        if (user == null) {
            throw new CartException(404, "用户不存在，请重新登录后再试");
        }
        return user.getUsername();
    }

    private Book requireBook(Long bookId) {
        if (bookId == null || bookId <= 0) {
            throw new CartException(400, "书籍编号不正确");
        }
        return bookRepository.findById(bookId)
                .orElseThrow(() -> new CartException(404, "这本书不存在，可能已经被删除"));
    }

    private int stockOf(Book book) {
        return book == null || book.getStock() == null ? 0 : Math.max(0, book.getStock());
    }

    private CartException inventoryError(Book book, int stock) {
        if (stock <= 0) {
            return new CartException(409, "《" + book.getTitle() + "》已告罄");
        }
        return new CartException(409, "《" + book.getTitle() + "》库存不足，仅剩 " + stock + " 本");
    }

    private void validateQuantity(Integer quantity) {
        if (quantity == null || quantity < 1 || quantity > MAX_QUANTITY_PER_BOOK) {
            throw new CartException(400, "数量必须在 1 到 " + MAX_QUANTITY_PER_BOOK + " 之间");
        }
    }

    /**
     * 拼装成前端方便直接使用的购物车快照。
     * 每本书只查一次，避免购物车条目多时逐条查数据库。
     */
    private Map<String, Object> buildCart(String username) {
        List<CartItem> cartItems = cartItemRepository.findByUsernameOrderByIdAsc(username);
        return buildCartView(cartItems, loadBooks(cartItems));
    }

    /** 一次查出购物车里涉及的全部书籍，避免逐条查询 */
    private Map<Long, Book> loadBooks(List<CartItem> cartItems) {
        List<Long> bookIds = cartItems.stream()
                .map(CartItem::getBookId)
                .distinct()
                .toList();
        return bookRepository.findAllById(bookIds).stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));
    }

    /** 把购物车条目和对应书籍拼装成前端直接使用的快照 */
    private Map<String, Object> buildCartView(List<CartItem> cartItems, Map<Long, Book> booksById) {
        List<Map<String, Object>> rows = new ArrayList<>();
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (CartItem item : cartItems) {
            Book book = booksById.get(item.getBookId());
            if (book == null) {
                continue;
            }
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            BigDecimal subtotal = calculateSubtotal(book, quantity);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", item.getId());
            row.put("bookId", item.getBookId());
            row.put("quantity", quantity);
            row.put("subtotal", subtotal);
            row.put("createTime", item.getCreateTime());
            row.put("updateTime", item.getUpdateTime());
            row.put("book", book);
            rows.add(row);

            totalQuantity += quantity;
            totalAmount = totalAmount.add(subtotal);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", rows);
        result.put("itemCount", rows.size());
        result.put("totalQuantity", totalQuantity);
        result.put("totalAmount", totalAmount);
        return result;
    }

    /** 统计一组购物车条目的种类、件数和金额，用于结算明细 */
    private Map<String, Object> summarize(List<CartItem> items, Map<Long, Book> booksById) {
        int itemCount = 0;
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (CartItem item : items) {
            Book book = booksById.get(item.getBookId());
            if (book == null) {
                continue;
            }
            int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
            itemCount++;
            totalQuantity += quantity;
            totalAmount = totalAmount.add(calculateSubtotal(book, quantity));
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("itemCount", itemCount);
        summary.put("totalQuantity", totalQuantity);
        summary.put("totalAmount", totalAmount);
        return summary;
    }

    private BigDecimal calculateSubtotal(Book book, int quantity) {
        BigDecimal price = book.getPrice() == null ? BigDecimal.ZERO : book.getPrice();
        return price.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** 业务校验失败时由 Controller 转成项目统一使用的 { code, message } 格式 */
    public static class CartException extends RuntimeException {
        private final int code;

        public CartException(int code, String message) {
            super(message);
            this.code = code;
        }

        public int getCode() {
            return code;
        }
    }
}
