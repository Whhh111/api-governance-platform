package com.gov.test.controller;

import com.gov.test.mapper.governance.QueryMapper;
import com.gov.test.common.ApiResponse;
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

    private final QueryMapper mapper;

    public QueryController(QueryMapper mapper) {
        this.mapper = mapper;
    }

    @GetMapping("/services")
    public Map<String, Object> services(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        List<Map<String, Object>> rows = mapper.listServices(status, limit);
        return ApiResponse.ok(page(rows, "service"));
    }

    @GetMapping("/apis")
    public Map<String, Object> apis(
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(mapper.listApis(serviceId, status, limit), "api"));
    }

    @GetMapping("/apis/{id}")
    public Map<String, Object> apiById(@PathVariable Long id) {
        List<Map<String, Object>> rows = mapper.selectApiById(id);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    @GetMapping("/routes")
    public Map<String, Object> routes(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(mapper.selectApiRouteRoutes(limit), "api_route"));
    }

    @GetMapping("/tools")
    public Map<String, Object> tools(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(mapper.selectMcpToolTools(limit), "mcp_tool"));
    }

    @GetMapping("/consumers")
    public Map<String, Object> consumers(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(mapper.selectConsumers(limit), "consumer"));
    }

    @GetMapping("/audit")
    public Map<String, Object> audit(
            @RequestParam(required = false) String chain,
            @RequestParam(defaultValue = "50") int limit) {
        List<Map<String, Object>> rows = mapper.listAudit(chain, limit);
        return ApiResponse.ok(page(rows, "audit_log"));
    }

    /** 聚合统计：一张接口看全库概况，便于压测前后对比 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("services", mapper.countService());
        data.put("managedServices", mapper.countService2());
        data.put("discoveredServices", mapper.countService3());
        data.put("apis", mapper.countApi());
        data.put("publishedApis", mapper.countApi2());
        data.put("routes", mapper.countApiRoute());
        data.put("tools", mapper.countMcpTool());
        data.put("consumers", mapper.countConsumer());
        data.put("auditLogs", mapper.countAuditLog());
        return ApiResponse.ok(data);
    }

    private Map<String, Object> page(List<Map<String, Object>> rows, String table) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("table", table);
        data.put("total", rows.size());
        data.put("rows", rows);
        return data;
    }
}
