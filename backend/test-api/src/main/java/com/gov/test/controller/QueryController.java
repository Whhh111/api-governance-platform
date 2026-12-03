package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据查询接口：直接读取治理库，用于验证数据库连通性与联调。
 */
@RestController
@RequestMapping("/query")
public class QueryController {

    private final JdbcTemplate jdbc;

    public QueryController(@Qualifier("governanceJdbc") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/services")
    public Map<String, Object> services(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        String sql = status == null || status.isBlank()
                ? "SELECT id, name, display_name, owner_team, source, status, registry_type FROM service ORDER BY id LIMIT ?"
                : "SELECT id, name, display_name, owner_team, source, status, registry_type FROM service WHERE status = ? ORDER BY id LIMIT ?";
        List<Map<String, Object>> rows = status == null || status.isBlank()
                ? jdbc.queryForList(sql, limit)
                : jdbc.queryForList(sql, status, limit);
        return ApiResponse.ok(page(rows, "service"));
    }

    @GetMapping("/apis")
    public Map<String, Object> apis(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT a.id, a.service_id, a.method, a.path, a.name, a.version, a.status, s.name AS service_name ");
        sql.append("FROM api a LEFT JOIN service s ON a.service_id = s.id WHERE 1=1 ");
        Object[] args;
        if (serviceId != null && status != null && !status.isBlank()) {
            sql.append("AND a.service_id = ? AND a.status = ? ");
            args = new Object[]{serviceId, status, limit};
        } else if (serviceId != null) {
            sql.append("AND a.service_id = ? ");
            args = new Object[]{serviceId, limit};
        } else if (status != null && !status.isBlank()) {
            sql.append("AND a.status = ? ");
            args = new Object[]{status, limit};
        } else {
            args = new Object[]{limit};
        }
        sql.append("ORDER BY a.id LIMIT ?");
        return ApiResponse.ok(page(jdbc.queryForList(sql.toString(), args), "api"));
    }

    @GetMapping("/apis/{id}")
    public Map<String, Object> apiById(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT * FROM api WHERE id = ?", id);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    @GetMapping("/routes")
    public Map<String, Object> routes(@RequestParam(defaultValue = "50") int limit) {
        String sql = "SELECT r.id, r.api_id, r.gateway_route_id, r.env, r.uri, r.weight, r.is_primary, r.status, a.name AS api_name "
                + "FROM api_route r LEFT JOIN api a ON r.api_id = a.id ORDER BY r.id LIMIT ?";
        return ApiResponse.ok(page(jdbc.queryForList(sql, limit), "api_route"));
    }

    @GetMapping("/tools")
    public Map<String, Object> tools(@RequestParam(defaultValue = "50") int limit) {
        String sql = "SELECT t.id, t.api_id, t.tool_name, t.tool_description, t.mode, t.version, t.enabled, a.name AS api_name "
                + "FROM mcp_tool t LEFT JOIN api a ON t.api_id = a.id ORDER BY t.id LIMIT ?";
        return ApiResponse.ok(page(jdbc.queryForList(sql, limit), "mcp_tool"));
    }

    @GetMapping("/consumers")
    public Map<String, Object> consumers(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(jdbc.queryForList(
                "SELECT id, name, display_name, type, status, owner_team FROM consumer ORDER BY id LIMIT ?", limit), "consumer"));
    }

    @GetMapping("/audit")
    public Map<String, Object> audit(
            @RequestParam(required = false) String chain,
            @RequestParam(defaultValue = "50") int limit) {
        String sql = chain == null || chain.isBlank()
                ? "SELECT id, trace_id, chain, consumer_name, tool_name, method, path, status_code, duration_ms, created_at FROM audit_log ORDER BY id DESC LIMIT ?"
                : "SELECT id, trace_id, chain, consumer_name, tool_name, method, path, status_code, duration_ms, created_at FROM audit_log WHERE chain = ? ORDER BY id DESC LIMIT ?";
        List<Map<String, Object>> rows = chain == null || chain.isBlank()
                ? jdbc.queryForList(sql, limit)
                : jdbc.queryForList(sql, chain, limit);
        return ApiResponse.ok(page(rows, "audit_log"));
    }

    /** 聚合统计：一张接口看全库概况，便于压测前后对比 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("services", jdbc.queryForObject("SELECT COUNT(*) FROM service", Long.class));
        data.put("managedServices", jdbc.queryForObject("SELECT COUNT(*) FROM service WHERE status='managed'", Long.class));
        data.put("discoveredServices", jdbc.queryForObject("SELECT COUNT(*) FROM service WHERE status='discovered'", Long.class));
        data.put("apis", jdbc.queryForObject("SELECT COUNT(*) FROM api", Long.class));
        data.put("publishedApis", jdbc.queryForObject("SELECT COUNT(*) FROM api WHERE status='published'", Long.class));
        data.put("routes", jdbc.queryForObject("SELECT COUNT(*) FROM api_route", Long.class));
        data.put("tools", jdbc.queryForObject("SELECT COUNT(*) FROM mcp_tool", Long.class));
        data.put("consumers", jdbc.queryForObject("SELECT COUNT(*) FROM consumer", Long.class));
        data.put("auditLogs", jdbc.queryForObject("SELECT COUNT(*) FROM audit_log", Long.class));
        return ApiResponse.ok(data);
    }

    /** 自定义 SQL 查询：仅允许 SELECT，用于灵活验证（演示环境） */
    @GetMapping("/sql")
    public Map<String, Object> sql(@RequestParam String q) {
        String sql = q.trim();
        if (!sql.toLowerCase().startsWith("select")) {
            return ApiResponse.ok("仅允许 SELECT 查询", List.of("拒绝：只允许 SELECT 语句"));
        }
        List<Map<String, Object>> rows = jdbc.queryForList(sql);
        return ApiResponse.ok(page(rows, "custom"));
    }

    private Map<String, Object> page(List<Map<String, Object>> rows, String table) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("table", table);
        data.put("total", rows.size());
        data.put("rows", rows);
        return data;
    }
}
