package com.gov.test.controller;

import com.gov.test.mapper.ecommerce.EcommerceShopMapper;
import com.gov.test.common.ApiResponse;
import com.gov.test.order.OrderStateMachine;
import com.gov.test.order.PendingOrders;
import com.gov.test.order.StockService;
import com.gov.test.service.FlashSaleService;
import com.gov.test.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 电商前端交易接口：注册登录(JWT)、购物车、下单支付。
 */
@RestController
@RequestMapping("/ec/shop")
public class EcommerceShopController {

    @Value("${app.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes = 15;
    private final EcommerceShopMapper mapper;
    private final TransactionTemplate tx;
    private final JwtUtil jwtUtil;
    private final OrderStateMachine stateMachine;
    private final StockService stockService;
    private final PendingOrders pendingOrders;
    private final FlashSaleService flash;

    public EcommerceShopController(EcommerceShopMapper mapper,
                                   @Qualifier("ecommerceTx") TransactionTemplate tx,
                                   JwtUtil jwtUtil, OrderStateMachine stateMachine, StockService stockService,
                                   PendingOrders pendingOrders, FlashSaleService flash) {
        this.mapper = mapper;
        this.tx = tx;
        this.jwtUtil = jwtUtil;
        this.stateMachine = stateMachine;
        this.stockService = stockService;
        this.pendingOrders = pendingOrders;
        this.flash = flash;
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
        Integer exists = mapper.countUser(username);
        if (exists != null && exists > 0) return ApiResponse.fail("用户名已存在");

        try {
            return tx.execute(status -> {
                mapper.insertUser(username, nickname.isBlank() ? username : nickname, phone, password, city);
                Long id = mapper.lastInsertedId();
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("user", mapper.selectUser(id));
                data.put("token", jwtUtil.generate(id, username));
                return ApiResponse.ok("注册成功", data);
            });
        } catch (DuplicateKeyException e) {
            return ApiResponse.fail("用户名已存在");
        }
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        List<Map<String, Object>> rows = mapper.selectUserLogin(username, password);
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
        List<Map<String, Object>> rows = mapper.selectUserMe(userId);
        return ApiResponse.ok(rows.isEmpty() ? null : rows.get(0));
    }

    // ---------- 购物车 ----------

    @GetMapping("/cart")
    public Map<String, Object> cart(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = mapper.selectCart(userId);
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
        if (quantity <= 0) return ApiResponse.fail("商品数量必须大于 0");

        Map<String, Object> p = mapper.selectProductAddCart(productId);
        if (p == null || !"on_sale".equals(p.get("status"))) return ApiResponse.fail("商品已下架");
        int stock = ((Number) p.get("stock")).intValue();

        List<Map<String, Object>> exists = mapper.selectExists(userId, productId);
        if (!exists.isEmpty()) {
            long next = ((Number) exists.get(0).get("quantity")).longValue() + quantity;
            if (next > stock) return ApiResponse.fail("库存不足，当前库存 " + stock);
            mapper.updateCartQuantity((int) next, userId, productId);
        } else {
            if (quantity > stock) return ApiResponse.fail("库存不足，当前库存 " + stock);
            mapper.insertCart(userId, productId, quantity);
        }
        return ApiResponse.ok("已加入购物车");
    }

    @PutMapping("/cart/{id}")
    public Map<String, Object> updateCart(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        int quantity = Integer.parseInt(String.valueOf(body.get("quantity")));
        Map<String, Object> row = mapper.selectCartUpdateCart(id);
        if (quantity <= 0) {
            mapper.deleteCart(id);
            return ApiResponse.ok("已移除");
        }
        if (quantity > ((Number) row.get("stock")).intValue()) return ApiResponse.fail("库存不足");
        mapper.updateCartQuantity2(quantity, id);
        return ApiResponse.ok("已更新");
    }

    @DeleteMapping("/cart/{id}")
    public Map<String, Object> deleteCart(@PathVariable Long id) {
        mapper.deleteCart(id);
        return ApiResponse.ok("已删除");
    }

    @DeleteMapping("/cart")
    public Map<String, Object> clearCart(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        mapper.deleteCart2(userId);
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

        return tx.execute(status -> {
            stockService.lockCheckout(userId);
            List<Map<String, Object>> items = mapper.selectItems(userId);
            if (items.isEmpty()) return ApiResponse.fail("购物车是空的");

            Map<Object, List<Map<String, Object>>> byShop = new LinkedHashMap<>();
            Map<Object, BigDecimal> subtotalByShop = new HashMap<>();
            for (Map<String, Object> it : items) {
                if (!"on_sale".equals(it.get("status"))) {
                    return ApiResponse.fail("商品「" + it.get("name") + "」已下架，请先从购物车移除");
                }
                int qty = ((Number) it.get("quantity")).intValue();
                if (qty <= 0) return ApiResponse.fail("商品数量必须大于 0");
                int available = ((Number) it.get("stock")).intValue() - ((Number) it.get("locked_stock")).intValue();
                if (qty > available) {
                    return ApiResponse.fail("商品「" + it.get("name") + "」可售库存不足（剩余 " + available + "）");
                }
                BigDecimal price = (BigDecimal) it.get("price");
                Object shop = it.get("merchant_id");
                subtotalByShop.merge(shop, price.multiply(BigDecimal.valueOf(qty)), BigDecimal::add);
                byShop.computeIfAbsent(shop, ignored -> new ArrayList<>()).add(it);
            }

            String method = payMethod.isBlank() ? "alipay" : payMethod;
            var delivery = new PendingOrders.Delivery(receiver, receiverPhone, address, method);
            // A split checkout holds all product locks in the shared order before reserving each shop's lines.
            if (byShop.size() > 1) stockService.lockProducts(items);
            List<PendingOrders.Created> orders = new ArrayList<>(byShop.size());
            byShop.forEach((shop, lines) -> orders.add(pendingOrders.create(userId, lines, delivery, subtotalByShop.get(shop))));
            mapper.deleteCart2(userId);
            Object checkout = orders.size() == 1 ? orders.get(0) : Map.of("orders", orders);
            return ApiResponse.ok("下单成功，请在 " + payTimeoutMinutes + " 分钟内完成支付", checkout);
        });
    }

    /** 支付（模拟支付网关回调）：确认扣减库存 + 状态机转移 + 支付流水 + 本地消息表 */
    @PostMapping("/orders/pay")
    public Map<String, Object> pay(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long userId = (Long) request.getAttribute("currentUserId");
        String orderNo = str(body.get("orderNo"));
        if (orderNo.isBlank()) return ApiResponse.fail("订单号不能为空");

        return tx.execute(s -> {
            List<Map<String, Object>> rows = mapper.selectOrderPay(orderNo, userId);
            if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
            Map<String, Object> order = rows.get(0);
            String status = String.valueOf(order.get("status"));
            if ("paid".equals(status) || "shipped".equals(status) || "completed".equals(status)) {
                return ApiResponse.ok("订单已支付，请勿重复支付");
            }
            if (!"pending_payment".equals(status)) return ApiResponse.fail("当前订单状态不可支付（" + status + "）");
            if (Boolean.TRUE.equals(mapper.hasOrder(orderNo, payTimeoutMinutes))) {
                return ApiResponse.fail("订单支付已超时，请重新下单");
            }
            if (Boolean.TRUE.equals(mapper.hasPayment(orderNo))) {
                return ApiResponse.ok("订单已支付，请勿重复支付");
            }
            String payMethod = String.valueOf(order.get("pay_method"));
            BigDecimal payAmount = (BigDecimal) order.get("pay_amount");
            // 闸门二：确认扣减（RESERVE -> CONFIRM）
            stockService.confirm(orderNo);
            if (!stateMachine.transition(orderNo, "paid", "pay-callback", "支付成功，库存确认扣减")) {
                throw new IllegalStateException("状态机拒绝转移，可能已被取消或并发变更");
            }
            mapper.insertPayment(orderNo, userId, payAmount, payMethod, "TX" + orderNo, Timestamp.valueOf(LocalDateTime.now()));
            mapper.insertOutbox(orderNo, "{\"amount\":\"" + payAmount + "\"}");
            return ApiResponse.ok("支付成功", Map.of("orderNo", orderNo, "status", "paid"));
        });
    }

    @GetMapping("/orders")
    public Map<String, Object> myOrders(HttpServletRequest request,
                                        @RequestParam(required = false) String status) {
        Long userId = (Long) request.getAttribute("currentUserId");
        return ApiResponse.ok(mapper.listMyOrders(userId, status));
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> myOrder(HttpServletRequest request, @PathVariable Long id) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = mapper.selectOrderMyOrder(id, userId);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order", rows.get(0));
        data.put("items", mapper.selectOrderItemMyOrder(id));
        data.put("payment", mapper.selectPaymentMyOrder(rows.get(0).get("order_no")));
        return ApiResponse.ok(data);
    }

    @PostMapping("/orders/{id}/cancel")
    public Map<String, Object> cancelOrder(HttpServletRequest request, @PathVariable Long id) {
        return cancelOrRefund((Long) request.getAttribute("currentUserId"), id, false);
    }

    @PostMapping("/orders/{id}/refund")
    public Map<String, Object> refundOrder(HttpServletRequest request, @PathVariable Long id) {
        return cancelOrRefund((Long) request.getAttribute("currentUserId"), id, true);
    }

    private Map<String, Object> cancelOrRefund(Long userId, Long id, boolean refundOnly) {
        try {
            return tx.execute(s -> {
                List<Map<String, Object>> rows = mapper.selectOrderCancelOrder(id, userId);
                if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
                String orderNo = String.valueOf(rows.get(0).get("order_no"));
                String status = String.valueOf(rows.get(0).get("status"));
                boolean paid = "paid".equals(status);
                boolean reserved = "pending_payment".equals(status) || "pending".equals(status);
                if (refundOnly && !paid) {
                    if ("cancelled".equals(status) && Boolean.TRUE.equals(mapper.hasRefundedPayment(orderNo))) {
                        return ApiResponse.ok("订单已退款", Map.of("status", "refunded"));
                    }
                    return ApiResponse.fail("仅已付款、待发货的订单支持直接退款");
                }
                if (!reserved && !paid) {
                    throw new IllegalStateException("当前订单状态不支持取消");
                }
                flash.releaseQuota(orderNo);
                if (reserved) {
                    // 待支付：只释放预扣库存，未扣过款
                    stockService.release(orderNo);
                } else {
                    // 已支付：库存已确认扣减，取消需回补
                    int refunded = mapper.updatePaymentStatus(orderNo);
                    if (refundOnly && refunded == 0) throw new IllegalStateException("订单没有可退款的支付记录");
                    stockService.refund(mapper.selectItems2(id));
                }
                if (!stateMachine.transition(orderNo, "cancelled", "user", refundOnly ? "买家申请退款" : "用户主动取消")) {
                    throw new IllegalStateException("状态机拒绝取消转移");
                }
                mapper.insertOutbox2(orderNo, "{\"reason\":\"user_cancel\"}");
                if (refundOnly) return ApiResponse.ok("退款已处理", Map.of("status", "refunded"));
                return ApiResponse.ok("订单已取消" + (paid ? "，款项将原路退回" : ""));
            });
        } catch (IllegalStateException e) {
            return ApiResponse.fail(e.getMessage());
        }
    }

    @ExceptionHandler(IllegalStateException.class)
    Map<String, Object> invalidInventoryOperation(IllegalStateException error) {
        return ApiResponse.fail(error.getMessage());
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private static Long longVal(Object o) {
        if (o == null) return null;
        return Long.valueOf(String.valueOf(o));
    }
}
