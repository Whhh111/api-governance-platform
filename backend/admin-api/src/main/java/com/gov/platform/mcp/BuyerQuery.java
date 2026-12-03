package com.gov.platform.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

record BuyerQuery(String service, String path, boolean loginRequired, List<Parameter> parameters) {
    private static final String SHOP = "test-api";
    private static final String LOGISTICS = "logistics-api";
    private static final Map<String, BuyerQuery> QUERIES = List.of(
            query(SHOP, "/test-api/ec/categories", false),
            query(SHOP, "/test-api/ec/shops", false),
            query(SHOP, "/test-api/ec/shops/{id}", false, path("id", "integer")),
            query(SHOP, "/test-api/ec/products", false, optional("categoryId", "integer"), optional("shopId", "integer"),
                    optional("keyword", "string"), optional("minPrice", "number"), optional("maxPrice", "number"),
                    optional("sortBy", "string"), optional("order", "string"), optional("limit", "integer"), optional("offset", "integer")),
            query(SHOP, "/test-api/ec/products/{id}", false, path("id", "integer")),
            query(SHOP, "/test-api/ec/products/sales-ranking", false, optional("limit", "integer")),
            query(SHOP, "/test-api/ec/stats", false),
            query(SHOP, "/test-api/ec/stats/top-products", false, optional("limit", "integer")),
            query(SHOP, "/test-api/ec/stats/category-sales", false),
            query(SHOP, "/test-api/ec/stats/daily-trend", false),
            query(SHOP, "/test-api/ec/shop/me", true),
            query(SHOP, "/test-api/ec/shop/cart", true),
            query(SHOP, "/test-api/ec/shop/orders", true, optional("status", "string")),
            query(SHOP, "/test-api/ec/shop/orders/{id}", true, path("id", "integer")),
            query(LOGISTICS, "/logistics-api/lg/carriers", false),
            query(LOGISTICS, "/logistics-api/lg/stats", false),
            query(LOGISTICS, "/logistics-api/lg/my/shipments", true, optional("status", "string")),
            query(LOGISTICS, "/logistics-api/lg/shipments/{id}", true, path("id", "integer")),
            query(LOGISTICS, "/logistics-api/lg/shipments/by-order/{orderNo}", true, path("orderNo", "string")),
            query(LOGISTICS, "/logistics-api/lg/tracking/{trackingNo}", true, path("trackingNo", "string"))
    ).stream().collect(Collectors.toUnmodifiableMap(BuyerQuery::path, Function.identity()));

    static BuyerQuery find(String service, String path) {
        BuyerQuery query = QUERIES.get(path);
        return query != null && query.service.equals(service) ? query : null;
    }

    Map<String, Object> inputSchema() {
        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> required = new ArrayList<>();
        for (Parameter parameter : parameters) {
            properties.put(parameter.name(), Map.of("type", parameter.type()));
            if (parameter.pathVariable()) {
                required.add(parameter.name());
            }
        }
        return Map.of("type", "object", "properties", properties, "required", required, "additionalProperties", false);
    }

    URI uri(String origin, JsonNode arguments) {
        if (!arguments.isObject()) {
            throw new IllegalArgumentException("arguments 必须是 JSON 对象");
        }
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(origin).path(path);
        Map<String, Object> values = new LinkedHashMap<>();
        for (Parameter parameter : parameters) {
            JsonNode value = arguments.get(parameter.name());
            if (value == null && !parameter.pathVariable()) {
                continue;
            }
            if (value == null || !parameter.accepts(value)) {
                throw new IllegalArgumentException("无效或缺少参数 " + parameter.name());
            }
            values.put(parameter.name(), value.asText());
            if (!parameter.pathVariable()) {
                builder.queryParam(parameter.name(), "{" + parameter.name() + "}");
            }
        }
        if (values.size() != arguments.size()) {
            throw new IllegalArgumentException("存在未定义的查询参数");
        }
        return builder.encode().buildAndExpand(values).toUri();
    }

    private static BuyerQuery query(String service, String path, boolean loginRequired, Parameter... parameters) {
        return new BuyerQuery(service, path, loginRequired, List.of(parameters));
    }

    private static Parameter optional(String name, String type) {
        return new Parameter(name, type, false);
    }

    private static Parameter path(String name, String type) {
        return new Parameter(name, type, true);
    }

    private record Parameter(String name, String type, boolean pathVariable) {
        boolean accepts(JsonNode value) {
            return switch (type) {
                case "integer" -> value.isIntegralNumber() && value.canConvertToLong()
                        && (!name.equals("limit") || value.canConvertToInt());
                case "number" -> value.isNumber();
                case "string" -> value.isTextual()
                        && (!pathVariable || value.textValue().matches("[A-Za-z0-9_.-]+")
                        && !List.of(".", "..").contains(value.textValue()));
                default -> false;
            };
        }
    }
}
