package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 演示查询入口，查询语句由调用方提供。 */
@RestController
@RequestMapping("/query")
public class CustomQueryController {

    private final JdbcTemplate rawQuery;

    public CustomQueryController(@Qualifier("governanceJdbc") JdbcTemplate rawQuery) {
        this.rawQuery = rawQuery;
    }

    @GetMapping("/sql")
    public Map<String, Object> sql(@RequestParam String q) {
        String sql = q.trim();
        if (!sql.toLowerCase(Locale.ROOT).startsWith("select")) {
            return ApiResponse.ok("仅允许 SELECT 查询", List.of("拒绝：只允许 SELECT 语句"));
        }
        List<Map<String, Object>> rows = rawQuery.queryForList(sql);
        return ApiResponse.ok(Map.of("table", "custom", "total", rows.size(), "rows", rows));
    }
}
