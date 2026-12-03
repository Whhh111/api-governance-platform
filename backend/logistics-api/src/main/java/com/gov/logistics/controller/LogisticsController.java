package com.gov.logistics.controller;

import com.gov.logistics.adapter.CarrierAdapter;
import com.gov.logistics.adapter.CarrierAdapterRegistry;
import com.gov.logistics.client.EcommerceClient;
import com.gov.logistics.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/lg")
public class LogisticsController {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final EcommerceClient ecommerceClient;
    private final CarrierAdapterRegistry adapterRegistry;

    public LogisticsController(JdbcTemplate jdbc, TransactionTemplate tx, EcommerceClient ecommerceClient,
                               CarrierAdapterRegistry adapterRegistry) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.ecommerceClient = ecommerceClient;
        this.adapterRegistry = adapterRegistry;
    }

    // ---------- 公开：承运商 / 发现信息 / 统计 ----------

    @GetMapping("/carriers")
    public Map<String, Object> carriers() {
        return ApiResponse.ok(jdbc.queryForList("SELECT * FROM lg_carrier WHERE status='enabled' ORDER BY id"));
    }

    @GetMapping("/discovery")
    public Map<String, Object> discovery() {
        return ApiResponse.ok(ecommerceClient.discoveryInfo());
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", jdbc.queryForObject("SELECT COUNT(*) FROM lg_shipment", Long.class));
        data.put("inTransit", jdbc.queryForObject("SELECT COUNT(*) FROM lg_shipment WHERE status IN ('created','picked_up','in_transit','out_for_delivery')", Long.class));
        data.put("delivered", jdbc.queryForObject("SELECT COUNT(*) FROM lg_shipment WHERE status IN ('delivered','signed')", Long.class));
        data.put("exception", jdbc.queryForObject("SELECT COUNT(*) FROM lg_shipment WHERE status='exception'", Long.class));
        data.put("pendingNotices", jdbc.queryForObject("SELECT COUNT(*) FROM lg_pickup_notice WHERE status='pending'", Long.class));
        data.put("statusDistribution", jdbc.queryForList("SELECT status,COUNT(*) AS cnt FROM lg_shipment GROUP BY status"));
        data.put("carrierDistribution", jdbc.queryForList("SELECT carrier_name,COUNT(*) AS cnt FROM lg_shipment GROUP BY carrier_name ORDER BY cnt DESC"));
        return ApiResponse.ok(data);
    }

    // ---------- 用户侧：发货 / 查询 / 确认收货 ----------

    @PostMapping("/shipments")
    public Map<String, Object> ship(HttpServletRequest request, @RequestBody Map<String, Object> body) {
        Long userId = (Long) request.getAttribute("currentUserId");
        String orderNo = str(body.get("orderNo"));
        String carrierCode = str(body.get("carrierCode"));
        if (orderNo.isBlank()) return ApiResponse.fail("订单号不能为空");

        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM lg_shipment WHERE order_no=?", Integer.class, orderNo);
        if (exists != null && exists > 0) return ApiResponse.fail("该订单已发货");

        List<Map<String, Object>> carriers = carrierCode.isBlank()
                ? jdbc.queryForList("SELECT * FROM lg_carrier WHERE status='enabled' ORDER BY id")
                : jdbc.queryForList("SELECT * FROM lg_carrier WHERE code=? AND status='enabled'", carrierCode);
        if (carriers.isEmpty()) return ApiResponse.fail("快递商不存在或已停用");
        Map<String, Object> carrier = carriers.get(0);

        Map<String, Object> order;
        try {
            order = ecommerceClient.findOrder(orderNo);
        } catch (Exception e) {
            return ApiResponse.fail("订单校验失败：" + e.getMessage());
        }
        if (order == null) return ApiResponse.fail("电商订单不存在：" + orderNo);
        // 发货守卫：只允许已支付订单发货（状态机唯一真相源）
        if (!"paid".equals(String.valueOf(order.get("status")))) {
            return ApiResponse.fail("订单当前状态为「" + order.get("status") + "」，未支付订单不允许发货");
        }

        return createShipment(orderNo, userId, null, carrier, order, null);
    }

    /** 内部：创建运单（供用户发货、商户通知取货后揽收共用），面单走承运商适配层 */
    private Map<String, Object> createShipment(String orderNo, Long userId, Long merchantId,
                                               Map<String, Object> carrier, Map<String, Object> order,
                                               Long noticeId) {
        String shipmentNo = "SH" + nowNum();
        CarrierAdapter adapter = adapterRegistry.get(str(carrier.get("code")));
        String receiver = order.get("receiver") == null ? "" : String.valueOf(order.get("receiver"));
        String address = order.get("address") == null ? "" : String.valueOf(order.get("address"));
        CarrierAdapter.Waybill waybill = adapter.createWaybill(orderNo, receiver, address, new BigDecimal("1.20"));
        String trackingNo = waybill.trackingNo();
        String carrierName = adapter.carrierName();
        final String sNo = shipmentNo, tNo = trackingNo;
        final Map<String, Object> o = order;
        final Long uid = userId, mid = merchantId, nid = noticeId;

        tx.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO lg_shipment(shipment_no,order_no,user_id,merchant_id,carrier_code,carrier_name,tracking_no,pickup_notice_id," +
                            "receiver,receiver_phone,address,status,current_node,current_location,estimated_delivery,weight_kg,freight,shipped_at) " +
                            "VALUES(?,?,?,?,?,?,?,?,?,?,?,'picked_up','快件已揽收，等待发运',?,?,?,?,?)",
                    sNo, orderNo, uid, mid, str(carrier.get("code")), carrierName, tNo, nid,
                    o.get("receiver"), o.get("receiver_phone"), o.get("address"),
                    "始发地集散中心",
                    Timestamp.valueOf(LocalDateTime.now().plusHours(waybill.etaHours())),
                    new BigDecimal("1.20"), waybill.freight(), Timestamp.valueOf(LocalDateTime.now()));
            Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
            addTrack(id, tNo, "picked_up", "快递员已上门取货，快件已揽收", "始发地网点", carrierName);
            addTrack(id, tNo, "created", "运单已创建，等待揽收", "始发地网点", "系统");
        });

        // 回写电商订单物流信息（通过服务发现）
        try {
            ecommerceClient.updateOrderLogistics(orderNo, shipmentNo, trackingNo);
        } catch (Exception ignored) { }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shipmentNo", shipmentNo);
        data.put("trackingNo", trackingNo);
        data.put("carrierName", carrier.get("name"));
        return ApiResponse.ok("发货成功", data);
    }

    @GetMapping("/my/shipments")
    public Map<String, Object> myShipments(HttpServletRequest request,
                                           @RequestParam(required = false) String status) {
        Long userId = (Long) request.getAttribute("currentUserId");
        StringBuilder sql = new StringBuilder("SELECT * FROM lg_shipment WHERE user_id=? ");
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if (status != null && !status.isBlank()) { sql.append("AND status=? "); args.add(status); }
        sql.append("ORDER BY id DESC LIMIT 100");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    @GetMapping("/shipments/{id}")
    public Map<String, Object> shipment(HttpServletRequest request, @PathVariable Long id) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=? AND user_id=?", id, userId);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        return ApiResponse.ok(fullShipment(rows.get(0)));
    }

    @GetMapping("/shipments/by-order/{orderNo}")
    public Map<String, Object> byOrder(HttpServletRequest request, @PathVariable String orderNo) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE order_no=? AND user_id=?", orderNo, userId);
        if (rows.isEmpty()) return ApiResponse.ok(null);
        return ApiResponse.ok(fullShipment(rows.get(0)));
    }

    @GetMapping("/tracking/{trackingNo}")
    public Map<String, Object> tracking(HttpServletRequest request, @PathVariable String trackingNo) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE tracking_no=? AND user_id=?", trackingNo, userId);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        return ApiResponse.ok(fullShipment(rows.get(0)));
    }

    /** 用户确认收货（联动电商订单状态） */
    @PostMapping("/shipments/{id}/confirm")
    public Map<String, Object> confirmReceipt(HttpServletRequest request, @PathVariable Long id,
                                              @RequestBody(required = false) Map<String, Object> body) {
        Long userId = (Long) request.getAttribute("currentUserId");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=? AND user_id=?", id, userId);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        Map<String, Object> s = rows.get(0);
        if ("signed".equals(String.valueOf(s.get("status")))) return ApiResponse.fail("订单已确认收货");
        if (!"delivered".equals(String.valueOf(s.get("status"))) && !"out_for_delivery".equals(String.valueOf(s.get("status")))) {
            return ApiResponse.fail("快件尚未送达，暂不能确认收货");
        }
        String signer = body == null ? "" : str(body.get("signer"));
        final String who = signer.isBlank() ? "本人" : signer;
        final String trackingNo = String.valueOf(s.get("tracking_no"));
        final String orderNo = String.valueOf(s.get("order_no"));
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET status='signed', current_node='已签收', signer=?, signed_at=? WHERE id=?",
                    who, Timestamp.valueOf(LocalDateTime.now()), id);
            addTrack(id, trackingNo, "signed", "用户已确认收货，签收人：" + who, "收货地址所在地", "买家");
        });
        try {
            ecommerceClient.confirmOrder(orderNo);
        } catch (Exception ignored) { }
        return ApiResponse.ok("确认收货成功");
    }

    // ---------- 商户/物流侧：取货通知、位置与 ETA 更新、节点推进 ----------

    @GetMapping("/ops/pickup-notices")
    public Map<String, Object> pickupNotices(@RequestParam(required = false) String status) {
        StringBuilder sql = new StringBuilder("SELECT * FROM lg_pickup_notice WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) { sql.append("AND status=? "); args.add(status); }
        sql.append("ORDER BY id DESC LIMIT 100");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    /** 电商商户侧调用：通知物流取货 */
    @PostMapping("/ops/pickup-notices")
    public Map<String, Object> createNotice(@RequestBody Map<String, Object> body) {
        String orderNo = str(body.get("orderNo"));
        if (orderNo.isBlank()) return ApiResponse.fail("订单号不能为空");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM lg_pickup_notice WHERE order_no=? AND status IN ('pending','accepted')", Integer.class, orderNo);
        if (exists != null && exists > 0) return ApiResponse.fail("该订单已有待处理取货通知");

        String noticeNo = "PN" + nowNum();
        jdbc.update("INSERT INTO lg_pickup_notice(notice_no,order_no,merchant_id,carrier_code,warehouse_name,pickup_address," +
                        "contact_name,contact_phone,expect_pickup_at,remark,status) VALUES(?,?,?,?,?,?,?,?,?,?,'pending')",
                noticeNo, orderNo, longVal(body.get("merchantId")), str(body.get("carrierCode")),
                str(body.get("warehouseName")), str(body.get("pickupAddress")),
                str(body.get("contactName")), str(body.get("contactPhone")),
                parseTime(body.get("expectPickupAt")), str(body.get("remark")));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("noticeNo", noticeNo);
        return ApiResponse.ok("已通知物流上门取货", data);
    }

    /** 物流侧受理取货通知 */
    @PostMapping("/ops/pickup-notices/{id}/accept")
    public Map<String, Object> acceptNotice(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_pickup_notice WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("通知不存在");
        if (!"pending".equals(String.valueOf(rows.get(0).get("status")))) return ApiResponse.fail("该通知已处理");
        jdbc.update("UPDATE lg_pickup_notice SET status='accepted', accepted_at=? WHERE id=?", Timestamp.valueOf(LocalDateTime.now()), id);
        return ApiResponse.ok("已受理取货通知");
    }

    /** 物流侧上门取货 → 生成运单 */
    @PostMapping("/ops/pickup-notices/{id}/pickup")
    public Map<String, Object> pickup(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_pickup_notice WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("通知不存在");
        Map<String, Object> n = rows.get(0);
        if ("picked_up".equals(String.valueOf(n.get("status")))) return ApiResponse.fail("该通知已完成取货");

        Map<String, Object> order;
        try { order = ecommerceClient.findOrder(String.valueOf(n.get("order_no"))); }
        catch (Exception e) { return ApiResponse.fail("订单校验失败：" + e.getMessage()); }
        if (order == null) return ApiResponse.fail("电商订单不存在");

        String code = str(n.get("carrier_code"));
        List<Map<String, Object>> carriers = code.isBlank()
                ? jdbc.queryForList("SELECT * FROM lg_carrier WHERE status='enabled' ORDER BY id")
                : jdbc.queryForList("SELECT * FROM lg_carrier WHERE code=? AND status='enabled'", code);
        if (carriers.isEmpty()) return ApiResponse.fail("快递商不存在");

        Long userId = order.get("user_id") == null ? 0L : ((Number) order.get("user_id")).longValue();
        Map<String, Object> result = createShipment(String.valueOf(n.get("order_no")), userId,
                n.get("merchant_id") == null ? null : ((Number) n.get("merchant_id")).longValue(),
                carriers.get(0), order, id);
        jdbc.update("UPDATE lg_pickup_notice SET status='picked_up', picked_up_at=? WHERE id=?",
                Timestamp.valueOf(LocalDateTime.now()), id);
        return result;
    }

    @GetMapping("/ops/shipments")
    public Map<String, Object> opsShipments(@RequestParam(required = false) String status,
                                            @RequestParam(required = false) Long merchantId) {
        StringBuilder sql = new StringBuilder("SELECT * FROM lg_shipment WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) { sql.append("AND status=? "); args.add(status); }
        if (merchantId != null) { sql.append("AND merchant_id=? "); args.add(merchantId); }
        sql.append("ORDER BY id DESC LIMIT 100");
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    /** 物流商户侧：更新商品当前位置 */
    @PutMapping("/ops/shipments/{id}/location")
    public Map<String, Object> updateLocation(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String location = str(body.get("location"));
        String node = str(body.get("currentNode"));
        if (location.isBlank()) return ApiResponse.fail("位置不能为空");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        Map<String, Object> s = rows.get(0);
        final String tNo = String.valueOf(s.get("tracking_no"));
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET current_location=?, current_node=? WHERE id=?",
                    location, node.isBlank() ? "快件到达 " + location : node, id);
            addTrack(id, tNo, "location_updated", "快件当前位置更新为：" + location, location, "物流商户");
        });
        return ApiResponse.ok("位置已更新");
    }

    /** 物流商户侧：更新预计配送时间 */
    @PutMapping("/ops/shipments/{id}/eta")
    public Map<String, Object> updateEta(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Timestamp eta = parseTime(body.get("estimatedDelivery"));
        if (eta == null) return ApiResponse.fail("预计配送时间不能为空");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        Map<String, Object> s = rows.get(0);
        final String tNo = String.valueOf(s.get("tracking_no"));
        final String etaText = eta.toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET estimated_delivery=? WHERE id=?", eta, id);
            addTrack(id, tNo, "eta_updated", "预计送达时间更新为 " + etaText, String.valueOf(s.get("current_location")), "物流商户");
        });
        return ApiResponse.ok("预计配送时间已更新");
    }

    /** 物流商户侧：推进节点 */
    @PostMapping("/ops/shipments/{id}/advance")
    public Map<String, Object> advance(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        Map<String, Object> s = rows.get(0);
        String status = String.valueOf(s.get("status"));
        String[] flow = { "picked_up", "in_transit", "out_for_delivery", "delivered" };
        int idx = Arrays.asList(flow).indexOf(status);
        if (idx < 0 || idx >= flow.length - 1) return ApiResponse.fail("运单已在最终节点或状态不允许推进");

        String next = flow[idx + 1];
        String[] descs = { "", "快件已发运，运输途中", "快件已到达配送站，正在派送", "快件已送达，等待买家确认收货" };
        String[] locations = { "", "区域转运中心", "目的地配送站", "收货地址所在地" };
        final String tNo = String.valueOf(s.get("tracking_no"));
        final String nextStatus = next;
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET status=?, current_node=?, current_location=?, delivered_at=? WHERE id=?",
                    nextStatus, descs[idx + 1], locations[idx + 1],
                    "delivered".equals(nextStatus) ? Timestamp.valueOf(LocalDateTime.now()) : null, id);
            addTrack(id, tNo, next.equals("in_transit") ? "departed" : next, descs[idx + 1], locations[idx + 1], "物流商户");
        });
        return ApiResponse.ok("物流节点已推进至：" + statusLabel(nextStatus));
    }

    /** 物流商户侧：异常上报 */
    @PostMapping("/ops/shipments/{id}/exception")
    public Map<String, Object> reportException(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String reason = str(body.get("reason"));
        if (reason.isBlank()) return ApiResponse.fail("异常原因不能为空");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        Map<String, Object> s = rows.get(0);
        final String tNo = String.valueOf(s.get("tracking_no"));
        tx.executeWithoutResult(st -> {
            jdbc.update("UPDATE lg_shipment SET status='exception', exception_reason=?, current_node=? WHERE id=?", reason, "物流异常：" + reason, id);
            addTrack(id, tNo, "exception", "物流异常：" + reason, String.valueOf(s.get("current_location")), "物流商户");
        });
        return ApiResponse.ok("异常已上报");
    }

    @GetMapping("/ops/shipments/{id}")
    public Map<String, Object> opsShipment(@PathVariable Long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM lg_shipment WHERE id=?", id);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在");
        return ApiResponse.ok(fullShipment(rows.get(0)));
    }

    // ---------- 内部方法 ----------

    private Map<String, Object> fullShipment(Map<String, Object> s) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shipment", s);
        data.put("tracking", jdbc.queryForList("SELECT * FROM lg_tracking WHERE shipment_id=? ORDER BY node_time DESC, id DESC", s.get("id")));
        return data;
    }

    private void addTrack(Long shipmentId, String trackingNo, String action, String desc, String location, String operator) {
        jdbc.update("INSERT INTO lg_tracking(shipment_id,tracking_no,node_time,location,action,description,operator) VALUES(?,?,?,?,?,?,?)",
                shipmentId, trackingNo, Timestamp.valueOf(LocalDateTime.now()), location, action, desc, operator);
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

    private static Long longVal(Object o) {
        if (o == null || String.valueOf(o).isBlank()) return null;
        try { return Long.valueOf(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    public static String statusLabel(String s) {
        Map<String, String> m = Map.of(
                "created", "已创建", "picked_up", "已揽收", "in_transit", "运输中",
                "out_for_delivery", "派送中", "delivered", "已送达", "signed", "已签收",
                "exception", "异常", "returned", "退回");
        return m.getOrDefault(s, s);
    }
}
