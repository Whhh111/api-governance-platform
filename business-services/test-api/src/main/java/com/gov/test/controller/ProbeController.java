package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 网关联调用探针接口：健康检查、回显、延迟、错误模拟。
 * 用于验证 APISIX 路由转发、超时、重试、熔断与健康检查。
 */
@RestController
@RequestMapping("/probe")
public class ProbeController {

    /** 健康检查：网关主动探活用，永远返回 200 */
    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("service", "test-api");
        data.put("time", LocalDateTime.now().toString());
        return ApiResponse.ok(data);
    }

    /** 回显请求信息：验证网关注入的 Header 与身份透传 */
    @GetMapping("/echo")
    public Map<String, Object> echo(HttpServletRequest request) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("method", request.getMethod());
        data.put("uri", request.getRequestURI());
        data.put("query", request.getQueryString());
        data.put("clientIp", request.getRemoteAddr());
        Map<String, String> headers = new LinkedHashMap<>();
        request.getHeaderNames().asIterator().forEachRemaining(h -> headers.put(h, request.getHeader(h)));
        data.put("headers", headers);
        return ApiResponse.ok(data);
    }

    /** POST 回显：验证请求体转发 */
    @PostMapping("/echo")
    public Map<String, Object> echoPost(@RequestBody(required = false) Object body, HttpServletRequest request) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("method", request.getMethod());
        data.put("uri", request.getRequestURI());
        data.put("body", body);
        return ApiResponse.ok(data);
    }

    /** 延迟模拟：ms 参数指定延迟毫秒，用于测试网关超时与熔断 */
    @GetMapping("/delay")
    public Map<String, Object> delay(@RequestParam(defaultValue = "1000") int ms) throws InterruptedException {
        Thread.sleep(Math.max(0, Math.min(ms, 30000)));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("delayedMs", ms);
        data.put("time", LocalDateTime.now().toString());
        return ApiResponse.ok(data);
    }

    /** 错误模拟：按指定状态码返回，用于测试错误率统计与被动熔断 */
    @GetMapping("/error")
    public ResponseEntity<Map<String, Object>> error(@RequestParam(defaultValue = "500") int code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", "模拟错误，用于网关错误率测试");
        body.put("traceId", UUID.randomUUID().toString());
        return ResponseEntity.status(HttpStatus.valueOf(code >= 100 && code <= 599 ? code : 500)).body(body);
    }

    /** 随机错误：errorRate 为错误概率(0-100)，用于持续制造失败样本 */
    @GetMapping("/flaky")
    public ResponseEntity<Map<String, Object>> flaky(@RequestParam(defaultValue = "30") int errorRate) {
        int rate = Math.max(0, Math.min(errorRate, 100));
        boolean fail = Math.random() * 100 < rate;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("failed", fail);
        body.put("errorRate", rate);
        body.put("traceId", UUID.randomUUID().toString());
        return fail
                ? ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body)
                : ResponseEntity.ok(ApiResponse.ok(body));
    }
}
