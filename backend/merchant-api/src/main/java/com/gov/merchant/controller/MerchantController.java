package com.gov.merchant.controller;

import com.gov.biz.api.dto.CarrierDTO;
import com.gov.biz.api.dto.EcOrderDTO;
import com.gov.biz.api.dto.PickupNoticeCreateDTO;
import com.gov.biz.api.dto.PickupNoticeDTO;
import com.gov.biz.api.dto.ShipmentDTO;
import com.gov.merchant.client.ServiceClient;
import com.gov.merchant.common.ApiResponse;
import com.gov.merchant.security.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/mc")
public class MerchantController {

    private final JdbcTemplate jdbc;
    private final JdbcTemplate ecJdbc;
    private final JwtUtil jwtUtil;
    private final ServiceClient serviceClient;

    public MerchantController(@Qualifier("merchantJdbc") JdbcTemplate jdbc,
                              @Qualifier("ecommerceJdbc") JdbcTemplate ecJdbc,
                              JwtUtil jwtUtil, ServiceClient serviceClient) {
        this.jdbc = jdbc;
        this.ecJdbc = ecJdbc;
        this.jwtUtil = jwtUtil;
        this.serviceClient = serviceClient;
    }

    // ---------- 认证 / 概览 ----------

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT a.id,a.username,a.real_name,a.role,a.merchant_id,m.shop_name,m.warehouse_name,m.pickup_address " +
                "FROM mc_account a JOIN mc_merchant m ON a.merchant_id=m.id WHERE a.username=? AND a.password=? AND a.status='active'",
                username, password);
        if (rows.isEmpty()) return ApiResponse.fail("账号或密码错误");
        Map<String, Object> account = rows.get(0);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("account", account);
        data.put("token", jwtUtil.generate(((Number) account.get("id")).longValue(), username,
                ((Number) account.get("merchant_id")).longValue()));
        return ApiResponse.ok("登录成功", data);
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("products", jdbc.queryForObject("SELECT COUNT(*) FROM mc_product WHERE merchant_id=?", Long.class, mid));
        data.put("onSale", jdbc.queryForObject("SELECT COUNT(*) FROM mc_product WHERE merchant_id=? AND status='on_sale'", Long.class, mid));
        data.put("pendingShip", jdbc.queryForObject("SELECT COUNT(*) FROM mc_order WHERE merchant_id=? AND status='pending_ship'", Long.class, mid));
        data.put("orders", jdbc.queryForObject("SELECT COUNT(*) FROM mc_order WHERE merchant_id=?", Long.class, mid));
        data.put("notices", jdbc.queryForObject("SELECT COUNT(*) FROM mc_delivery_notice WHERE merchant_id=?", Long.class, mid));
        data.put("pendingNotices", jdbc.queryForObject("SELECT COUNT(*) FROM mc_delivery_notice WHERE merchant_id=? AND status='pending'", Long.class, mid));
        data.put("gmv", jdbc.queryForObject("SELECT COALESCE(SUM(total_amount),0) FROM mc_order WHERE merchant_id=? AND status IN ('shipped','completed')", java.math.BigDecimal.class, mid));
        return ApiResponse.ok(data);
    }

    @GetMapping("/discovery")
    public Map<String, Object> discovery() {
        return ApiResponse.ok(serviceClient.discoveryInfo());
    }

    // ---------- 电商商户侧：商品 ----------

    @GetMapping("/products")
    public Map<String, Object> products(HttpServletRequest request,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String status) {
        Long mid = (Long) request.getAttribute("merchantId");
        StringBuilder sql = new StringBuilder("SELECT * FROM mc_product WHERE merchant_id=? ");
        List<Object> args = new ArrayList<>();
        args.add(mid);
        if (keyword != null && !keyword.isBlank()) { sql.append("AND name LIKE ? "); args.add("%" + keyword + "%"); }
        if (status != null && !status.isBlank()) { sql.append("AND status=? "); args.add(status); }
        sql.append("ORDER BY id LIMIT 200");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    /** 从电商库同步商品到商户台账 */
    @PostMapping("/products/sync")
    public Map<String, Object> syncProducts(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        List<Map<String, Object>> rows = ecJdbc.queryForList(
                "SELECT p.id,p.sku,p.name,p.brand,p.price,p.stock,p.sales,p.status,c.name AS category_name " +
                "FROM ec_product p LEFT JOIN ec_category c ON p.category_id=c.id");
        int n = 0;
        for (Map<String, Object> p : rows) {
            jdbc.update("INSERT INTO mc_product(merchant_id,product_id,sku,name,category_name,brand,price,stock,sales,status) " +
                            "VALUES(?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE name=VALUES(name),price=VALUES(price),stock=VALUES(stock),sales=VALUES(sales),status=VALUES(status)",
                    mid, p.get("id"), p.get("sku"), p.get("name"), p.get("category_name"), p.get("brand"),
                    p.get("price"), p.get("stock"), p.get("sales"), p.get("status"));
            n++;
        }
        log(request, "product", "sync", null, "同步电商商品 " + n + " 条");
        return ApiResponse.ok("已同步 " + n + " 个商品");
    }

    @PutMapping("/products/{id}")
    public Map<String, Object> updateProduct(HttpServletRequest request, @PathVariable Long id,
                                             @RequestBody Map<String, Object> body) {
        Long mid = (Long) request.getAttribute("merchantId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM mc_product WHERE id=? AND merchant_id=?", id, mid);
        if (rows.isEmpty()) return ApiResponse.fail("商品不存在");
        StringBuilder sql = new StringBuilder("UPDATE mc_product SET ");
        List<Object> args = new ArrayList<>();
        if (body.containsKey("price")) { sql.append("price=?, "); args.add(body.get("price")); }
        if (body.containsKey("stock")) { sql.append("stock=?, "); args.add(body.get("stock")); }
        if (body.containsKey("status")) { sql.append("status=?, "); args.add(body.get("status")); }
        if (args.isEmpty()) return ApiResponse.fail("没有要更新的字段");
        sql.setLength(sql.length() - 2);
        sql.append(" WHERE id=?"); args.add(id);
        jdbc.update(sql.toString(), args.toArray());
        log(request, "product", "update", String.valueOf(id), "更新商品信息 " + body);
        return ApiResponse.ok("商品已更新");
    }

    // ---------- 电商商户侧：订单 / 发货 ----------

    @GetMapping("/orders")
    public Map<String, Object> orders(HttpServletRequest request,
                                      @RequestParam(required = false) String status) {
        Long mid = (Long) request.getAttribute("merchantId");
        StringBuilder sql = new StringBuilder("SELECT * FROM mc_order WHERE merchant_id=? ");
        List<Object> args = new ArrayList<>();
        args.add(mid);
        if (status != null && !status.isBlank()) { sql.append("AND status=? "); args.add(status); }
        sql.append("ORDER BY id DESC LIMIT 200");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    /** 从 test-api 同步订单台账（Dubbo RPC） */
    @PostMapping("/orders/sync")
    public Map<String, Object> syncOrders(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        List<EcOrderDTO> remote;
        try { remote = serviceClient.ecommerceOrders(); }
        catch (Exception e) { return ApiResponse.fail("订单服务调用失败：" + e.getMessage()); }
        if (remote == null) return ApiResponse.fail("订单服务返回格式异常");

        int n = 0;
        for (EcOrderDTO r : remote) {
            String localStatus = switch (str(r.getStatus())) {
                case "paid", "pending" -> "pending_ship";
                case "shipped" -> "shipped";
                case "completed" -> "completed";
                case "cancelled" -> "cancelled";
                case "refunding" -> "refunding";
                default -> "pending_ship";
            };
            jdbc.update("INSERT INTO mc_order(merchant_id,order_no,user_id,buyer_name,total_amount,status,receiver,address,order_time) " +
                            "VALUES(?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE status=VALUES(status),total_amount=VALUES(total_amount)",
                    mid, r.getOrderNo(), r.getUserId(), r.getBuyerName(), r.getTotalAmount(),
                    localStatus, r.getReceiver(), r.getAddress(), r.getCreatedAt());
            n++;
        }
        log(request, "order", "sync", null, "同步电商订单 " + n + " 条");
        return ApiResponse.ok("已同步 " + n + " 笔订单");
    }

    /** 电商商户通知物流上门取货（Dubbo RPC） */
    @PostMapping("/delivery-notices")
    public Map<String, Object> createNotice(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long mid = (Long) request.getAttribute("merchantId");
        String orderNo = str(body.get("orderNo"));
        if (orderNo.isBlank()) return ApiResponse.fail("订单号不能为空");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM mc_delivery_notice WHERE order_no=? AND status IN ('pending','accepted')", Integer.class, orderNo);
        if (exists != null && exists > 0) return ApiResponse.fail("该订单已有待处理取货通知");

        Map<String, Object> merchant = merchantInfo(mid);
        String noticeNo = "DN" + nowNum();
        String carrierCode = str(body.get("carrierCode"));
        String carrierName = "";
        if (!carrierCode.isBlank()) {
            try {
                for (CarrierDTO c : serviceClient.carriers()) {
                    if (carrierCode.equals(c.getCode())) { carrierName = str(c.getName()); break; }
                }
            } catch (Exception ignored) { }
        }
        final String cn = carrierName;
        String warehouse = str(body.get("warehouseName"));
        if (warehouse.isBlank()) warehouse = str(merchant.get("warehouse_name"));
        String address = str(body.get("pickupAddress"));
        if (address.isBlank()) address = str(merchant.get("pickup_address"));

        // 通过 Dubbo 调物流服务创建取货通知
        PickupNoticeCreateDTO dto = new PickupNoticeCreateDTO();
        dto.setOrderNo(orderNo);
        dto.setMerchantId(mid);
        dto.setCarrierCode(carrierCode);
        dto.setWarehouseName(warehouse);
        dto.setPickupAddress(address);
        dto.setContactName(str(body.get("contactName")));
        dto.setContactPhone(str(body.get("contactPhone")));
        dto.setExpectPickupAt(str(body.get("expectPickupAt")));
        dto.setRemark(str(body.get("remark")));

        String logisticsNoticeNo = null;
        try {
            PickupNoticeDTO created = serviceClient.createPickupNotice(dto);
            logisticsNoticeNo = created == null ? null : created.getNoticeNo();
        } catch (Exception e) {
            return ApiResponse.fail("通知物流失败：" + e.getMessage());
        }

        jdbc.update("INSERT INTO mc_delivery_notice(notice_no,merchant_id,order_no,carrier_code,carrier_name,warehouse_name," +
                        "pickup_address,contact_name,contact_phone,expect_pickup_at,remark,status,logistics_notice_no,operator) " +
                        "VALUES(?,?,?,?,?,?,?,?,?,?,?,'pending',?,?)",
                noticeNo, mid, orderNo, carrierCode, cn, warehouse, address,
                str(body.get("contactName")), str(body.get("contactPhone")),
                parseTime(body.get("expectPickupAt")), str(body.get("remark")), logisticsNoticeNo,
                request.getAttribute("username"));
        log(request, "notice", "create", noticeNo, "通知物流上门取货，订单 " + orderNo);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("noticeNo", noticeNo);
        data.put("logisticsNoticeNo", logisticsNoticeNo);
        return ApiResponse.ok("已通知物流上门取货", data);
    }

    @GetMapping("/delivery-notices")
    public Map<String, Object> notices(HttpServletRequest request,
                                       @RequestParam(required = false) String status) {
        Long mid = (Long) request.getAttribute("merchantId");
        StringBuilder sql = new StringBuilder("SELECT * FROM mc_delivery_notice WHERE merchant_id=? ");
        List<Object> args = new ArrayList<>();
        args.add(mid);
        if (status != null && !status.isBlank()) { sql.append("AND status=? "); args.add(status); }
        sql.append("ORDER BY id DESC LIMIT 200");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @GetMapping("/carriers")
    public Map<String, Object> carriers() {
        try {
            return ApiResponse.ok(serviceClient.carriers());
        } catch (Exception e) {
            return ApiResponse.fail("承运商查询失败：" + e.getMessage());
        }
    }

    // ---------- 物流商户侧：运单 / 位置 / ETA / 节点 ----------

    @GetMapping("/logistics/shipments")
    public Map<String, Object> logisticsShipments(@RequestParam(required = false) String status) {
        try {
            return ApiResponse.ok(serviceClient.shipments(status));
        } catch (Exception e) { return ApiResponse.fail("物流服务调用失败：" + e.getMessage()); }
    }

    @GetMapping("/logistics/shipments/{id}")
    public Map<String, Object> logisticsShipment(@PathVariable Long id) {
        try {
            // 保持原契约：{ shipment, tracking }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("shipment", serviceClient.shipment(id));
            data.put("tracking", serviceClient.tracking(id));
            return ApiResponse.ok(data);
        } catch (Exception e) { return ApiResponse.fail("物流服务调用失败：" + e.getMessage()); }
    }

    @PutMapping("/logistics/shipments/{id}/location")
    public Map<String, Object> updateLocation(HttpServletRequest request, @PathVariable Long id,
                                              @RequestBody Map<String, Object> body) {
        try {
            ShipmentDTO d = serviceClient.updateLocation(id, str(body.get("location")), str(body.get("currentNode")));
            log(request, "logistics", "location", String.valueOf(id), "更新位置：" + body);
            return ApiResponse.ok("位置已更新", d);
        } catch (Exception e) { return ApiResponse.fail("更新失败：" + e.getMessage()); }
    }

    @PutMapping("/logistics/shipments/{id}/eta")
    public Map<String, Object> updateEta(HttpServletRequest request, @PathVariable Long id,
                                         @RequestBody Map<String, Object> body) {
        try {
            ShipmentDTO d = serviceClient.updateEta(id, str(body.get("estimatedDelivery")));
            log(request, "logistics", "eta", String.valueOf(id), "更新预计送达：" + body);
            return ApiResponse.ok("预计送达已更新", d);
        } catch (Exception e) { return ApiResponse.fail("更新失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/shipments/{id}/advance")
    public Map<String, Object> advance(HttpServletRequest request, @PathVariable Long id) {
        try {
            ShipmentDTO d = serviceClient.advance(id);
            log(request, "logistics", "advance", String.valueOf(id), "推进物流节点");
            return ApiResponse.ok("节点已推进", d);
        } catch (Exception e) { return ApiResponse.fail("推进失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/shipments/{id}/exception")
    public Map<String, Object> exception(HttpServletRequest request, @PathVariable Long id,
                                         @RequestBody Map<String, Object> body) {
        try {
            ShipmentDTO d = serviceClient.reportException(id, str(body.get("reason")));
            log(request, "logistics", "exception", String.valueOf(id), "异常上报：" + body);
            return ApiResponse.ok("异常已上报", d);
        } catch (Exception e) { return ApiResponse.fail("上报失败：" + e.getMessage()); }
    }

    @GetMapping("/logistics/pickup-notices")
    public Map<String, Object> pickupNotices(@RequestParam(required = false) String status) {
        try {
            return ApiResponse.ok(serviceClient.pickupNotices(status));
        } catch (Exception e) { return ApiResponse.fail("物流服务调用失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/pickup-notices/{id}/accept")
    public Map<String, Object> acceptNotice(HttpServletRequest request, @PathVariable Long id) {
        try {
            PickupNoticeDTO d = serviceClient.acceptNotice(id);
            log(request, "logistics", "accept", String.valueOf(id), "受理取货通知");
            return ApiResponse.ok("已受理", d);
        } catch (Exception e) { return ApiResponse.fail("受理失败：" + e.getMessage()); }
    }

    @PostMapping("/logistics/pickup-notices/{id}/pickup")
    public Map<String, Object> pickup(HttpServletRequest request, @PathVariable Long id) {
        try {
            ShipmentDTO d = serviceClient.pickupByNotice(id);
            log(request, "logistics", "pickup", String.valueOf(id), "上门取货并生成运单");
            return ApiResponse.ok("取货完成", d);
        } catch (Exception e) { return ApiResponse.fail("取货失败：" + e.getMessage()); }
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(HttpServletRequest request) {
        Long mid = (Long) request.getAttribute("merchantId");
        return ApiResponse.ok(jdbc.queryForList("SELECT * FROM mc_operation_log WHERE merchant_id=? ORDER BY id DESC LIMIT 100", mid));
    }

    // ---------- 内部方法 ----------

    private Map<String, Object> merchantInfo(Long mid) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM mc_merchant WHERE id=?", mid);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    private void log(HttpServletRequest request, String module, String action, String targetNo, String detail) {
        jdbc.update("INSERT INTO mc_operation_log(merchant_id,username,module,action,target_no,detail) VALUES(?,?,?,?,?,?)",
                request.getAttribute("merchantId"), request.getAttribute("username"), module, action, targetNo, detail);
    }

    private static Timestamp parseTime(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        String s = String.valueOf(o).trim().replace('T', ' ');
        if (s.length() == 10) s += " 00:00:00";
        if (s.length() == 16) s += ":00";
        try { return Timestamp.valueOf(s); } catch (Exception e) { return null; }
    }

    private static String nowNum() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", new Random().nextInt(1000));
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
}
