package com.gov.commerce.controller;

import com.gov.commerce.common.ApiResponse;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.service.AfterSaleService;
import com.gov.commerce.service.InventoryService;
import com.gov.commerce.service.OutboxService;
import com.gov.commerce.service.OrderService;
import com.gov.commerce.service.PaymentService;
import com.gov.commerce.service.ReconcileService;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/cm")
public class CommerceController {

    private final JdbcTemplate jdbc;
    private final OrderService orderService;
    private final PaymentService paymentService;
    private final InventoryService inventoryService;
    private final AfterSaleService afterSaleService;
    private final ReconcileService reconcileService;
    private final OutboxService outboxService;

    public CommerceController(JdbcTemplate jdbc, OrderService orderService, PaymentService paymentService,
                              InventoryService inventoryService, AfterSaleService afterSaleService,
                              ReconcileService reconcileService, OutboxService outboxService) {
        this.jdbc = jdbc;
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.inventoryService = inventoryService;
        this.afterSaleService = afterSaleService;
        this.reconcileService = reconcileService;
        this.outboxService = outboxService;
    }

    @ExceptionHandler(BizException.class)
    @ResponseStatus(HttpStatus.OK)
    public ApiResponse onBiz(BizException e) {
        return ApiResponse.fail(e.getMessage(), e.toMap());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse onBadJson(HttpMessageNotReadableException e) {
        return ApiResponse.fail("请求 JSON 格式错误");
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.OK)
    public ApiResponse onData(DataAccessException e) {
        return ApiResponse.fail("数据访问异常：" + rootMessage(e));
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse onAny(Exception e) {
        return ApiResponse.fail("系统异常：" + rootMessage(e));
    }

    private String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
    }

    private int limit(int v, int max) { return Math.max(1, Math.min(v, max)); }

    // ---------- C 端 ----------

    /** 商品+库存（下单用） */
    @GetMapping("/products")
    public ApiResponse products() {
        return ApiResponse.ok(jdbc.queryForList(
                "SELECT s.id AS sku_id, s.sku_code, s.spec_json, s.sale_price, sp.title AS spu_title, " +
                "i.warehouse_id, i.total_qty, i.locked_qty, i.safety_qty, i.available_qty " +
                "FROM shop_center.t_sku s " +
                "LEFT JOIN shop_center.t_spu sp ON sp.id=s.spu_id " +
                "LEFT JOIN inventory_center.t_inventory i ON i.sku_id=s.id " +
                "WHERE s.status=1 ORDER BY s.id"));
    }

    /** 下单（确认订单页提交；前端生成 Idempotency-Key 传 idempotencyKey 可选，演示以 orderNo 幂等） */
    @PostMapping("/checkout")
    public ApiResponse checkout(@RequestBody Map<String, Object> body) {
        long userId = ((Number) body.get("userId")).longValue();
        long addressId = ((Number) body.get("addressId")).longValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) body.get("items");
        return ApiResponse.ok(orderService.checkout(userId, addressId, items));
    }

    /** 模拟支付渠道回调（处理中轮询由前端做） */
    @PostMapping("/pay")
    public ApiResponse pay(@RequestBody Map<String, Object> body) {
        String orderNo = (String) body.get("orderNo");
        String channel = body.get("channel") == null ? "wxpay" : (String) body.get("channel");
        return ApiResponse.ok(paymentService.pay(orderNo, channel));
    }

    /** 模拟渠道支付失败回调：落原始报文 + CAS 关支付单，订单保持待支付，可重试或超时取消。 */
    @PostMapping("/pay/fail")
    public ApiResponse payFail(@RequestBody Map<String, Object> body) {
        String orderNo = (String) body.get("orderNo");
        String channel = body.get("channel") == null ? "wxpay" : (String) body.get("channel");
        String reason = body.get("reason") == null ? "渠道支付失败" : (String) body.get("reason");
        return ApiResponse.ok(paymentService.payFail(orderNo, channel, reason));
    }

    /** 用户确认收货：70 已签收 → 80 已完成（状态机唯一真相源）。 */
    @PostMapping("/orders/{orderNo}/confirm")
    public ApiResponse confirmOrder(@PathVariable String orderNo) {
        return ApiResponse.ok(orderService.confirmReceipt(orderNo));
    }

    @PostMapping("/orders/{orderNo}/cancel")
    public ApiResponse cancel(@PathVariable String orderNo, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body == null || body.get("reason") == null ? "用户取消" : (String) body.get("reason");
        return ApiResponse.ok(orderService.cancel(orderNo, reason, "user"));
    }

