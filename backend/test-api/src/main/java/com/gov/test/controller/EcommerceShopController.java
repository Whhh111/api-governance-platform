package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import com.gov.test.order.OrderStateMachine;
import com.gov.test.order.StockService;
import com.gov.test.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 电商前端交易接口：注册登录(JWT)、购物车、下单支付。
 */
@RestController
@RequestMapping("/ec/shop")
public class EcommerceShopController {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JwtUtil jwtUtil;
    private final OrderStateMachine stateMachine;
    private final StockService stockService;

    public EcommerceShopController(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc,
                                   @Qualifier("ecommerceTx") TransactionTemplate tx,
                                   JwtUtil jwtUtil, OrderStateMachine stateMachine, StockService stockService) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.jwtUtil = jwtUtil;
        this.stateMachine = stateMachine;
        this.stockService = stockService;
    }

    // ---------- 认证 ----------

    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        String nickname = str(body.get("nickname"));
        String phone = str(body.get("phone"));
        String city = str(body.get("city"));
        if (username.isBlank() || password.isBlank()) return ApiResponse.fail("用户名和密码不能为空");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM ec_user WHERE username=?", Integer.class, username);
        if (exists != null && exists > 0) return ApiResponse.fail("用户名已存在");

        jdbc.update("INSERT INTO ec_user(username,nickname,phone,password,city,member_level,status) VALUES(?,?,?,?,?,'normal','active')",
                username, nickname.isBlank() ? username : nickname, phone, password, city);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        Map<String, Object> user = jdbc.queryForMap("SELECT id,username,nickname,phone,city,member_level,status FROM ec_user WHERE id=?", id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", user);
        data.put("token", jwtUtil.generate(id, username));
        return ApiResponse.ok("注册成功", data);
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id,username,nickname,phone,city,member_level,status FROM ec_user WHERE username=? AND password=?",
                username, password);
        if (rows.isEmpty()) return ApiResponse.fail("用户名或密码错误");
        Map<String, Object> user = rows.get(0);
        if (!"active".equals(String.valueOf(user.get("status")))) return ApiResponse.fail("账号已被禁用");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", user);
        data.put("token", jwtUtil.generate(((Number) user.get("id")).longValue(), username));
        return ApiResponse.ok("登录成功", data);
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id,username,nickname,phone,city,member_level,status FROM ec_user WHERE id=?", userId);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    // ---------- 购物车 ----------

    @GetMapping("/cart")
    public Map<String, Object> cart(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        String sql = "SELECT c.id,c.user_id,c.product_id,c.quantity,c.created_at,p.name,p.sku,p.price,p.original_price,p.stock,p.status,cat.name AS category_name " +
                "FROM ec_cart c JOIN ec_product p ON c.product_id=p.id " +
                "LEFT JOIN ec_category cat ON p.category_id=cat.id WHERE c.user_id=? ORDER BY c.id DESC";
        List<Map<String, Object>> rows = jdbc.queryForList(sql, userId);
        long count = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> r : rows) {
            int qty = ((Number) r.get("quantity")).intValue();
            count += qty;
            total = total.add(((BigDecimal) r.get("price")).multiply(BigDecimal.valueOf(qty)));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("rows", rows);
        data.put("count", count);
        data.put("total", total.setScale(2, RoundingMode.HALF_UP));
        return ApiResponse.ok(data);
    }

    @PostMapping("/cart")
    public Map<String, Object> addCart(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long userId = (Long) request.getAttribute("currentUserId");
        Long productId = longVal(body.get("productId"));
        int quantity = body.get("quantity") == null ? 1 : Integer.parseInt(String.valueOf(body.get("quantity")));
        if (productId == null) return ApiResponse.fail("参数不完整");

        Map<String, Object> p = jdbc.queryForMap("SELECT id,name,stock,status FROM ec_product WHERE id=?", productId);
        if (!"on_sale".equals(String.valueOf(p.get("status")))) return ApiResponse.fail("商品已下架");
        int stock = ((Number) p.get("stock")).intValue();

        List<Map<String, Object>> exists = jdbc.queryForList("SELECT quantity FROM ec_cart WHERE user_id=? AND product_id=?", userId, productId);
        if (!exists.isEmpty()) {
            int next = ((Number) exists.get(0).get("quantity")).intValue() + quantity;
            if (next > stock) return ApiResponse.fail("库存不足，当前库存 " + stock);
            jdbc.update("UPDATE ec_cart SET quantity=? WHERE user_id=? AND product_id=?", next, userId, productId);
        } else {
            if (quantity > stock) return ApiResponse.fail("库存不足，当前库存 " + stock);
            jdbc.update("INSERT INTO ec_cart(user_id,product_id,quantity) VALUES(?,?,?)", userId, productId, quantity);
        }
        return ApiResponse.ok("已加入购物车");
    }

    @PutMapping("/cart/{id}")
    public Map<String, Object> updateCart(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        int quantity = Integer.parseInt(String.valueOf(body.get("quantity")));
        Map<String, Object> row = jdbc.queryForMap("SELECT c.product_id,p.stock FROM ec_cart c JOIN ec_product p ON c.product_id=p.id WHERE c.id=?", id);
        if (quantity <= 0) {
            jdbc.update("DELETE FROM ec_cart WHERE id=?", id);
            return ApiResponse.ok("已移除");
        }
        if (quantity > ((Number) row.get("stock")).intValue()) return ApiResponse.fail("库存不足");
        jdbc.update("UPDATE ec_cart SET quantity=? WHERE id=?", quantity, id);
        return ApiResponse.ok("已更新");
    }

    @DeleteMapping("/cart/{id}")
    public Map<String, Object> deleteCart(@PathVariable Long id) {
        jdbc.update("DELETE FROM ec_cart WHERE id=?", id);
        return ApiResponse.ok("已删除");
    }

    @DeleteMapping("/cart")
    public Map<String, Object> clearCart(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        jdbc.update("DELETE FROM ec_cart WHERE user_id=?", userId);
        return ApiResponse.ok("已清空");
    }

    // ---------- 下单与支付 ----------

    @PostMapping("/checkout")
    public Map<String, Object> checkout(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long userId = (Long) request.getAttribute("currentUserId");
        String receiver = str(body.get("receiver"));
        String receiverPhone = str(body.get("receiverPhone"));
        String address = str(body.get("address"));
        String payMethod = str(body.get("payMethod"));
        if (receiver.isBlank() || address.isBlank()) return ApiResponse.fail("请填写收货人和地址");

        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT c.product_id,c.quantity,p.name,p.sku,p.price,p.stock,p.locked_stock FROM ec_cart c JOIN ec_product p ON c.product_id=p.id WHERE c.user_id=?",
                userId);
        if (items.isEmpty()) return ApiResponse.fail("购物车是空的");

        // 闸门前置校验：可售库存 = stock - locked_stock
        for (Map<String, Object> it : items) {
            int available = ((Number) it.get("stock")).intValue() - ((Number) it.get("locked_stock")).intValue();
            if (((Number) it.get("quantity")).intValue() > available) {
                return ApiResponse.fail("商品「" + it.get("name") + "」可售库存不足（剩余 " + available + "）");
            }
        }

        final String orderNo = "EC" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", new Random().nextInt(1000));
        final BigDecimal[] total = { BigDecimal.ZERO };
        final String method = payMethod.isBlank() ? "alipay" : payMethod;

        // 下单只做：预扣库存 + 订单置为待支付，支付确认后才正式扣减
        tx.executeWithoutResult(status -> {
            for (Map<String, Object> it : items) {
                BigDecimal price = (BigDecimal) it.get("price");
                int qty = ((Number) it.get("quantity")).intValue();
                total[0] = total[0].add(price.multiply(BigDecimal.valueOf(qty)));
            }
            stockService.reserve(orderNo, items);
            BigDecimal finalTotal = total[0].setScale(2, RoundingMode.HALF_UP);
            jdbc.update("INSERT INTO ec_order(order_no,user_id,total_amount,pay_amount,discount,status,pay_method,receiver,receiver_phone,address,created_at) " +
                            "VALUES(?,?,?,?,0,'pending_payment',?,?,?,?,?)",
                    orderNo, userId, finalTotal, finalTotal, method,
                    receiver, receiverPhone, address, Timestamp.valueOf(LocalDateTime.now()));

            for (Map<String, Object> it : items) {
                BigDecimal price = (BigDecimal) it.get("price");
                int qty = ((Number) it.get("quantity")).intValue();
                jdbc.update("INSERT INTO ec_order_item(order_id,product_id,product_name,sku,price,quantity,subtotal) " +
                                "VALUES((SELECT id FROM ec_order WHERE order_no=?),?,?,?,?,?,?)",
                        orderNo, it.get("product_id"), it.get("name"), it.get("sku"), price, qty,
                        price.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP));
            }
            jdbc.update("DELETE FROM ec_cart WHERE user_id=?", userId);
        });

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderNo", orderNo);
        data.put("amount", total[0].setScale(2, RoundingMode.HALF_UP));
        data.put("status", "pending_payment");
        data.put("payExpireAt", LocalDateTime.now().plusMinutes(15).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        return ApiResponse.ok("下单成功，请在 15 分钟内完成支付", data);
    }

    /** 支付（模拟支付网关回调）：确认扣减库存 + 状态机转移 + 支付流水 + 本地消息表 */
    @PostMapping("/orders/pay")
    public Map<String, Object> pay(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long userId = (Long) request.getAttribute("currentUserId");
        String orderNo = str(body.get("orderNo"));
        if (orderNo.isBlank()) return ApiResponse.fail("订单号不能为空");

        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM ec_order WHERE order_no=? AND user_id=?", orderNo, userId);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        String status = String.valueOf(rows.get(0).get("status"));
        if ("paid".equals(status) || "shipped".equals(status) || "completed".equals(status)) {
            return ApiResponse.ok("订单已支付，请勿重复支付"); // 回调重试幂等
        }
        if (!"pending_payment".equals(status)) return ApiResponse.fail("当前订单状态不可支付（" + status + "）");

        // 幂等兜底：支付流水唯一，重试不会重复扣款
        Integer paid = jdbc.queryForObject("SELECT COUNT(*) FROM ec_payment WHERE order_no=? AND status='success'", Integer.class, orderNo);
        if (paid != null && paid > 0) return ApiResponse.ok("订单已支付，请勿重复支付");

        String payMethod = String.valueOf(rows.get(0).get("pay_method"));
        BigDecimal payAmount = (BigDecimal) rows.get(0).get("pay_amount");
        tx.executeWithoutResult(s -> {
            // 闸门二：确认扣减（RESERVE -> CONFIRM）
            stockService.confirm(orderNo);
            if (!stateMachine.transition(orderNo, "paid", "pay-callback", "支付成功，库存确认扣减")) {
                throw new IllegalStateException("状态机拒绝转移，可能已被取消或并发变更");
            }
            jdbc.update("INSERT INTO ec_payment(order_no,user_id,amount,method,status,transaction_no,paid_at) VALUES(?,?,?,?,'success',?,?)",
                    orderNo, userId, payAmount, payMethod, "TX" + orderNo, Timestamp.valueOf(LocalDateTime.now()));
            jdbc.update("INSERT INTO ec_outbox(event_type,biz_no,payload,status) VALUES('ORDER_PAID',?,?,'NEW')",
                    orderNo, "{\"amount\":\"" + payAmount + "\"}");
        });
        return ApiResponse.ok("支付成功", Map.of("orderNo", orderNo, "status", "paid"));
    }

    @GetMapping("/orders")
    public Map<String, Object> myOrders(HttpServletRequest request,
                                        @RequestParam(required = false) String status) {
        Long userId = (Long) request.getAttribute("currentUserId");
        StringBuilder sql = new StringBuilder(
                "SELECT o.id,o.order_no,o.total_amount,o.pay_amount,o.status,o.pay_method,o.receiver,o.address,o.created_at " +
                "FROM ec_order o WHERE o.user_id=? ");
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if (status != null && !status.isBlank()) { sql.append("AND o.status=? "); args.add(status); }
        sql.append("ORDER BY o.created_at DESC LIMIT 100");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> myOrder(HttpServletRequest request, @PathVariable Long id) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM ec_order WHERE id=? AND user_id=?", id, userId);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order", rows.get(0));
        data.put("items", jdbc.queryForList("SELECT * FROM ec_order_item WHERE order_id=?", id));
        data.put("payment", jdbc.queryForList("SELECT * FROM ec_payment WHERE order_no=?", rows.get(0).get("order_no")));
        return ApiResponse.ok(data);
    }

    @PostMapping("/orders/{id}/cancel")
    public Map<String, Object> cancelOrder(HttpServletRequest request, @PathVariable Long id) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT order_no,status FROM ec_order WHERE id=? AND user_id=?", id, userId);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        String orderNo = String.valueOf(rows.get(0).get("order_no"));
        String status = String.valueOf(rows.get(0).get("status"));
        boolean reserved = "pending_payment".equals(status) || "pending".equals(status);

        try {
            tx.executeWithoutResult(s -> {
                if (reserved) {
                    // 待支付：只释放预扣库存，未扣过款
                    stockService.release(orderNo);
                } else if ("paid".equals(status)) {
                    // 已支付：库存已确认扣减，取消需回补
                    List<Map<String, Object>> items = jdbc.queryForList("SELECT product_id,quantity FROM ec_order_item WHERE order_id=?", id);
                    for (Map<String, Object> it : items) {
                        jdbc.update("UPDATE ec_product SET stock=stock+?, sales=sales-? WHERE id=?",
                                it.get("quantity"), it.get("quantity"), it.get("product_id"));
                    }
                    jdbc.update("UPDATE ec_payment SET status='refunded' WHERE order_no=?", orderNo);
                } else {
                    throw new IllegalStateException("当前订单状态不支持取消");
                }
                if (!stateMachine.transition(orderNo, "cancelled", "user", "用户主动取消")) {
                    throw new IllegalStateException("状态机拒绝取消转移");
                }
                jdbc.update("INSERT INTO ec_outbox(event_type,biz_no,payload,status) VALUES('ORDER_CANCELLED',?,?,'NEW')",
                        orderNo, "{\"reason\":\"user_cancel\"}");
            });
        } catch (IllegalStateException e) {
            return ApiResponse.fail(e.getMessage());
        }
        return ApiResponse.ok("订单已取消" + ("paid".equals(status) ? "，款项将原路退回" : ""));
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private static Long longVal(Object o) {
        if (o == null) return null;
        return Long.valueOf(String.valueOf(o));
    }
}
