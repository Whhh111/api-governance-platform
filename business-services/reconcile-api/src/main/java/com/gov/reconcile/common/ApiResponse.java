package com.gov.reconcile.common;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** 统一响应封装 */
public class ApiResponse {

    public static Map<String, Object> ok(String message) { return ok(message, null); }

    public static Map<String, Object> ok(String message, Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 0);
        r.put("message", message);
        r.put("timestamp", LocalDateTime.now().toString());
        r.put("data", data);
        return r;
    }

    public static Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 1);
        r.put("message", message);
        r.put("timestamp", LocalDateTime.now().toString());
        r.put("data", null);
        return r;
    }
}
