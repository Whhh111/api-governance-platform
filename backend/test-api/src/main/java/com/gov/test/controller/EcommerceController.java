package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电商场景查询接口：用户、商品、分类、订单、支付、经营统计。
 * 数据来自 ecommerce_demo 库，DAO 用 JdbcTemplate 直查，便于网关联调时观察 SQL 与延迟。
 */
@RestController
@RequestMapping("/ec")
public class EcommerceController {

    private final JdbcTemplate jdbc;

    public EcommerceController(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- 用户 ----------

    @GetMapping("/users")
    public Map<String, Object> users(
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "50") int limit) {
        StringBuilder sql = new StringBuilder("SELECT id,username,nickname,phone,city,member_level,status,created_at FROM ec_user WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (level != null && !level.isBlank()) { sql.append("AND member_level=? "); args.add(level); }
        if (city != null && !city.isBlank()) { sql.append("AND city=? "); args.add(city); }
        sql.append("ORDER BY id LIMIT ?"); args.add(limit);
        return ApiResponse.ok(page(jdbc.queryForList(sql.toString(), args.toArray()), "ec_user"));
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> user(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM ec_user WHERE id=?", id);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    /** 用户订单汇总：每人下单数、累计消费、最近下单时间 */
    @GetMapping("/users/{id}/summary")
    public Map<String, Object> userSummary(@PathVariable Long id) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", jdbc.queryForList("SELECT id,username,nickname,city,member_level FROM ec_user WHERE id=?", id));
        data.put("orderSummary", jdbc.queryForList(
                "SELECT COUNT(*) AS order_count, SUM(pay_amount) AS total_spent, MAX(created_at) AS last_order_time " +
                "FROM ec_order WHERE user_id=? AND status IN ('paid','shipped','completed')", id));
        data.put("recentOrders", jdbc.queryForList(
                "SELECT order_no,total_amount,status,created_at FROM ec_order WHERE user_id=? ORDER BY created_at DESC LIMIT 5", id));
        return ApiResponse.ok(data);
    }

    // ---------- 分类与商品 ----------

    @GetMapping("/categories")
    public Map<String, Object> categories() {
        String sql = "SELECT c.id,c.name,c.sort_order,COUNT(p.id) AS product_count,ROUND(AVG(p.price),2) AS avg_price " +
                "FROM ec_category c LEFT JOIN ec_product p ON p.category_id=c.id " +
                "GROUP BY c.id ORDER BY c.sort_order";
        return ApiResponse.ok(page(jdbc.queryForList(sql), "ec_category"));
    }

    @GetMapping("/products")
    public Map<String, Object> products(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String order,
            @RequestParam(defaultValue = "50") int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT p.id,p.sku,p.name,c.name AS category_name,p.brand,p.price,p.original_price,p.stock,p.sales,p.rating,p.status " +
                "FROM ec_product p LEFT JOIN ec_category c ON p.category_id=c.id WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (categoryId != null) { sql.append("AND p.category_id=? "); args.add(categoryId); }
        if (keyword != null && !keyword.isBlank()) { sql.append("AND p.name LIKE ? "); args.add("%" + keyword + "%"); }
        if (minPrice != null) { sql.append("AND p.price>=? "); args.add(minPrice); }
        if (maxPrice != null) { sql.append("AND p.price<=? "); args.add(maxPrice); }
        String col = switch (sortBy) {
            case "price" -> "p.price";
            case "sales" -> "p.sales";
            case "rating" -> "p.rating";
            default -> "p.id";
        };
        String dir = "desc".equalsIgnoreCase(order) ? "DESC" : "ASC";
        sql.append("ORDER BY ").append(col).append(" ").append(dir).append(" LIMIT ?");
        args.add(limit);
        return ApiResponse.ok(page(jdbc.queryForList(sql.toString(), args.toArray()), "ec_product"));
    }

    @GetMapping("/products/{id}")
    public Map<String, Object> product(@PathVariable Long id) {
        String sql = "SELECT p.*,c.name AS category_name FROM ec_product p LEFT JOIN ec_category c ON p.category_id=c.id WHERE p.id=?";
        List<Map<String, Object>> rows = jdbc.queryForList(sql, id);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    // ---------- 订单 ----------

    @GetMapping("/orders")
    public Map<String, Object> orders(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(defaultValue = "50") int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT o.id,o.order_no,u.nickname,o.user_id,o.total_amount,o.pay_amount,o.discount,o.status,o.pay_method," +
                "o.receiver,o.address,o.created_at,o.paid_at FROM ec_order o LEFT JOIN ec_user u ON o.user_id=u.id WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (userId != null) { sql.append("AND o.user_id=? "); args.add(userId); }
        if (status != null && !status.isBlank()) { sql.append("AND o.status=? "); args.add(status); }
        if (startDate != null && !startDate.isBlank()) { sql.append("AND o.created_at>=? "); args.add(startDate + " 00:00:00"); }
        if (endDate != null && !endDate.isBlank()) { sql.append("AND o.created_at<=? "); args.add(endDate + " 23:59:59"); }
        sql.append("ORDER BY o.created_at DESC LIMIT ?"); args.add(limit);
        return ApiResponse.ok(page(jdbc.queryForList(sql.toString(), args.toArray()), "ec_order"));
    }

    /** 订单详情：主单 + 明细 + 支付记录 */
    @GetMapping("/orders/{id}")
    public Map<String, Object> order(@PathVariable Long id) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Map<String, Object>> order = jdbc.queryForList(
                "SELECT o.*,u.username,u.nickname,u.city FROM ec_order o LEFT JOIN ec_user u ON o.user_id=u.id WHERE o.id=?", id);
        if (order.isEmpty()) return ApiResponse.ok(null);
        data.put("order", order.get(0));
        data.put("items", jdbc.queryForList("SELECT * FROM ec_order_item WHERE order_id=?", id));
        String orderNo = String.valueOf(order.get(0).get("order_no"));
        data.put("payment", jdbc.queryForList("SELECT * FROM ec_payment WHERE order_no=?", orderNo));
        return ApiResponse.ok(data);
    }

    /** 按订单号查询 */
    @GetMapping("/orders/no/{orderNo}")
    public Map<String, Object> orderByNo(@PathVariable String orderNo) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT o.*,u.nickname FROM ec_order o LEFT JOIN ec_user u ON o.user_id=u.id WHERE o.order_no=?", orderNo);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    // ---------- 支付 ----------

    @GetMapping("/payments")
    public Map<String, Object> payments(
            @RequestParam(required = false) String method,
            @RequestParam(defaultValue = "50") int limit) {
        String sql = method == null || method.isBlank()
                ? "SELECT * FROM ec_payment ORDER BY paid_at DESC LIMIT ?"
                : "SELECT * FROM ec_payment WHERE method=? ORDER BY paid_at DESC LIMIT ?";
        List<Map<String, Object>> rows = method == null || method.isBlank()
                ? jdbc.queryForList(sql, limit)
                : jdbc.queryForList(sql, method, limit);
        return ApiResponse.ok(page(rows, "ec_payment"));
    }

    // ---------- 经营统计 ----------

    /** 全景统计：GMV、订单数、客单价、用户数、动销商品数 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        Map<String, Object> order = jdbc.queryForMap(
                "SELECT COUNT(*) AS total_orders, SUM(pay_amount) AS gmv, ROUND(AVG(pay_amount),2) AS avg_order_value, " +
                "SUM(CASE WHEN status='completed' THEN 1 ELSE 0 END) AS completed_orders " +
                "FROM ec_order WHERE status IN ('paid','shipped','completed')");
        data.put("order", order);
        data.put("users", jdbc.queryForObject("SELECT COUNT(*) FROM ec_user", Long.class));
        data.put("products", jdbc.queryForObject("SELECT COUNT(*) FROM ec_product WHERE status='on_sale'", Long.class));
        data.put("categories", jdbc.queryForObject("SELECT COUNT(*) FROM ec_category", Long.class));
        data.put("payments", jdbc.queryForObject("SELECT COUNT(*) FROM ec_payment WHERE status='success'", Long.class));
        data.put("statusDistribution", jdbc.queryForList(
                "SELECT status, COUNT(*) AS cnt, ROUND(SUM(pay_amount),2) AS amount FROM ec_order GROUP BY status ORDER BY cnt DESC"));
        data.put("paymentMethods", jdbc.queryForList(
                "SELECT method, COUNT(*) AS cnt, ROUND(SUM(amount),2) AS amount FROM ec_payment WHERE status='success' GROUP BY method"));
        return ApiResponse.ok(data);
    }

    /** 热销商品 TOP N */
    @GetMapping("/stats/top-products")
    public Map<String, Object> topProducts(@RequestParam(defaultValue = "5") int limit) {
        String sql = "SELECT p.id,p.sku,p.name,p.brand,p.price,p.sales,p.rating,c.name AS category_name " +
                "FROM ec_product p LEFT JOIN ec_category c ON p.category_id=c.id " +
                "ORDER BY p.sales DESC LIMIT ?";
        return ApiResponse.ok(page(jdbc.queryForList(sql, limit), "top_products"));
    }

    /** 分類销售报表 */
    @GetMapping("/stats/category-sales")
    public Map<String, Object> categorySales() {
        String sql = "SELECT c.name AS category_name, COUNT(DISTINCT p.id) AS product_count, SUM(p.sales) AS total_sales, " +
                "ROUND(SUM(p.price*p.sales),2) AS estimated_gmv FROM ec_category c " +
                "JOIN ec_product p ON p.category_id=c.id GROUP BY c.id ORDER BY total_sales DESC";
        return ApiResponse.ok(page(jdbc.queryForList(sql), "category_sales"));
    }

    /** 每日订单趋势 */
    @GetMapping("/stats/daily-trend")
    public Map<String, Object> dailyTrend() {
        String sql = "SELECT DATE(created_at) AS day, COUNT(*) AS orders, ROUND(SUM(pay_amount),2) AS gmv " +
                "FROM ec_order WHERE status IN ('paid','shipped','completed') " +
                "GROUP BY DATE(created_at) ORDER BY day";
        return ApiResponse.ok(page(jdbc.queryForList(sql), "daily_trend"));
    }

    private Map<String, Object> page(List<Map<String, Object>> rows, String table) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("table", table);
        data.put("total", rows.size());
        data.put("rows", rows);
        return data;
    }
}
