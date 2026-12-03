package com.gov.logistics.common;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

public class ApiResponse {
    public static Map<String, Object> ok(Object data) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("code", 0);
        r.put("message", "success");
        r.put("timestamp", LocalDateTime.now().toString());
        r.put("data", data);
        return r;
    }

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
