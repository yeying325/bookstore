package com.bookstore.bookstorebackend.controller;

import com.bookstore.bookstorebackend.service.CartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 购物车接口：普通用户与管理员共用，按 username 找到各自的购物车。
 *
 * GET    /api/cart?username=tom                  查看购物车
 * POST   /api/cart/items                         加入购物车（已存在则累加数量）
 * PUT    /api/cart/items/{bookId}                修改数量
 * DELETE /api/cart/items/{bookId}?username=tom   移除一本书
 * POST   /api/cart/checkout                      结算所选书籍并从购物车移除
 * DELETE /api/cart?username=tom                  清空购物车
 *
 * 写操作完成后都会返回最新的购物车快照，前端一次请求即可刷新列表和总价。
 */
@RestController
@RequestMapping("/api/cart")
public class
CartController {

    @Autowired
    private CartService cartService;

    @GetMapping
    public Map<String, Object> getCart(@RequestParam(required = false) String username) {
        return execute(() -> cartService.getCart(username), "获取成功");
    }

    @PostMapping("/items")
    public Map<String, Object> addItem(@RequestBody(required = false) Map<String, Object> body) {
        return execute(() -> {
            Map<String, Object> data = body == null ? Map.of() : body;
            Long bookId = parseLong(data.get("bookId"), "书籍编号不正确");
            Integer quantity = parseInteger(data.get("quantity"), 1, "加入数量不正确");
            return cartService.addItem(asText(data.get("username")), bookId, quantity);
        }, "已加入购物车");
    }

    @PutMapping("/items/{bookId}")
    public Map<String, Object> updateQuantity(
            @PathVariable Long bookId,
            @RequestBody(required = false) Map<String, Object> body) {
        return execute(() -> {
            Map<String, Object> data = body == null ? Map.of() : body;
            Integer quantity = parseInteger(data.get("quantity"), null, "数量不正确");
            return cartService.updateQuantity(asText(data.get("username")), bookId, quantity);
        }, "数量已更新");
    }

    @DeleteMapping("/items/{bookId}")
    public Map<String, Object> removeItem(
            @PathVariable Long bookId,
            @RequestParam(required = false) String username) {
        return execute(() -> cartService.removeItem(username, bookId), "已从购物车移除");
    }

    /**
     * 结算所选书籍，请求体：
     * { "username": "tom", "bookIds": [1, 3] }
     */
    @PostMapping("/checkout")
    public Map<String, Object> checkout(@RequestBody(required = false) Map<String, Object> body) {
        return execute(() -> {
            Map<String, Object> data = body == null ? Map.of() : body;
            Object rawBookIds = data.get("bookIds");
            if (!(rawBookIds instanceof List<?> rawIds) || rawIds.isEmpty()) {
                throw new CartService.CartException(400, "请先选择要结算的书籍");
            }
            List<Long> bookIds = new ArrayList<>();
            for (Object rawId : rawIds) {
                bookIds.add(parseLong(rawId, "所选书籍编号不正确"));
            }
            return cartService.checkout(asText(data.get("username")), bookIds);
        }, "结算成功");
    }

    @DeleteMapping
    public Map<String, Object> clearCart(@RequestParam(required = false) String username) {
        return execute(() -> cartService.clearCart(username), "购物车已清空");
    }

    /* ==================== 参数解析与统一返回 ==================== */

    @FunctionalInterface
    private interface CartAction {
        Map<String, Object> run();
    }

    private Map<String, Object> execute(CartAction action, String successMessage) {
        try {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("code", 200);
            result.put("message", successMessage);
            result.put("data", action.run());
            return result;
        } catch (CartService.CartException e) {
            return error(e.getCode(), e.getMessage());
        } catch (NumberFormatException e) {
            return error(400, "请求参数格式不正确");
        }
    }

    private Long parseLong(Object value, String errorMessage) {
        if (value == null) {
            throw new CartService.CartException(400, errorMessage);
        }
        try {
            return new BigDecimal(value.toString().trim()).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new CartService.CartException(400, errorMessage);
        }
    }

    private Integer parseInteger(Object value, Integer defaultValue, String errorMessage) {
        if (value == null || value.toString().isBlank()) {
            if (defaultValue == null) {
                throw new CartService.CartException(400, errorMessage);
            }
            return defaultValue;
        }
        try {
            return new BigDecimal(value.toString().trim()).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new CartService.CartException(400, errorMessage);
        }
    }

    private String asText(Object value) {
        return value == null ? null : value.toString();
    }

    private Map<String, Object> error(int code, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", code);
        result.put("message", message);
        return result;
    }
}
