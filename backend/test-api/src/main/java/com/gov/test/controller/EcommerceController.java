package com.gov.test.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.gov.cache.CatalogCacheKeys;
import com.gov.cache.RedisReadCache;
import com.gov.test.mapper.ecommerce.EcommerceMapper;
import com.gov.test.common.ApiResponse;
import com.gov.test.service.ProductSalesRanking;
import com.gov.test.service.ProductSearchIndex;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电商场景查询接口：用户、商品、分类、订单、支付、经营统计。
 * 查询使用 ecommerce 数据源和 MyBatis Mapper。
 */
@RestController
@RequestMapping("/ec")
public class EcommerceController {

    private static final TypeReference<List<Map<String, Object>>> ROWS = new TypeReference<>() {};
    private static final TypeReference<Map<String, Object>> ROW = new TypeReference<>() {};
    private final EcommerceMapper mapper;
    private final RedisReadCache cache;
    private final ProductSalesRanking salesRanking;
    private final ProductSearchIndex productSearch;

    public EcommerceController(EcommerceMapper mapper, RedisReadCache cache, ProductSalesRanking salesRanking,
                               ProductSearchIndex productSearch) {
        this.mapper = mapper;
        this.cache = cache;
        this.salesRanking = salesRanking;
        this.productSearch = productSearch;
    }

    // ---------- 用户 ----------

    @GetMapping("/users")
    public Map<String, Object> users(
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(mapper.listUsers(level, city, limit), "ec_user"));
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> user(@PathVariable Long id) {
        List<Map<String, Object>> rows = mapper.selectUser(id);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    /** 用户订单汇总：每人下单数、累计消费、最近下单时间 */
    @GetMapping("/users/{id}/summary")
    public Map<String, Object> userSummary(@PathVariable Long id) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", mapper.selectUserSummary(id));
        data.put("orderSummary", mapper.countOrder(id));
        data.put("recentOrders", mapper.selectOrderUserSummary(id));
        return ApiResponse.ok(data);
    }

    // ---------- 分类与商品 ----------

    @GetMapping("/categories")
    public Map<String, Object> categories() {
        var categories = cache.get("ecommerce:categories", Duration.ofMinutes(5), ROWS, mapper::selectCategoryCategories);
        return ApiResponse.ok(page(categories, "ec_category"));
    }

    @GetMapping("/shops")
    public Map<String, Object> shops() {
        return ApiResponse.ok(page(mapper.listShops(), "shops"));
    }

    @GetMapping("/shops/{id}")
    public Map<String, Object> shop(@PathVariable Long id) {
        return ApiResponse.ok(mapper.selectShop(id));
    }

    @GetMapping("/products")
    public Map<String, Object> products(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long shopId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String order,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        boolean descending = "desc".equalsIgnoreCase(order);
        int size = Math.max(0, limit);
        int from = Math.max(0, offset);
        String text = keyword == null ? null : keyword.strip();
        var rows = productSearch.find(categoryId, shopId, text, minPrice, maxPrice, sortBy, descending, size, from)
                .orElseGet(() -> mapper.listProducts(categoryId, shopId, text, minPrice, maxPrice,
                        sortBy, descending, size, from, null));
        return ApiResponse.ok(page(rows, "ec_product"));
    }

    @GetMapping("/shop/recommended-products")
    public Map<String, Object> recommendedProducts(
            @RequestAttribute("currentUserId") long userId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return ApiResponse.ok(page(mapper.listProducts(null, null, null, null, null,
                "id", false, Math.max(0, Math.min(limit, 100)), Math.max(0, offset), userId), "ec_product"));
    }

    @GetMapping("/products/{id}")
    public Map<String, Object> product(@PathVariable Long id) {
        var product = cache.get(CatalogCacheKeys.product(id), Duration.ofSeconds(15), ROW, () -> {
            List<Map<String, Object>> rows = mapper.selectProduct(id);
            return rows.isEmpty() ? null : rows.get(0);
        });
        return ApiResponse.ok(product);
    }

