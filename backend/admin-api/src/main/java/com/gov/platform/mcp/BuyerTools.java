package com.gov.platform.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.platform.mapper.BuyerToolMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
class BuyerTools {
    private final BuyerToolMapper mapper;
    private final ObjectMapper json;
    private final RestTemplate http;
    private final Map<String, String> origins;

    BuyerTools(BuyerToolMapper mapper, ObjectMapper json,
               @Value("${app.mcp.ecommerce-origin}") String ecommerceOrigin,
               @Value("${app.mcp.logistics-origin}") String logisticsOrigin) {
        this.mapper = mapper;
        this.json = json;
        origins = Map.of("test-api", ecommerceOrigin, "logistics-api", logisticsOrigin);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        http = new RestTemplate(factory);
    }

    List<Map<String, Object>> list() {
        return activeTools().stream()
                .map(tool -> Map.<String, Object>of(
                        "name", tool.entry().name(), "description", tool.entry().description(),
                        "inputSchema", tool.query().inputSchema(), "annotations", Map.of("readOnlyHint", true),
                        "_meta", Map.of("com.gov.platform/buyer-query-path", tool.query().path())))
                .toList();
    }

    Map<String, Object> call(String name, JsonNode arguments, String authorization) {
        ActiveTool tool = activeTools().stream().filter(t -> t.entry().name().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("工具不存在或已停用"));
        BuyerQuery query = tool.query();
        if (query.loginRequired() && (authorization == null || !authorization.startsWith("Bearer "))) {
            return failure(401, "请先登录");
        }
        URI uri = query.uri(origins.get(query.service()), arguments);
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        if (query.loginRequired()) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        try {
            JsonNode body = http.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class).getBody();
            if (body == null || !body.path("code").isIntegralNumber()) {
                return failure(502, "查询服务返回了无效响应");
            }
            return result(body);
        } catch (RestClientResponseException e) {
            HttpStatusCode status = e.getStatusCode();
            return status.value() == 401 ? failure(401, "登录已过期，请重新登录")
                    : failure(502, "查询服务返回 HTTP " + status.value());
        } catch (RestClientException e) {
            return failure(502, "查询服务暂不可用");
        }
    }

    private List<ActiveTool> activeTools() {
        return mapper.listEnabled().stream()
                .map(entry -> new ActiveTool(entry, BuyerQuery.find(entry.service(), entry.path())))
                .filter(tool -> tool.query() != null && tool.entry().name().matches("[A-Za-z0-9_.-]{1,128}"))
                .toList();
    }

    private Map<String, Object> failure(int code, String message) {
        return result(json.createObjectNode().put("code", code).put("message", message).putNull("data"));
    }

    private static Map<String, Object> result(JsonNode body) {
        boolean failed = body.path("code").asInt() != 0;
        return Map.of("isError", failed, "structuredContent", body,
                "content", List.of(Map.of("type", "text", "text",
                        failed ? body.path("message").asText("查询失败") : body.toString())));
    }

    private record ActiveTool(BuyerToolMapper.Tool entry, BuyerQuery query) {}
}
