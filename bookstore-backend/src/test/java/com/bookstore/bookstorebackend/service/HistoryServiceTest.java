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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HistoryServiceTest {

    @Mock
    private BrowseHistoryRepository browseHistoryRepository;

    @Mock
    private PurchaseHistoryRepository purchaseHistoryRepository;

    @Mock
    private PurchaseHistoryItemRepository purchaseHistoryItemRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private HistoryService historyService;

    @Test
    void recordBrowseStoresBookSnapshotAndServerClickTime() {
        when(userRepository.findByUsername("admin")).thenReturn(user("admin"));
        Book book = book(3L, "三体", "38.00");
        book.setAuthor("刘慈欣");
        book.setCoverColor("#2b6cb0");
        when(bookRepository.findById(3L)).thenReturn(Optional.of(book));
        AtomicReference<BrowseHistory> savedRow = new AtomicReference<>();
        when(browseHistoryRepository.save(any(BrowseHistory.class))).thenAnswer(invocation -> {
            BrowseHistory row = invocation.getArgument(0);
            row.setId(12L);
            savedRow.set(row);
            return row;
        });

        LocalDateTime before = LocalDateTime.now();
        Map<String, Object> result = historyService.recordBrowse("  admin  ", 3L);
        LocalDateTime after = LocalDateTime.now();

        BrowseHistory row = savedRow.get();
        assertEquals("admin", row.getUsername());
        assertEquals(3L, row.getBookId());
        assertEquals("三体", row.getBookTitle());
        assertEquals("刘慈欣", row.getBookAuthor());
        assertEquals("#2b6cb0", row.getCoverColor());
        assertFalse(row.getClickTime().isBefore(before));
        assertFalse(row.getClickTime().isAfter(after));
        assertEquals(12L, result.get("id"));
        assertEquals("三体", result.get("bookTitle"));
        assertEquals(row.getClickTime(), result.get("clickTime"));
    }

    @Test
    void recordBrowseRejectsMissingBookOrUnknownAccount() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());

        HistoryService.HistoryException missingBook = assertThrows(
                HistoryService.HistoryException.class,
                () -> historyService.recordBrowse("tom", 99L)
        );
        assertEquals(404, missingBook.getCode());

        when(userRepository.findByUsername("ghost")).thenReturn(null);
        HistoryService.HistoryException unknownUser = assertThrows(
                HistoryService.HistoryException.class,
                () -> historyService.recordBrowse("ghost", 1L)
        );
        assertEquals(404, unknownUser.getCode());
        verify(browseHistoryRepository, never()).save(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void recordPurchaseStoresTotalsAndImmutableLineSnapshots() {
        when(purchaseHistoryRepository.save(any(PurchaseHistory.class))).thenAnswer(invocation -> {
            PurchaseHistory purchase = invocation.getArgument(0);
            purchase.setId(88L);
            return purchase;
        });
        when(purchaseHistoryItemRepository.saveAll(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        LocalDateTime purchaseTime = LocalDateTime.of(2026, 9, 1, 10, 30, 5);
        List<HistoryService.PurchaseLine> lines = List.of(
                new HistoryService.PurchaseLine(1L, "三体", new BigDecimal("38.00"), 2, new BigDecimal("76.00")),
                new HistoryService.PurchaseLine(2L, "活着", new BigDecimal("25.00"), 1, new BigDecimal("25.00"))
        );

        PurchaseHistory saved = historyService.recordPurchase(
                "tom", lines, 3, new BigDecimal("101"), purchaseTime);

        assertEquals(88L, saved.getId());
        assertEquals("tom", saved.getUsername());
        assertEquals(purchaseTime, saved.getPurchaseTime());
        assertEquals(2, saved.getItemCount());
        assertEquals(3, saved.getTotalQuantity());
        assertEquals(new BigDecimal("101.00"), saved.getTotalAmount());

        ArgumentCaptor<List<PurchaseHistoryItem>> captor = ArgumentCaptor.forClass((Class) List.class);
        verify(purchaseHistoryItemRepository).saveAll(captor.capture());
        List<PurchaseHistoryItem> items = captor.getValue();
        assertEquals(2, items.size());
        PurchaseHistoryItem first = items.get(0);
        assertEquals(88L, first.getPurchaseId());
        assertEquals(1L, first.getBookId());
        assertEquals("三体", first.getBookTitle());
        assertEquals(new BigDecimal("38.00"), first.getUnitPrice());
        assertEquals(2, first.getQuantity());
        assertEquals(new BigDecimal("76.00"), first.getSubtotal());
        assertEquals("活着", items.get(1).getBookTitle());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getHistoryReturnsSeparateStatsAndDetailsForCurrentAccount() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        when(browseHistoryRepository.findByUsernameOrderByClickTimeDescIdDesc("tom"))
                .thenReturn(List.of(
                        browse(3L, "tom", 1L, "三体", LocalDateTime.of(2026, 9, 3, 9, 0)),
                        browse(2L, "tom", 2L, "活着", LocalDateTime.of(2026, 9, 2, 9, 0)),
                        browse(1L, "tom", 1L, "三体", LocalDateTime.of(2026, 9, 1, 9, 0))
                ));
        PurchaseHistory newer = purchase(20L, "tom", LocalDateTime.of(2026, 9, 3, 12, 0),
                2, 3, "101.00");
        PurchaseHistory older = purchase(10L, "tom", LocalDateTime.of(2026, 9, 1, 12, 0),
                1, 2, "50.00");
        when(purchaseHistoryRepository.findByUsernameOrderByPurchaseTimeDescIdDesc("tom"))
                .thenReturn(List.of(newer, older));
        when(purchaseHistoryItemRepository.findByPurchaseIdInOrderByPurchaseIdAscIdAsc(List.of(20L, 10L)))
                .thenReturn(List.of(
                        purchaseItem(201L, 20L, 1L, "三体", "38.00", 2, "76.00"),
                        purchaseItem(202L, 20L, 2L, "活着", "25.00", 1, "25.00"),
                        purchaseItem(101L, 10L, 2L, "活着", "25.00", 2, "50.00")
                ));

        Map<String, Object> history = historyService.getHistory(" tom ");

        assertEquals("tom", history.get("username"));
        Map<String, Object> browse = (Map<String, Object>) history.get("browse");
        assertEquals(3, browse.get("totalCount"));
        assertEquals(2, browse.get("bookCount"));
        List<Map<String, Object>> browseRecords = (List<Map<String, Object>>) browse.get("records");
        assertEquals(3, browseRecords.size());
        assertEquals("三体", browseRecords.get(0).get("bookTitle"));

        Map<String, Object> purchase = (Map<String, Object>) history.get("purchase");
        assertEquals(2, purchase.get("orderCount"));
        assertEquals(5, purchase.get("totalQuantity"));
        assertEquals(new BigDecimal("151.00"), purchase.get("totalAmount"));
        List<Map<String, Object>> purchaseRecords = (List<Map<String, Object>>) purchase.get("records");
        assertEquals(2, purchaseRecords.size());
        assertEquals(20L, purchaseRecords.get(0).get("id"));
        assertEquals(new BigDecimal("101.00"), purchaseRecords.get(0).get("totalAmount"));
        List<Map<String, Object>> firstItems =
                (List<Map<String, Object>>) purchaseRecords.get(0).get("items");
        assertEquals(2, firstItems.size());
        assertEquals("三体", firstItems.get(0).get("bookTitle"));
        assertEquals(2, firstItems.get(0).get("quantity"));
        List<Map<String, Object>> secondItems =
                (List<Map<String, Object>>) purchaseRecords.get(1).get("items");
        assertEquals(1, secondItems.size());
        assertEquals("活着", secondItems.get(0).get("bookTitle"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getHistoryForNewAccountReturnsZeroStatsAndEmptyLists() {
        when(userRepository.findByUsername("lily")).thenReturn(user("lily"));
        when(browseHistoryRepository.findByUsernameOrderByClickTimeDescIdDesc("lily")).thenReturn(List.of());
        when(purchaseHistoryRepository.findByUsernameOrderByPurchaseTimeDescIdDesc("lily")).thenReturn(List.of());

        Map<String, Object> history = historyService.getHistory("lily");

        Map<String, Object> browse = (Map<String, Object>) history.get("browse");
        assertEquals(0, browse.get("totalCount"));
        assertEquals(0, browse.get("bookCount"));
        assertTrue(((List<?>) browse.get("records")).isEmpty());

        Map<String, Object> purchase = (Map<String, Object>) history.get("purchase");
        assertEquals(0, purchase.get("orderCount"));
        assertEquals(0, purchase.get("totalQuantity"));
        assertEquals(new BigDecimal("0.00"), purchase.get("totalAmount"));
        assertTrue(((List<?>) purchase.get("records")).isEmpty());
        verify(purchaseHistoryItemRepository, never())
                .findByPurchaseIdInOrderByPurchaseIdAscIdAsc(anyList());
    }

    @Test
    void getHistoryRejectsMissingAccountWithoutQueryingRecords() {
        when(userRepository.findByUsername("ghost")).thenReturn(null);

        HistoryService.HistoryException error = assertThrows(
                HistoryService.HistoryException.class,
                () -> historyService.getHistory("ghost")
        );

        assertEquals(404, error.getCode());
        assertNotNull(error.getMessage());
        verify(browseHistoryRepository, never()).findByUsernameOrderByClickTimeDescIdDesc(any());
        verify(purchaseHistoryRepository, never()).findByUsernameOrderByPurchaseTimeDescIdDesc(any());
    }

    private User user(String username) {
        User user = new User();
        user.setUsername(username);
        return user;
    }

    private Book book(Long id, String title, String price) {
        Book book = new Book();
        book.setId(id);
        book.setTitle(title);
        book.setAuthor("作者");
        book.setPrice(new BigDecimal(price));
        return book;
    }

    private BrowseHistory browse(Long id, String username, Long bookId, String title, LocalDateTime time) {
        BrowseHistory row = new BrowseHistory();
        row.setId(id);
        row.setUsername(username);
        row.setBookId(bookId);
        row.setBookTitle(title);
        row.setBookAuthor("作者");
        row.setClickTime(time);
        return row;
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

    private PurchaseHistoryItem purchaseItem(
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
}
