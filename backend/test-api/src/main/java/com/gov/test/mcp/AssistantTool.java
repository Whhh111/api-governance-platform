package com.gov.test.mcp;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Arrays;

enum AssistantTool {
    CATEGORIES("buyer_categories", "/test-api/ec/categories"),
    SHOPS("buyer_shops", "/test-api/ec/shops"),
    SHOP_DETAIL("buyer_shop_detail", "/test-api/ec/shops/{id}"),
    PRODUCTS("buyer_products", "/test-api/ec/products"),
    PRODUCT_DETAIL("buyer_product_detail", "/test-api/ec/products/{id}"),
    SALES_RANKING("buyer_product_sales_ranking", "/test-api/ec/products/sales-ranking"),
    CATALOG_STATS("buyer_catalog_stats", "/test-api/ec/stats"),
    TOP_PRODUCTS("buyer_top_products", "/test-api/ec/stats/top-products"),
    CATEGORY_SALES("buyer_category_sales", "/test-api/ec/stats/category-sales"),
    DAILY_TREND("buyer_daily_trend", "/test-api/ec/stats/daily-trend"),
    PROFILE("buyer_profile", "/test-api/ec/shop/me"),
    CART("buyer_cart", "/test-api/ec/shop/cart"),
    ORDERS("buyer_orders", "/test-api/ec/shop/orders"),
    ORDER_DETAIL("buyer_order_detail", "/test-api/ec/shop/orders/{id}"),
    CARRIERS("buyer_carriers", "/logistics-api/lg/carriers"),
    LOGISTICS_STATS("buyer_logistics_stats", "/logistics-api/lg/stats"),
    SHIPMENTS("buyer_shipments", "/logistics-api/lg/my/shipments"),
    SHIPMENT_DETAIL("buyer_shipment_detail", "/logistics-api/lg/shipments/{id}"),
    SHIPMENT_BY_ORDER("buyer_shipment_by_order", "/logistics-api/lg/shipments/by-order/{orderNo}"),
    TRACKING("buyer_tracking", "/logistics-api/lg/tracking/{trackingNo}"),
    KNOWLEDGE("search_store_knowledge", "");

    final String name;
    private final String path;

    AssistantTool(String name, String path) {
        this.name = name;
        this.path = path;
    }

    static AssistantTool fromCatalog(JsonNode tool) {
        String name = tool.path("name").asText();
        String path = tool.path("_meta").path("com.gov.platform/buyer-query-path").asText();
        return Arrays.stream(values())
                .filter(candidate -> candidate != KNOWLEDGE)
                .filter(candidate -> path.isEmpty() ? candidate.name.equals(name) : candidate.path.equals(path))
                .findFirst().orElse(null);
    }
}
