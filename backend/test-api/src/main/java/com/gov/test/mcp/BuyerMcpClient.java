package com.gov.test.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

@Component
class BuyerMcpClient {
    private static final String PROTOCOL_VERSION = "2025-11-25";
    private static final String VERSION_HEADER = "MCP-Protocol-Version";

    private final URI endpoint;
    private final RestTemplate http;
    private final AtomicLong nextId = new AtomicLong();
    private boolean initialized;

    BuyerMcpClient(@Value("${app.mcp.server-url}") URI endpoint) {
        this.endpoint = endpoint;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(6));
        http = new RestTemplate(factory);
    }

    JsonNode list() {
        initialize();
        return request("tools/list", Map.of(), null).path("tools");
    }

    JsonNode call(String name, JsonNode arguments, String authorization) {
        initialize();
        return request("tools/call", Map.of("name", name, "arguments", arguments), authorization)
                .path("structuredContent");
    }

    private synchronized void initialize() {
        if (initialized) {
            return;
        }
        JsonNode result = request("initialize", Map.of("protocolVersion", PROTOCOL_VERSION,
                "capabilities", Map.of(), "clientInfo", Map.of("name", "ecommerce-buyer", "version", "1.0.0")), null);
        if (!PROTOCOL_VERSION.equals(result.path("protocolVersion").asText())
                || !result.path("capabilities").path("tools").isObject()) {
            throw new RestClientException("MCP 服务不支持商城查询协议");
        }
        http.postForEntity(endpoint, new HttpEntity<>(
                Map.of("jsonrpc", "2.0", "method", "notifications/initialized"), headers(null, true)), Void.class);
        initialized = true;
    }

    private JsonNode request(String method, Map<String, Object> params, String authorization) {
        long id = nextId.incrementAndGet();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("jsonrpc", "2.0");
        message.put("id", id);
        message.put("method", method);
        message.put("params", params);
        JsonNode response = http.postForObject(endpoint,
                new HttpEntity<>(message, headers(authorization, !"initialize".equals(method))), JsonNode.class);
        if (response == null || !"2.0".equals(response.path("jsonrpc").asText())
                || !response.path("id").isIntegralNumber() || response.path("id").asLong() != id) {
            throw new RestClientException("MCP 服务返回了无效响应");
        }
        if (response.has("error")) {
            throw new RestClientException(response.path("error").path("message").asText("MCP 请求失败"));
        }
        return response.path("result");
    }

    private static HttpHeaders headers(String authorization, boolean negotiated) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM));
        if (negotiated) {
            headers.set(VERSION_HEADER, PROTOCOL_VERSION);
        }
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        return headers;
    }
}