    @GetMapping("/orders")
    public ApiResponse orders(@RequestParam(required = false) Long userId,
                              @RequestParam(required = false) String orderNo,
                              @RequestParam(required = false) Integer orderStatus,
                              @RequestParam(required = false) Integer payStatus,
                              @RequestParam(required = false) Integer shipStatus,
                              @RequestParam(required = false) Integer afterSaleStatus,
                              @RequestParam(required = false) String abnormal,
                              @RequestParam(defaultValue = "1") int page,
                              @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(orderService.list(userId, orderNo, orderStatus, payStatus, shipStatus, afterSaleStatus, abnormal, page, size));
    }

    @GetMapping("/orders/{orderNo}")
    public ApiResponse orderDetail(@PathVariable String orderNo) {
        return ApiResponse.ok(orderService.detail(orderNo));
    }

    // ---------- 售后 ----------

    @PostMapping("/after-sales")
    public ApiResponse applyAfterSale(@RequestBody Map<String, Object> body) {
        String orderNo = (String) body.get("orderNo");
        long orderItemId = ((Number) body.get("orderItemId")).longValue();
        int type = ((Number) body.get("type")).intValue();
        String reason = (String) body.getOrDefault("reason", "");
        Long amount = body.get("amount") == null ? null : ((Number) body.get("amount")).longValue();
        return ApiResponse.ok(afterSaleService.apply(orderNo, orderItemId, type, reason, amount));
    }

    @PostMapping("/after-sales/{no}/audit")
    public ApiResponse audit(@PathVariable String no, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(afterSaleService.audit(no, Boolean.TRUE.equals(body.get("pass"))));
    }

    @PostMapping("/after-sales/{no}/return/receive")
    public ApiResponse receiveReturn(@PathVariable String no, @RequestBody Map<String, Object> body) {
        String waybillNo = (String) body.getOrDefault("waybillNo", "RT-WB-" + System.currentTimeMillis());
        return ApiResponse.ok(afterSaleService.receiveReturn(no, waybillNo));
    }

    @PostMapping("/after-sales/{no}/inspect")
    public ApiResponse inspect(@PathVariable String no, @RequestBody Map<String, Object> body) {
        int q = ((Number) body.get("qualifiedQty")).intValue();
        int uq = ((Number) body.get("unqualifiedQty")).intValue();
        return ApiResponse.ok(afterSaleService.inspect(no, q, uq));
    }

    @GetMapping("/after-sales")
    public ApiResponse afterSales(@RequestParam(required = false) Integer status,
                                  @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(afterSaleService.list(status, limit));
    }

    // ---------- 运营后台 ----------

    @GetMapping("/inventory")
    public ApiResponse inventory() {
        return ApiResponse.ok(inventoryService.listInventory());
    }

    @GetMapping("/inventory/flows")
    public ApiResponse flows(@RequestParam(required = false) Long skuId,
                             @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(inventoryService.listFlows(skuId, limit));
    }

