package com.gov.commerce.common;

import java.util.Map;

public class ApiResponse {
    private final boolean success;
    private final String message;
    private final Object data;

    private ApiResponse(boolean success, String message, Object data) {
        this.success = success;
        this.message = message;
        this.data = data;
    }

    public static ApiResponse ok(Object data) {
        return new ApiResponse(true, "ok", data);
    }

    public static ApiResponse ok() {
        return new ApiResponse(true, "ok", null);
    }

    public static ApiResponse fail(String message) {
        return new ApiResponse(false, message, null);
    }

    public static ApiResponse fail(String message, Object data) {
        return new ApiResponse(false, message, data);
    }

    public boolean isSuccess() { return success; }
    public String getMessage() { return message; }
    public Object getData() { return data; }

    /** 业务异常：带错误码，便于前端区分「库存不足/价格变动/系统繁忙」 */
    public static class BizException extends RuntimeException {
        public final String code;
        public BizException(String code, String message) { super(message); this.code = code; }
        public Map<String, Object> toMap() { return Map.of("code", code, "message", getMessage()); }
    }
}
