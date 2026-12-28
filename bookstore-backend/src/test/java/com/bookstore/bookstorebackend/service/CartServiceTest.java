package com.bookstore.bookstorebackend.service;

import com.bookstore.bookstorebackend.entity.Book;
import com.bookstore.bookstorebackend.entity.CartItem;
import com.bookstore.bookstorebackend.entity.User;
import com.bookstore.bookstorebackend.repository.BookRepository;
import com.bookstore.bookstorebackend.repository.CartItemRepository;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private HistoryService historyService;

    @InjectMocks
    private CartService cartService;

    @Test
    void addItemCreatesNewRowAndReturnsCalculatedCart() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, "三体", "38.00")));
        when(cartItemRepository.findByUsernameAndBookId("tom", 1L)).thenReturn(null);

        AtomicReference<CartItem> saved = new AtomicReference<>();
        when(cartItemRepository.save(any(CartItem.class))).thenAnswer(invocation -> {
            CartItem item = invocation.getArgument(0);
            item.setId(10L);
            saved.set(item);
            return item;
        });
        when(cartItemRepository.findByUsernameOrderByIdAsc("tom"))
                .thenAnswer(invocation -> List.of(saved.get()));
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(book(1L, "三体", "38.00")));

        Map<String, Object> cart = cartService.addItem("  tom  ", 1L, 2);

        assertEquals(1, cart.get("itemCount"));
        assertEquals(2, cart.get("totalQuantity"));
        assertEquals(new BigDecimal("76.00"), cart.get("totalAmount"));
        assertEquals("tom", saved.get().getUsername());
        assertEquals(1L, saved.get().getBookId());
        assertEquals(2, saved.get().getQuantity());
        assertNotNull(saved.get().getCreateTime());
        assertNotNull(saved.get().getUpdateTime());

        List<?> rows = (List<?>) cart.get("items");
        Map<?, ?> row = (Map<?, ?>) rows.get(0);
        assertEquals(new BigDecimal("76.00"), row.get("subtotal"));
        assertEquals("三体", ((Book) row.get("book")).getTitle());
    }

    @Test
    void addItemIncrementsExistingQuantity() {
        when(userRepository.findByUsername("lily")).thenReturn(user("lily"));
        when(bookRepository.findById(2L)).thenReturn(Optional.of(book(2L, "活着", "25.00")));
        CartItem existing = cartItem(5L, "lily", 2L, 2);
        when(cartItemRepository.findByUsernameAndBookId("lily", 2L)).thenReturn(existing);
        when(cartItemRepository.save(existing)).thenReturn(existing);
        when(cartItemRepository.findByUsernameOrderByIdAsc("lily")).thenReturn(List.of(existing));
        when(bookRepository.findAllById(List.of(2L))).thenReturn(List.of(book(2L, "活着", "25.00")));

        Map<String, Object> cart = cartService.addItem("lily", 2L, 3);

        assertEquals(5, existing.getQuantity());
        assertEquals(5, cart.get("totalQuantity"));
        assertEquals(new BigDecimal("125.00"), cart.get("totalAmount"));
    }

    @Test
    void addItemRejectsQuantityAboveLimitWithoutSaving() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, "三体", "38.00")));
        CartItem existing = cartItem(1L, "tom", 1L, CartService.MAX_QUANTITY_PER_BOOK);
        when(cartItemRepository.findByUsernameAndBookId("tom", 1L)).thenReturn(existing);

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.addItem("tom", 1L, 1)
        );

        assertEquals(400, error.getCode());
        assertTrue(error.getMessage().contains("99"));
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void cartTotalsIncludeAllValidBooksAndIgnoreMissingBooks() {
        when(userRepository.findByUsername("jerry")).thenReturn(user("jerry"));
        List<CartItem> items = List.of(
                cartItem(1L, "jerry", 1L, 2),
                cartItem(2L, "jerry", 2L, 3),
                cartItem(3L, "jerry", 99L, 1)
        );
        when(cartItemRepository.findByUsernameOrderByIdAsc("jerry")).thenReturn(items);
        when(bookRepository.findAllById(List.of(1L, 2L, 99L))).thenReturn(List.of(
                book(1L, "三体", "38.00"),
                book(2L, "活着", "25.00")
        ));

        Map<String, Object> cart = cartService.getCart("jerry");

        assertEquals(2, cart.get("itemCount"));
        assertEquals(5, cart.get("totalQuantity"));
        assertEquals(new BigDecimal("151.00"), cart.get("totalAmount"));
    }

    @Test
    void updateQuantityRejectsOutOfRangeValues() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        when(bookRepository.findById(1L)).thenReturn(Optional.of(book(1L, "三体", "38.00")));

        for (Integer invalid : new Integer[]{0, -1, 100, null}) {
            CartService.CartException error = assertThrows(
                    CartService.CartException.class,
                    () -> cartService.updateQuantity("tom", 1L, invalid)
            );
            assertEquals(400, error.getCode());
        }

        verify(cartItemRepository, never()).findByUsernameAndBookId(any(), any());
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void clearCartOnlyDeletesCurrentUsersRows() {
        when(userRepository.findByUsername("bob")).thenReturn(user("bob"));
        when(cartItemRepository.findByUsernameOrderByIdAsc("bob")).thenReturn(List.of());

        Map<String, Object> cart = cartService.clearCart("bob");

        verify(cartItemRepository).deleteByUsername("bob");
        verify(cartItemRepository, never()).deleteByUsername("tom");
        assertEquals(0, cart.get("totalQuantity"));
        assertEquals(new BigDecimal("0.00"), cart.get("totalAmount"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkoutSelectedItemsCalculatesAmountAndRemovesOnlyThoseItems() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        CartItem threeBody = cartItem(1L, "tom", 1L, 2);
        CartItem alive = cartItem(2L, "tom", 2L, 3);
        when(cartItemRepository.findByUsernameOrderByIdAsc("tom"))
                .thenReturn(List.of(threeBody, alive));
        when(bookRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                book(1L, "三体", "38.00"),
                book(2L, "活着", "25.00")
        ));
        when(bookRepository.deductStock(eq(1L), eq(2), any(LocalDateTime.class))).thenReturn(1);

        Map<String, Object> result = cartService.checkout("tom", List.of(1L));

        verify(cartItemRepository).deleteAll(List.of(threeBody));
        verify(bookRepository).deductStock(eq(1L), eq(2), any(LocalDateTime.class));
        Map<?, ?> checkout = (Map<?, ?>) result.get("checkout");
        assertEquals(1, checkout.get("itemCount"));
        assertEquals(2, checkout.get("totalQuantity"));
        assertEquals(new BigDecimal("76.00"), checkout.get("totalAmount"));

        Map<?, ?> remainingCart = (Map<?, ?>) result.get("cart");
        assertEquals(1, remainingCart.get("itemCount"));
        assertEquals(3, remainingCart.get("totalQuantity"));
        assertEquals(new BigDecimal("75.00"), remainingCart.get("totalAmount"));
        List<?> remainingRows = (List<?>) remainingCart.get("items");
        Map<?, ?> remainingRow = (Map<?, ?>) remainingRows.get(0);
        assertEquals(2L, remainingRow.get("bookId"));
        assertEquals(3, remainingRow.get("quantity"));

        // 购买记录必须使用后端结算出的真实数量、金额和书籍快照
        ArgumentCaptor<List<HistoryService.PurchaseLine>> linesCaptor =
                ArgumentCaptor.forClass((Class) List.class);
        verify(historyService).recordPurchase(
                eq("tom"),
                linesCaptor.capture(),
                eq(2),
                eq(new BigDecimal("76.00")),
                any(LocalDateTime.class)
        );
        List<HistoryService.PurchaseLine> recordedLines = linesCaptor.getValue();
        assertEquals(1, recordedLines.size());
        assertEquals(1L, recordedLines.get(0).bookId());
        assertEquals("三体", recordedLines.get(0).bookTitle());
        assertEquals(new BigDecimal("38.00"), recordedLines.get(0).unitPrice());
        assertEquals(2, recordedLines.get(0).quantity());
        assertEquals(new BigDecimal("76.00"), recordedLines.get(0).subtotal());
    }

    @Test
    void checkoutAllItemsReturnsEmptyCart() {
        when(userRepository.findByUsername("lily")).thenReturn(user("lily"));
        CartItem first = cartItem(1L, "lily", 1L, 1);
        CartItem second = cartItem(2L, "lily", 2L, 2);
        when(cartItemRepository.findByUsernameOrderByIdAsc("lily"))
                .thenReturn(List.of(first, second));
        when(bookRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(
                book(1L, "三体", "38.00"),
                book(2L, "活着", "25.00")
        ));
        when(bookRepository.deductStock(eq(1L), eq(1), any(LocalDateTime.class))).thenReturn(1);
        when(bookRepository.deductStock(eq(2L), eq(2), any(LocalDateTime.class))).thenReturn(1);

        Map<String, Object> result = cartService.checkout("lily", List.of(1L, 2L, 1L));

        verify(cartItemRepository).deleteAll(List.of(first, second));
        verify(bookRepository).deductStock(eq(1L), eq(1), any(LocalDateTime.class));
        verify(bookRepository).deductStock(eq(2L), eq(2), any(LocalDateTime.class));
        Map<?, ?> checkout = (Map<?, ?>) result.get("checkout");
        assertEquals(2, checkout.get("itemCount"));
        assertEquals(3, checkout.get("totalQuantity"));
        assertEquals(new BigDecimal("88.00"), checkout.get("totalAmount"));

        Map<?, ?> remainingCart = (Map<?, ?>) result.get("cart");
        assertEquals(0, remainingCart.get("itemCount"));
        assertEquals(0, remainingCart.get("totalQuantity"));
        assertEquals(new BigDecimal("0.00"), remainingCart.get("totalAmount"));
    }

    @Test
    void checkoutRejectsEmptyOrStaleSelectionWithoutDeletingAnything() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));

        CartService.CartException emptyError = assertThrows(
                CartService.CartException.class,
                () -> cartService.checkout("tom", List.of())
        );
        assertEquals(400, emptyError.getCode());

        CartItem onlyItem = cartItem(1L, "tom", 1L, 1);
        when(cartItemRepository.findByUsernameOrderByIdAsc("tom")).thenReturn(List.of(onlyItem));

        CartService.CartException staleError = assertThrows(
                CartService.CartException.class,
                () -> cartService.checkout("tom", List.of(1L, 99L))
        );
        assertEquals(404, staleError.getCode());

        verify(cartItemRepository, never()).deleteAll(anyList());
        verify(historyService, never()).recordPurchase(any(), anyList(), anyInt(), any(), any());
    }

    @Test
    void addItemCannotExceedRemainingStock() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        Book limited = book(1L, "三体", "38.00");
        limited.setStock(2);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(limited));
        when(cartItemRepository.findByUsernameAndBookId("tom", 1L))
                .thenReturn(cartItem(1L, "tom", 1L, 1));

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.addItem("tom", 1L, 2)
        );

        assertEquals(409, error.getCode());
        assertTrue(error.getMessage().contains("仅剩 2 本"));
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void soldOutBookCannotBeAddedToCart() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        Book soldOut = book(1L, "三体", "38.00");
        soldOut.setStock(0);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(soldOut));

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.addItem("tom", 1L, 1)
        );

        assertEquals(409, error.getCode());
        assertTrue(error.getMessage().contains("已告罄"));
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void updateQuantityCannotExceedRemainingStock() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        Book limited = book(1L, "三体", "38.00");
        limited.setStock(2);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(limited));

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.updateQuantity("tom", 1L, 3)
        );

        assertEquals(409, error.getCode());
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void checkoutRejectsInsufficientStockBeforeDeductingAnyInventory() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        CartItem threeBody = cartItem(1L, "tom", 1L, 3);
        when(cartItemRepository.findByUsernameOrderByIdAsc("tom")).thenReturn(List.of(threeBody));
        Book limited = book(1L, "三体", "38.00");
        limited.setStock(2);
        when(bookRepository.findAllById(List.of(1L))).thenReturn(List.of(limited));

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.checkout("tom", List.of(1L))
        );

        assertEquals(409, error.getCode());
        assertTrue(error.getMessage().contains("仅剩 2 本"));
        verify(bookRepository, never()).deductStock(anyLong(), anyInt(), any(LocalDateTime.class));
        verify(cartItemRepository, never()).deleteAll(anyList());
        verify(historyService, never()).recordPurchase(any(), anyList(), anyInt(), any(), any());
    }

    @Test
    void checkoutStopsWhenAtomicDeductionLosesConcurrencyRace() {
        when(userRepository.findByUsername("tom")).thenReturn(user("tom"));
        CartItem threeBody = cartItem(1L, "tom", 1L, 2);
        when(cartItemRepository.findByUsernameOrderByIdAsc("tom")).thenReturn(List.of(threeBody));
        when(bookRepository.findAllById(List.of(1L)))
                .thenReturn(List.of(book(1L, "三体", "38.00")));
        when(bookRepository.deductStock(eq(1L), eq(2), any(LocalDateTime.class))).thenReturn(0);

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.checkout("tom", List.of(1L))
        );

        assertEquals(409, error.getCode());
        verify(historyService, never()).recordPurchase(any(), anyList(), anyInt(), any(), any());
        verify(cartItemRepository, never()).deleteAll(anyList());
    }

    @Test
    void unknownUserCannotReadOrChangeCart() {
        when(userRepository.findByUsername("ghost")).thenReturn(null);

        CartService.CartException error = assertThrows(
                CartService.CartException.class,
                () -> cartService.getCart("ghost")
        );

        assertEquals(404, error.getCode());
        verify(cartItemRepository, never()).findByUsernameOrderByIdAsc(any());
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
        book.setPrice(new BigDecimal(price));
        book.setStock(20);
        return book;
    }

    private CartItem cartItem(Long id, String username, Long bookId, int quantity) {
        CartItem item = new CartItem();
        item.setId(id);
        item.setUsername(username);
        item.setBookId(bookId);
        item.setQuantity(quantity);
        item.setCreateTime(LocalDateTime.now());
        item.setUpdateTime(LocalDateTime.now());
        return item;
    }
}
