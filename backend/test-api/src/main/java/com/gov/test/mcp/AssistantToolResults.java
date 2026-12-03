package com.gov.test.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

final class AssistantToolResults {
    static final int DEFAULT_ROWS = 5;
    static final int MAX_ROWS = 10;
    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;
    private static final int MAX_FIELD_CHARS = 300;

    private static final String PRODUCT = "id sku name brand category_name price original_price stock sales rating status shop_id shop_name";
    private static final String SHOP = "id shop_name shop_description heat product_count";
    private static final String ORDER = "id order_no status total_amount pay_amount discount pay_method created_at paid_at shipped_at confirmed_at shipment_no tracking_no";
    private static final String SHIPMENT = "id shipment_no order_no carrier_name tracking_no status current_node current_location estimated_delivery shipped_at delivered_at signed_at";

    static void applyLimit(JsonNode definition, ObjectNode arguments) {
        if (!definition.path("parameters").path("properties").has("limit")) return;
        JsonNode requested = arguments.path("limit");
        int limit = requested.isIntegralNumber()
                ? (requested.canConvertToInt() ? Math.max(1, Math.min(requested.intValue(), MAX_ROWS)) : MAX_ROWS)
                : DEFAULT_ROWS;
        arguments.put("limit", limit);
    }

    static ObjectNode compact(AssistantTool tool, JsonNode result, ObjectNode arguments, Set<String> orderNumbers) {
        JsonNode code = result.path("code");
        if (!code.isIntegralNumber()) {
            return JSON.objectNode().put("code", 1).put("message", "查询结果无效");
        }
        ObjectNode output = JSON.objectNode().put("code", code.intValue());
        if (code.intValue() != 0) {
            return output.put("message", shorten(result.path("message").asText("查询失败")));
        }
        JsonNode data = result.path("data");
        output.set("data", data.isNull() || data.isMissingNode() ? JSON.nullNode() : switch (tool) {
            case PRODUCTS, SALES_RANKING, TOP_PRODUCTS -> rows(data, arguments.path("limit").asInt(DEFAULT_ROWS), PRODUCT);
            case PRODUCT_DETAIL -> pick(data, PRODUCT);
            case CATEGORIES -> rows(data, MAX_ROWS, "id name product_count avg_price");
            case SHOPS -> rows(data, MAX_ROWS, SHOP);
            case SHOP_DETAIL -> pick(data, SHOP);
            case CART -> rows(data, DEFAULT_ROWS, PRODUCT + " product_id quantity");
            case PROFILE -> pick(data, "username nickname city member_level status");
            case ORDERS -> orderRows(data, orderNumbers);
            case ORDER_DETAIL -> orderDetail(data);
            case CARRIERS -> rows(data, MAX_ROWS, "code name hotline website");
            case SHIPMENTS -> rows(data, DEFAULT_ROWS, SHIPMENT);
            case SHIPMENT_DETAIL, SHIPMENT_BY_ORDER, TRACKING -> shipmentDetail(data);
            case CATALOG_STATS -> catalogStats(data);
            case CATEGORY_SALES -> rows(data, MAX_ROWS, "category_name product_count total_sales estimated_gmv");
            case DAILY_TREND -> rows(data, 7, "day orders gmv", true);
            case LOGISTICS_STATS -> logisticsStats(data);
            case KNOWLEDGE -> throw new IllegalArgumentException("知识库查询不使用 MCP 回包");
        });
        return output;
    }

    private static ObjectNode orderRows(JsonNode data, Set<String> orderNumbers) {
        if (orderNumbers.isEmpty() || !data.isArray()) return rows(data, DEFAULT_ROWS, ORDER);
        var matching = JSON.arrayNode();
        for (JsonNode record : data) {
            if (orderNumbers.contains(record.path("order_no").asText().toUpperCase(Locale.ROOT))) {
                matching.add(record);
            }
        }
        ObjectNode view = rows(matching, DEFAULT_ROWS, ORDER);
        if (data.size() >= 100) view.put("sourceListLimited", true);
        return view;
    }

    private static ObjectNode orderDetail(JsonNode data) {
        ObjectNode view = JSON.objectNode();
        view.set("order", pick(data.path("order"), ORDER));
        view.set("items", rows(data.path("items"), MAX_ROWS, "product_id product_name sku price quantity subtotal"));
        view.set("payment", rows(data.path("payment"), 3, "amount method status paid_at"));
        return view;
    }

    private static ObjectNode shipmentDetail(JsonNode data) {
        ObjectNode view = JSON.objectNode();
        view.set("shipment", pick(data.path("shipment"), SHIPMENT));
        view.set("tracking", rows(data.path("tracking"), 3, "node_time location action description"));
        return view;
    }

    private static ObjectNode catalogStats(JsonNode data) {
        ObjectNode view = pick(data, "users products categories payments");
        view.set("order", pick(data.path("order"), "total_orders gmv avg_order_value completed_orders"));
        view.set("statusDistribution", rows(data.path("statusDistribution"), MAX_ROWS, "status cnt amount"));
        view.set("paymentMethods", rows(data.path("paymentMethods"), MAX_ROWS, "method cnt amount"));
        return view;
    }

    private static ObjectNode logisticsStats(JsonNode data) {
        ObjectNode view = pick(data, "total inTransit delivered exception pendingNotices");
        view.set("statusDistribution", rows(data.path("statusDistribution"), MAX_ROWS, "status cnt"));
        view.set("carrierDistribution", rows(data.path("carrierDistribution"), MAX_ROWS, "carrier_name cnt"));
        return view;
    }

    private static ObjectNode rows(JsonNode data, int limit, String fields) {
        return rows(data, limit, fields, false);
    }

    private static ObjectNode rows(JsonNode data, int limit, String fields, boolean mostRecentLast) {
        ObjectNode view = pick(data, "count total");
        JsonNode source = data.isArray() ? data : data.path("rows");
        var picked = view.putArray("rows");
        if (!source.isArray()) return view;
        int start = mostRecentLast ? Math.max(0, source.size() - limit) : 0;
        String[] names = fields.split(" ");
        for (int i = start; i < Math.min(source.size(), start + limit); i++) {
            picked.add(pick(source.get(i), names));
        }
        if (source.size() > limit) view.put("truncated", true);
        return view;
    }

    private static ObjectNode pick(JsonNode source, String fields) {
        return pick(source, fields.split(" "));
    }

    private static ObjectNode pick(JsonNode source, String[] fields) {
        ObjectNode output = JSON.objectNode();
        for (String field : fields) {
            JsonNode value = source.get(field);
            if (value == null || value.isNull()) continue;
            if (value.isTextual()) output.put(field, shorten(value.textValue()));
            else if (value.isNumber() || value.isBoolean()) output.set(field, value);
        }
        return output;
    }

    private static String shorten(String text) {
        if (text.length() <= MAX_FIELD_CHARS) return text;
        int end = Character.isHighSurrogate(text.charAt(MAX_FIELD_CHARS - 1)) ? MAX_FIELD_CHARS - 1 : MAX_FIELD_CHARS;
        return text.substring(0, end) + "…";
    }
}