    @GetMapping("/fulfillments")
    public ApiResponse fulfillments(@RequestParam(required = false) Integer status,
                                    @RequestParam(required = false) String abnormal,
                                    @RequestParam(defaultValue = "50") int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT f.*, w.name AS warehouse_name, c.carrier_name, o.pay_status, o.total_amount, " +
                "(SELECT COUNT(*) FROM logistics_center.t_outbound_order ob WHERE ob.fulfill_no=f.fulfill_no) AS outbound_count " +
                "FROM logistics_center.t_fulfillment_order f " +
                "LEFT JOIN logistics_center.t_warehouse w ON w.id=f.warehouse_id " +
                "LEFT JOIN logistics_center.t_carrier c ON c.carrier_code=f.carrier_code " +
                "LEFT JOIN shop_center.t_order o ON o.order_no=f.order_no WHERE 1=1 ");
        if (status != null) sql.append(" AND f.fulfill_status=").append(status);
        if (abnormal != null && !abnormal.isEmpty()) {
            sql.append(" AND ( (f.fulfill_status=0 AND f.create_time < DATE_SUB(NOW(), INTERVAL 1 HOUR)) " + // 待分配超时
                    "OR (f.fulfill_status=10 AND f.allocate_time < DATE_SUB(NOW(), INTERVAL 24 HOUR)) " +   // 已分配未出库
                    "OR (f.fulfill_status>=30 AND NOT EXISTS(SELECT 1 FROM logistics_center.t_waybill wb WHERE wb.fulfill_no=f.fulfill_no)) )"); // 出库无运单
        }
        sql.append(" ORDER BY f.id DESC LIMIT ").append(limit(limit, 100));
        return ApiResponse.ok(jdbc.queryForList(sql.toString()));
    }

    @GetMapping("/waybills")
    public ApiResponse waybills(@RequestParam(required = false) Integer status,
                                @RequestParam(defaultValue = "50") int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT wb.*, c.carrier_name, (SELECT COUNT(*) FROM logistics_center.t_waybill_track t WHERE t.waybill_no=wb.waybill_no) AS track_count " +
                "FROM logistics_center.t_waybill wb LEFT JOIN logistics_center.t_carrier c ON c.carrier_code=wb.carrier_code WHERE 1=1 ");
        if (status != null) sql.append(" AND wb.status=?");
        sql.append(" ORDER BY wb.id DESC LIMIT ?");
        Object[] args = status != null ? new Object[]{status, limit(limit, 100)} : new Object[]{limit(limit, 100)};
        return ApiResponse.ok(jdbc.queryForList(sql.toString(), args));
    }

    @GetMapping("/waybills/{waybillNo}")
    public ApiResponse waybillDetail(@PathVariable String waybillNo) {
        java.util.List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT wb.*, c.carrier_name FROM logistics_center.t_waybill wb " +
                "LEFT JOIN logistics_center.t_carrier c ON c.carrier_code=wb.carrier_code WHERE wb.waybill_no=?", waybillNo);
        if (rows.isEmpty()) return ApiResponse.fail("运单不存在：" + waybillNo);
        Map<String, Object> wb = rows.get(0);
        wb.put("tracks", jdbc.queryForList(
                "SELECT track_time, track_status, track_desc, location FROM logistics_center.t_waybill_track " +
                "WHERE waybill_no=? ORDER BY track_time DESC", waybillNo));
        try {
            wb.put("trackOffset", jdbc.queryForMap(
                    "SELECT last_track_time, last_sync_time FROM logistics_center.t_waybill_track_offset WHERE waybill_no=?", waybillNo));
        } catch (org.springframework.dao.EmptyResultDataAccessException ignored) {
            wb.put("trackOffset", null);
        }
        return ApiResponse.ok(wb);
    }

    @GetMapping("/payments")
    public ApiResponse payments(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(jdbc.queryForList(
                "SELECT p.*, (SELECT COUNT(*) FROM shop_center.t_payment_callback_log l WHERE l.channel_trade_no=p.channel_trade_no) AS callback_count " +
                "FROM shop_center.t_payment p ORDER BY p.id DESC LIMIT " + limit(limit, 100)));
    }

    @GetMapping("/carrier-logs")
    public ApiResponse carrierLogs(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(jdbc.queryForList(
                "SELECT * FROM logistics_center.t_carrier_request_log ORDER BY id DESC LIMIT " + limit(limit, 100)));
    }

    // ---------- 对账 ----------

    @PostMapping("/reconcile/run")
    public ApiResponse reconcileRun() {
        return ApiResponse.ok(reconcileService.run());
    }

    @GetMapping("/reconcile/summary")
    public ApiResponse reconcileSummary() {
        return ApiResponse.ok(reconcileService.summary());
    }

    @GetMapping("/reconcile/diffs")
    public ApiResponse reconcileDiffs(@RequestParam(required = false) Integer status,
                                      @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(reconcileService.diffs(status, limit));
    }

    @PostMapping("/reconcile/diffs/{id}/resolve")
    public ApiResponse resolveDiff(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        String remark = body == null || body.get("remark") == null ? "人工确认闭环" : (String) body.get("remark");
        return ApiResponse.ok(reconcileService.resolve(id, remark));
    }

    /** 自动补偿：扫描未闭环差异，按差异类型执行补偿。 */
    @PostMapping("/reconcile/auto-heal")
    public ApiResponse autoHeal() {
        return ApiResponse.ok(reconcileService.autoHeal());
    }

    // ---------- Outbox 事件 / 死信人工兜底 ----------

    @GetMapping("/events")
    public ApiResponse events(@RequestParam(required = false) Integer status,
                              @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(outboxService.events(status, limit));
    }

    @PostMapping("/events/{id}/retry")
    public ApiResponse retryEvent(@PathVariable long id) {
        return ApiResponse.ok(outboxService.retry(id));
    }

    @PostMapping("/events/{id}/ignore")
    public ApiResponse ignoreEvent(@PathVariable long id) {
        return ApiResponse.ok(outboxService.ignore(id));
    }
}
