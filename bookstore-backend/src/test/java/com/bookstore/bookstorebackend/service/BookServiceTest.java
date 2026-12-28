package com.bookstore.bookstorebackend.service;

import com.bookstore.bookstorebackend.entity.Book;
import com.bookstore.bookstorebackend.repository.BookRepository;
import com.bookstore.bookstorebackend.repository.BookSalesSummary;
import com.bookstore.bookstorebackend.repository.CartItemRepository;
import com.bookstore.bookstorebackend.repository.PurchaseHistoryItemRepository;
import com.bookstore.bookstorebackend.repository.ReviewRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private CartItemRepository cartItemRepository;

    @Mock
    private PurchaseHistoryItemRepository purchaseHistoryItemRepository;

    @InjectMocks
    private BookService bookService;

    @Test
    void deleteBookAlsoCleansReviewsAndEveryUsersCart() {
        when(bookRepository.existsById(3L)).thenReturn(true);

        assertTrue(bookService.deleteBook(3L));

        InOrder order = inOrder(reviewRepository, cartItemRepository, bookRepository);
        order.verify(reviewRepository).deleteByBookId(3L);
        order.verify(cartItemRepository).deleteByBookId(3L);
        order.verify(bookRepository).deleteById(3L);
    }

    @Test
    void deleteMissingBookDoesNotTouchRelatedData() {
        when(bookRepository.existsById(404L)).thenReturn(false);

        org.junit.jupiter.api.Assertions.assertFalse(bookService.deleteBook(404L));

        org.mockito.Mockito.verifyNoInteractions(reviewRepository, cartItemRepository);
        org.mockito.Mockito.verify(bookRepository, never()).deleteById(404L);
    }

    @Test
    void restockChangesRemainingQuantityAndReturnsUpdatedBook() {
        Book existing = new Book();
        existing.setId(1L);
        existing.setTitle("三体");
        existing.setStock(3);
        when(bookRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(bookRepository.save(existing)).thenReturn(existing);

        Book updated = bookService.restockBook(1L, 35);

        assertNotNull(updated);
        assertEquals(35, updated.getStock());
        assertNotNull(updated.getUpdateTime());
        verify(bookRepository).save(existing);
    }

    @Test
    void restockReturnsNullWhenBookDoesNotExist() {
        when(bookRepository.findById(404L)).thenReturn(Optional.empty());

        assertNull(bookService.restockBook(404L, 10));
        verify(bookRepository, never()).save(any());
    }

    @Test
    void createBookUsesDefaultStockWhenAdminLeavesItEmpty() {
        Book incoming = new Book();
        incoming.setTitle("新书");
        incoming.setAuthor("作者");
        when(bookRepository.count()).thenReturn(0L);
        when(bookRepository.save(any(Book.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Book saved = bookService.createBook(incoming);

        assertEquals(BookService.DEFAULT_STOCK, saved.getStock());
        assertNotNull(saved.getCreateTime());
    }

    @Test
    void hotBooksRankBySoldQuantityAndOnlyKeepTopThree() {
        Book first = book(1L, "低销量但被手动标为热门");
        first.setHot(true);
        Book second = book(2L, "销量第一");
        Book third = book(3L, "销量第三");
        Book fourth = book(4L, "销量第二");
        Book fifth = book(5L, "没有售出");
        when(bookRepository.findAllByOrderByIdAsc())
                .thenReturn(new ArrayList<>(List.of(first, second, third, fourth, fifth)));
        when(purchaseHistoryItemRepository.summarizeSoldQuantities()).thenReturn(List.of(
                sales(1L, 2L),
                sales(2L, 10L),
                sales(3L, 5L),
                sales(4L, 10L)
        ));

        List<Book> hotBooks = bookService.listBooks("hot");

        // 销量越高越靠前；相同销量按编号升序；只返回三本，手动热门标记不再决定榜单
        assertEquals(List.of(2L, 4L, 3L), hotBooks.stream().map(Book::getId).toList());
        assertEquals(List.of(10, 10, 5), hotBooks.stream().map(Book::getSoldQuantity).toList());
    }

    @Test
    void hotBooksRefreshImmediatelyAfterNewSalesAreRecorded() {
        Book first = book(1L, "后来居上的书");
        Book second = book(2L, "原本销量领先的书");
        when(bookRepository.findAllByOrderByIdAsc())
                .thenReturn(new ArrayList<>(List.of(first, second)));
        when(purchaseHistoryItemRepository.summarizeSoldQuantities())
                .thenReturn(List.of(sales(1L, 8L), sales(2L, 6L)));

        List<Book> hotBooks = bookService.listHotBooks();

        assertEquals(List.of(1L, 2L), hotBooks.stream().map(Book::getId).toList());
        assertEquals(8, hotBooks.get(0).getSoldQuantity());
        assertEquals(6, hotBooks.get(1).getSoldQuantity());
    }

    @Test
    void allBooksIncludeSoldQuantityIncludingZeroForUnsoldBooks() {
        Book sold = book(1L, "已售书");
        Book unsold = book(2L, "未售书");
        when(bookRepository.findAllByOrderByIdAsc()).thenReturn(List.of(sold, unsold));
        when(purchaseHistoryItemRepository.summarizeSoldQuantities())
                .thenReturn(List.of(sales(1L, 7L)));

        List<Book> books = bookService.listBooks("all");

        assertEquals(7, books.get(0).getSoldQuantity());
        assertEquals(0, books.get(1).getSoldQuantity());
    }

    @Test
    void getBookIncludesAccumulatedSalesCount() {
        Book book = book(3L, "三体");
        when(bookRepository.findById(3L)).thenReturn(Optional.of(book));
        when(purchaseHistoryItemRepository.sumSoldQuantityByBookId(3L)).thenReturn(12L);

        Book found = bookService.getBook(3L);

        assertNotNull(found);
        assertEquals(12, found.getSoldQuantity());
    }

    private Book book(Long id, String title) {
        Book book = new Book();
        book.setId(id);
        book.setTitle(title);
        return book;
    }

    private BookSalesSummary sales(Long bookId, Long soldQuantity) {
        return new BookSalesSummary() {
            @Override
            public Long getBookId() {
                return bookId;
            }

            @Override
            public Long getSoldQuantity() {
                return soldQuantity;
            }
        };
    }
}
