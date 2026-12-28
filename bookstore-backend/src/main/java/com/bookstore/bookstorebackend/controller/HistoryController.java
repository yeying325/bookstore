package com.bookstore.bookstorebackend.controller;

import com.bookstore.bookstorebackend.service.HistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 历史记录接口：普通用户与管理员共用，按 username 隔离各自的数据。
 *
 * GET  /api/history?username=tom  查看浏览记录、购买记录以及两类各自的统计
 * POST /api/history/browse        进入书籍详情页后记录一次点击
 *
 * 购买记录不需要前端上报：购物车结算成功时由后端在同一事务中自动写入，
 * 金额和数量全部来自后端结算结果。
 */
@RestController
@RequestMapping("/api/history")
public class HistoryController {

    @Autowired
    private HistoryService historyService;

    @GetMapping
    public Map<String, Object> getHistory(@RequestParam(required = false) String username) {
        return execute(() -> historyService.getHistory(username), "获取成功");
    }

    /** 请求体：{ "username": "tom", "bookId": 3 } */
    @PostMapping("/browse")
    public Map<String, Object> recordBrowse(@RequestBody(required = false) Map<String, Object> body) {
        return execute(() -> {
            Map<String, Object> data = body == null ? Map.of() : body;
            Object rawBookId = data.get("bookId");
            Long bookId;
            try {
                bookId = rawBookId == null
                        ? null
                        : new BigDecimal(rawBookId.toString().trim()).longValueExact();
            } catch (ArithmeticException | NumberFormatException e) {
                throw new HistoryService.HistoryException(400, "书籍编号不正确");
            }
            return historyService.recordBrowse(asText(data.get("username")), bookId);
        }, "已记录");
    }

    @FunctionalInterface
    private interface HistoryAction {
        Object run();
    }

    private Map<String, Object> execute(HistoryAction action, String successMessage) {
        try {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("code", 200);
            result.put("message", successMessage);
            result.put("data", action.run());
            return result;
        } catch (HistoryService.HistoryException e) {
            return error(e.getCode(), e.getMessage());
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
