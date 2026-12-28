package com.bookstore.bookstorebackend.controller;

import com.bookstore.bookstorebackend.service.StatisticsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 管理员数据统计接口。
 *
 * GET /api/admin/statistics
 * 返回全部账号的成交概览、标签售卖占比和购买明细。
 * 路径位于 /api/admin/** 下，必须先通过 AdminTokenInterceptor 的管理员令牌校验。
 */
@RestController
@RequestMapping("/api/admin/statistics")
public class AdminStatisticsController {

    @Autowired
    private StatisticsService statisticsService;

    @GetMapping
    public Map<String, Object> getStatistics() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", 200);
        result.put("message", "获取成功");
        result.put("data", statisticsService.getStatistics());
        return result;
    }
}
