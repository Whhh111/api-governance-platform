package com.gov.commerce.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 履约域（logistics_center）：OMS 履约单 → WMS 出库单 → TMS 运单。
 * 守卫：未支付不允许发货；同一履约单只允许一个有效运单（uk_fulfill_active）。
 */
@Service
public class FulfillmentService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final ObjectMapper om = new ObjectMapper();
    private final OutboxService outbox;
    private final OrderService orderService;

    public FulfillmentService(JdbcTemplate jdbc, TransactionTemplate tx, Ids ids, OutboxService outbox, OrderService orderService) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.ids = ids;
        this.outbox = outbox;
        this.orderService = orderService;
    }

    private String json(Object o) {
        try { return om.writeValueAsString(o); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** OMS：按仓库拆履约单（一个订单可拆多单），履约单是物流域主单。 */
    public void allocateFromOrder(String orderNo) {
        Map<String, Object> order = jdbc.queryForMap(
                "SELECT order_no, receiver_snapshot, pay_status FROM shop_center.t_order WHERE order_no=?", orderNo);
        if (((Number) order.get("pay_status")).intValue() != 20) {
            throw new BizException("NOT_PAID", "未支付订单不允许进入履约分配（发货守卫）");
        }
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT oi.sku_id, oi.sku_snapshot, oi.quantity, (SELECT warehouse_id FROM inventory_center.t_inventory i WHERE i.sku_id=oi.sku_id ORDER BY i.available_qty DESC LIMIT 1) AS warehouse_id " +
                "FROM shop_center.t_order_item oi WHERE oi.order_no=?", orderNo);
        // 按仓库分组
        Map<Long, List<Map<String, Object>>> byWarehouse = new HashMap<>();
        for (Map<String, Object> it : items) {
            Object wh = it.get("warehouse_id");
            if (wh == null) continue;
            byWarehouse.computeIfAbsent(((Number) wh).longValue(), k -> new java.util.ArrayList<>()).add(it);
        }
        for (Map.Entry<Long, List<Map<String, Object>>> e : byWarehouse.entrySet()) {
            String fulfillNo = ids.fulfillNo();
            tx.executeWithoutResult(s -> {
                jdbc.update("INSERT INTO logistics_center.t_fulfillment_order (id, fulfill_no, order_no, tenant_id, warehouse_id, carrier_code, fulfill_status, allocate_time, receiver_snapshot, version) " +
                                "VALUES (?,?,?,0,?, 'SF', 10, ?, ?, 0)",
                        ids.nextId(), fulfillNo, orderNo, e.getKey(), Timestamp.valueOf(LocalDateTime.now()), order.get("receiver_snapshot"));
                for (Map<String, Object> it : e.getValue()) {
                    jdbc.update("INSERT INTO logistics_center.t_fulfillment_item (id, fulfill_no, order_item_id, sku_id, sku_snapshot, quantity) " +
                                    "VALUES (?,?,?,?,?,?)", ids.nextId(), fulfillNo, 0,
                            ((Number) it.get("sku_id")).longValue(), it.get("sku_snapshot"), ((Number) it.get("quantity")).intValue());
                }
                jdbc.update("INSERT INTO logistics_center.t_fulfillment_log (id, fulfill_no, from_status, to_status, operator, remark) VALUES (?,?,0,10,'oms','按仓自动分配')",
                        ids.nextId(), fulfillNo);
            });
            outbox.publish("FULFILL_ALLOCATED", fulfillNo, json(Map.of("orderNo", orderNo, "warehouseId", e.getKey())));
        }
        if (byWarehouse.isEmpty()) {
            ReconcileService.recordDiffStatic(jdbc, "INVENTORY", orderNo, "MISSING_LOCAL", "订单明细无可路由仓库", "库存记录缺失");
        }
    }

    /** WMS：履约单 → 出库单（状态 0→10→20 快进演示）+ 拣货任务；订单推进 30→40→50。 */
    public void processOutbound(String fulfillNo) {
        Map<String, Object> f = jdbc.queryForMap(
                "SELECT fulfill_no, order_no, warehouse_id FROM logistics_center.t_fulfillment_order WHERE fulfill_no=?", fulfillNo);
        // 守卫：订单必须已支付
        Integer payStatus = jdbc.queryForObject(
                "SELECT pay_status FROM shop_center.t_order WHERE order_no=?", Integer.class, f.get("order_no"));
        if (payStatus == null || payStatus != 20) {
            throw new BizException("NOT_PAID", "未支付订单不允许出库发货");
        }
        String orderNo = (String) f.get("order_no");
        String outboundNo = ids.outboundNo();
        tx.executeWithoutResult(s -> {
            jdbc.update("INSERT INTO logistics_center.t_outbound_order (id, outbound_no, fulfill_no, warehouse_id, wave_no, status, outbound_time) " +
                            "VALUES (?,?,?,?,?,20,?)", // 演示：待拣货→拣货中→已出库 快进
                    ids.nextId(), outboundNo, fulfillNo, f.get("warehouse_id"), "WAVE-" + outboundNo.substring(2, 14), Timestamp.valueOf(LocalDateTime.now()));
            List<Map<String, Object>> fitems = jdbc.queryForList(
                    "SELECT sku_id, quantity FROM logistics_center.t_fulfillment_item WHERE fulfill_no=?", fulfillNo);
            for (Map<String, Object> it : fitems) {
                Map<String, Object> loc;
                List<Map<String, Object>> locs = jdbc.queryForList(
                        "SELECT id, location_code FROM logistics_center.t_location WHERE warehouse_id=? AND type=1 LIMIT 1", f.get("warehouse_id"));
                loc = locs.isEmpty() ? Map.of("id", 0) : locs.get(0);
                jdbc.update("INSERT INTO logistics_center.t_outbound_item (id, outbound_no, sku_id, quantity, location_id, picked_qty) VALUES (?,?,?,?,?,?)",
                        ids.nextId(), outboundNo, ((Number) it.get("sku_id")).longValue(), ((Number) it.get("quantity")).intValue(),
                        ((Number) loc.get("id")).longValue(), ((Number) it.get("quantity")).intValue());
            }
            jdbc.update("INSERT INTO logistics_center.t_picking_task (id, task_no, outbound_no, picker_id, status, start_time, end_time) VALUES (?,?,?,?,20,?,?)",
                    ids.nextId(), ids.taskNo(), outboundNo, 9001, Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()));
            // 履约状态 10→30 已出库
            jdbc.update("UPDATE logistics_center.t_fulfillment_order SET fulfill_status=30, outbound_time=? WHERE fulfill_no=? AND fulfill_status=10",
                    Timestamp.valueOf(LocalDateTime.now()), fulfillNo);
            jdbc.update("INSERT INTO logistics_center.t_fulfillment_log (id, fulfill_no, from_status, to_status, operator, remark) VALUES (?,?,10,30,'wms','出库完成')",
                    ids.nextId(), fulfillNo);
        });
        // 订单推进：已分配→拣货中→已出库（CAS 幂等，重复消费不回退）
        orderService.transition(orderNo, 30, 40, "wms", "拣货完成 " + fulfillNo);
        orderService.transition(orderNo, 40, 50, "wms", "出库完成 " + fulfillNo);
        outbox.publish("OUTBOUND_DONE", outboundNo, json(Map.of("fulfillNo", fulfillNo)));
    }

    /** TMS：出库 → 运单 + 首条轨迹（已揽收）。运单唯一键 uk_fulfill_active 防重复创建。 */
    public void createWaybill(String fulfillNo) {
        List<Map<String, Object>> exist = jdbc.queryForList(
                "SELECT waybill_no FROM logistics_center.t_waybill WHERE fulfill_no=?", fulfillNo);
        if (!exist.isEmpty()) return; // 幂等：同一履约单只一个有效运单
        Map<String, Object> f = jdbc.queryForMap(
                "SELECT f.fulfill_no, f.order_no, f.warehouse_id, w.name AS wh_name, w.province AS wh_province, w.city AS wh_city " +
                "FROM logistics_center.t_fulfillment_order f LEFT JOIN logistics_center.t_warehouse w ON w.id=f.warehouse_id " +
                "WHERE f.fulfill_no=?", fulfillNo);
        Map<String, Object> order = jdbc.queryForMap(
                "SELECT receiver_snapshot, freight_amount FROM shop_center.t_order WHERE order_no=?", f.get("order_no"));
        String carrierCode = "SF";
        String waybillNo = ids.waybillNo(carrierCode);
        long estimatedFee = 1200; // 顺丰首重（演示固定，真实走 t_freight_rule 计算）
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        tx.executeWithoutResult(s -> {
            String senderAddr = String.valueOf(f.get("wh_province")) + String.valueOf(f.get("wh_city"));
            jdbc.update("INSERT INTO logistics_center.t_waybill (id, waybill_no, fulfill_no, order_no, carrier_code, sender_snapshot, receiver_snapshot, status, estimated_fee) " +
                            "VALUES (?,?,?,?,?,?,?,10,?)",
                    ids.nextId(), waybillNo, fulfillNo, f.get("order_no"), carrierCode,
                    json(Map.of("name", String.valueOf(f.get("wh_name")), "address", senderAddr)),
                    order.get("receiver_snapshot"), estimatedFee);
            insertTrack(waybillNo, 10, "快件已揽收", String.valueOf(f.get("wh_city")) + " · " + f.get("wh_name"), now);
            jdbc.update("INSERT INTO logistics_center.t_waybill_track_offset (id, waybill_no, last_track_time, last_sync_time) VALUES (?,?,?,?)",
                    ids.nextId(), waybillNo, now, now);
            // 运费账单（BMS）
            jdbc.update("INSERT INTO billing_center.t_freight_bill (id, bill_no, waybill_no, carrier_code, weight, volume, fee_amount, billing_status) " +
                            "VALUES (?,?,?,?,800,0,?,0)", ids.nextId(), "FB" + waybillNo.substring(2), waybillNo, carrierCode, estimatedFee);
            // 履约 30→40 运输中
            jdbc.update("UPDATE logistics_center.t_fulfillment_order SET fulfill_status=40 WHERE fulfill_no=? AND fulfill_status=30", fulfillNo);
            jdbc.update("INSERT INTO logistics_center.t_fulfillment_log (id, fulfill_no, from_status, to_status, operator, remark) VALUES (?,?,30,40,?,'运单创建，交接承运商')",
                    ids.nextId(), fulfillNo, carrierCode);
            jdbc.update("INSERT INTO logistics_center.t_carrier_request_log (id, carrier_code, api_name, biz_no, request_body, response_body, status, cost_ms) " +
                            "VALUES (?,?,?,?,?,?,0,180)", ids.nextId(), carrierCode, "createWaybill", fulfillNo,
                    "{\"fulfillNo\":\"" + fulfillNo + "\"}", "{\"waybillNo\":\"" + waybillNo + "\",\"result\":\"ok\"}");
        });
    }

    /** 轨迹推进（定时任务调用）：主状态只前进不回退。 */
    public void advanceTrack() {
        // 10 已揽收 → 20 运输中
        for (Map<String, Object> wb : jdbc.queryForList("SELECT waybill_no, fulfill_no, order_no FROM logistics_center.t_waybill WHERE status=10")) {
            String no = (String) wb.get("waybill_no");
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int n = jdbc.update("UPDATE logistics_center.t_waybill SET status=20 WHERE waybill_no=? AND status=10", no);
            if (n == 1) {
                insertTrack(no, 20, "快件运输中：干线到达上海转运中心", "上海市", now);
                onTrackAdvanced(wb);
            }
        }
        // 20 → 30 派送中
        for (Map<String, Object> wb : jdbc.queryForList("SELECT waybill_no, fulfill_no, order_no FROM logistics_center.t_waybill WHERE status=20")) {
            String no = (String) wb.get("waybill_no");
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int n = jdbc.update("UPDATE logistics_center.t_waybill SET status=30 WHERE waybill_no=? AND status=20", no);
            if (n == 1) {
                insertTrack(no, 30, "快件派送中：浦东新区张江营业点，快递员正在派件", "上海市浦东新区", now);
                onTrackAdvanced(wb);
            }
        }
        // 30 → 40 已签收
        for (Map<String, Object> wb : jdbc.queryForList("SELECT waybill_no, fulfill_no, order_no FROM logistics_center.t_waybill WHERE status=30")) {
            String no = (String) wb.get("waybill_no");
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int n = jdbc.update("UPDATE logistics_center.t_waybill SET status=40, actual_fee=estimated_fee WHERE waybill_no=? AND status=30", no);
            if (n == 1) {
                insertTrack(no, 40, "快件已签收：本人签收", "上海市浦东新区", now);
                jdbc.update("UPDATE logistics_center.t_waybill_track_offset SET last_track_time=?, last_sync_time=? WHERE waybill_no=?", now, now, no);
                String fulfillNo = (String) wb.get("fulfill_no");
                jdbc.update("UPDATE logistics_center.t_fulfillment_order SET fulfill_status=50, sign_time=? WHERE fulfill_no=? AND fulfill_status=40", now, fulfillNo);
                jdbc.update("INSERT INTO logistics_center.t_fulfillment_log (id, fulfill_no, from_status, to_status, operator, remark) VALUES (?,?,40,50,'SF','已签收')",
                        ids.nextId(), fulfillNo);
                // 订单 60 运输中 → 70 已签收，ship_status 20→30
                orderService.transition((String) wb.get("order_no"), 60, 70, "SF", "运单已签收");
                orderService.setShipStatus((String) wb.get("order_no"), 20, 30, "SF");
            }
        }
    }

    private void onTrackAdvanced(Map<String, Object> wb) {
        String orderNo = (String) wb.get("order_no");
        String fulfillNo = (String) wb.get("fulfill_no");
        // 履约 40 运输中（已在 createWaybill 置 40）；订单推进 50→60（若未到 60）
        orderService.transition(orderNo, 50, 60, "tms", "运单运输中 " + fulfillNo);
        orderService.setShipStatus(orderNo, 0, 20, "tms");
        jdbc.update("UPDATE logistics_center.t_waybill_track_offset SET last_track_time=NOW(), last_sync_time=NOW() WHERE waybill_no=?",
                wb.get("waybill_no"));
    }

    private void insertTrack(String waybillNo, int status, String desc, Object location, Timestamp time) {
        try {
            jdbc.update("INSERT INTO logistics_center.t_waybill_track (id, waybill_no, track_status, track_desc, location, track_time, raw_json) VALUES (?,?,?,?,?,?,?)",
                    ids.nextId(), waybillNo, status, desc, location == null ? "" : location.toString(), time,
                    json(Map.of("carrier", "SF", "status", status)));
        } catch (org.springframework.dao.DuplicateKeyException ignored) {
            // 轨迹唯一键去重（append-only 只插不改）
        }
    }
}