    @GetMapping("/products/sales-ranking")
    public Map<String, Object> salesRanking(@RequestParam(defaultValue = "6") int limit) {
        return ApiResponse.ok(page(salesRanking.topProducts(limit), "product_sales_ranking"));
    }

    @GetMapping("/home-carousel")
    public Map<String, Object> homeCarousel() {
        var configured = mapper.selectHomeCarousel();
        if (!configured.isEmpty()) return ApiResponse.ok(Map.of("mode", "configured", "slides", configured));

        int limit = 5;
        var ranked = new ArrayList<>(salesRanking.topProducts(limit));
        if (ranked.size() < limit) {
            var included = ranked.stream().map(product -> product.get("id")).collect(java.util.stream.Collectors.toSet());
            for (var product : mapper.selectHomeCarouselFallback(limit)) {
                if (included.add(product.get("id"))) ranked.add(product);
                if (ranked.size() == limit) break;
            }
        }
        return ApiResponse.ok(Map.of("mode", "sales", "slides", ranked));
    }

    // ---------- 订单 ----------

    @GetMapping("/orders")
    public Map<String, Object> orders(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(page(mapper.listOrders(userId, status, startDate, endDate, limit), "ec_order"));
    }

    /** 订单详情：主单 + 明细 + 支付记录 */
    @GetMapping("/orders/{id}")
    public Map<String, Object> order(@PathVariable Long id) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Map<String, Object>> order = mapper.selectOrder(id);
        if (order.isEmpty()) return ApiResponse.ok(null);
        data.put("order", order.get(0));
        data.put("items", mapper.selectOrderItemOrder(id));
        String orderNo = String.valueOf(order.get(0).get("order_no"));
        data.put("payment", mapper.selectPaymentOrder(orderNo));
        return ApiResponse.ok(data);
    }

    /** 按订单号查询 */
    @GetMapping("/orders/no/{orderNo}")
    public Map<String, Object> orderByNo(@PathVariable String orderNo) {
        List<Map<String, Object>> rows = mapper.selectOrderByNo(orderNo);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    // ---------- 支付 ----------

    @GetMapping("/payments")
    public Map<String, Object> payments(
            @RequestParam(required = false) String method,
            @RequestParam(defaultValue = "50") int limit) {
        List<Map<String, Object>> rows = mapper.listPayments(method, limit);
        return ApiResponse.ok(page(rows, "ec_payment"));
    }

    // ---------- 经营统计 ----------

    /** 全景统计：GMV、订单数、客单价、用户数、动销商品数 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> order = mapper.countOrder2();
        data.put("order", order);
        data.put("users", mapper.countUser());
        data.put("products", mapper.countProduct());
        data.put("categories", mapper.countCategory());
        data.put("payments", mapper.countPayment());
        data.put("statusDistribution", mapper.selectOrderStats());
        data.put("paymentMethods", mapper.selectPaymentStats());
        return ApiResponse.ok(data);
    }

    /** 热销商品 TOP N */
    @GetMapping("/stats/top-products")
    public Map<String, Object> topProducts(@RequestParam(defaultValue = "5") int limit) {
        return ApiResponse.ok(page(mapper.selectProductTopProducts(limit), "top_products"));
    }

    /** 分類销售报表 */
    @GetMapping("/stats/category-sales")
    public Map<String, Object> categorySales() {
        return ApiResponse.ok(page(mapper.selectCategorySales(), "category_sales"));
    }

    /** 每日订单趋势 */
    @GetMapping("/stats/daily-trend")
    public Map<String, Object> dailyTrend() {
        return ApiResponse.ok(page(mapper.selectOrderDailyTrend(), "daily_trend"));
    }

    private Map<String, Object> page(List<Map<String, Object>> rows, String table) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("table", table);
        data.put("total", rows.size());
        data.put("rows", rows);
        return data;
    }
}
