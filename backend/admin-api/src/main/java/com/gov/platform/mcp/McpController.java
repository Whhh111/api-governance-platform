package com.gov.platform.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
class McpController {
    private static final String PROTOCOL_VERSION = "2025-11-25";
    private static final Set<String> SUPPORTED_VERSIONS = Set.of(PROTOCOL_VERSION, "2025-03-26", "2025-06-18");

    private final BuyerTools tools;
    private final Set<String> allowedOrigins;

    McpController(BuyerTools tools, @Value("${app.mcp.allowed-origins:}") String allowedOrigins) {
        this.tools = tools;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(",")).map(String::strip).collect(Collectors.toSet());
    }

    @PostMapping(path = "/mcp", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> handle(@RequestBody JsonNode request,
                             @RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin,
                             @RequestHeader(value = "MCP-Protocol-Version", required = false) String version,
                             @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (!originAllowed(origin)) {
            return ResponseEntity.status(403).build();
        }
        if (version != null && !SUPPORTED_VERSIONS.contains(version)) {
            return ResponseEntity.badRequest().body(error(NullNode.instance, -32600, "不支持的 MCP 协议版本"));
        }

        JsonNode id = request.path("id");
        JsonNode method = request.path("method");
        if (!"2.0".equals(request.path("jsonrpc").asText()) || !method.isTextual()
                || !(id.isMissingNode() || id.isTextual() || id.isIntegralNumber())) {
            return ResponseEntity.badRequest().body(error(NullNode.instance, -32600, "无效的 JSON-RPC 请求"));
        }
        if (id.isMissingNode()) {
            return method.asText().startsWith("notifications/")
                    ? ResponseEntity.accepted().build() : ResponseEntity.badRequest().build();
        }

        JsonNode params = request.path("params");
        try {
            return ResponseEntity.ok(switch (method.asText()) {
                case "initialize" -> success(id, initialize(params));
                case "ping" -> success(id, Map.of());
                case "tools/list" -> success(id, Map.of("tools", tools.list()));
                case "tools/call" -> success(id, call(params, authorization));
                default -> error(id, -32601, "不支持的 MCP 方法");
            });
        } catch (IllegalArgumentException e) {
            return ResponseEntity.ok(error(id, -32602, e.getMessage()));
        }
    }

    @RequestMapping(path = "/mcp", method = {RequestMethod.GET, RequestMethod.DELETE})
    ResponseEntity<Void> streaming(@RequestHeader(value = HttpHeaders.ORIGIN, required = false) String origin) {
        return ResponseEntity.status(originAllowed(origin) ? 405 : 403).build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> malformedRequest(HttpServletRequest request) {
        if (!originAllowed(request.getHeader(HttpHeaders.ORIGIN))) {
            return ResponseEntity.status(403).build();
        }
        return ResponseEntity.badRequest().body(error(NullNode.instance, -32700, "无法解析 JSON-RPC 请求"));
    }

    private boolean originAllowed(String origin) {
        return origin == null || allowedOrigins.contains(origin);
    }

    private static Map<String, Object> initialize(JsonNode params) {
        JsonNode version = params.path("protocolVersion");
        if (!version.isTextual() || !params.path("capabilities").isObject() || !params.path("clientInfo").isObject()) {
            throw new IllegalArgumentException("无效的 MCP 初始化参数");
        }
        String requested = version.textValue();
        return Map.of("protocolVersion", SUPPORTED_VERSIONS.contains(requested) ? requested : PROTOCOL_VERSION,
                "capabilities", Map.of("tools", Map.of("listChanged", false)),
                "serverInfo", Map.of("name", "api-governance-buyer-tools", "version", "1.0.0"));
    }

    private Map<String, Object> call(JsonNode params, String authorization) {
        JsonNode name = params.path("name");
        if (!name.isTextual() || name.textValue().isBlank()) {
            throw new IllegalArgumentException("缺少工具名称");
        }
        JsonNode arguments = params.path("arguments");
        return tools.call(name.textValue(), arguments.isMissingNode() ? JsonNodeFactory.instance.objectNode() : arguments,
                authorization);
    }

    private static Map<String, Object> success(JsonNode id, Object result) {
        return Map.of("jsonrpc", "2.0", "id", id, "result", result);
    }

    private static Map<String, Object> error(JsonNode id, int code, String message) {
        return Map.of("jsonrpc", "2.0", "id", id, "error", Map.of("code", code, "message", message));
    }
}
