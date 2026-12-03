package com.gov.commerce.service;

import com.gov.commerce.mapper.FulfillmentServiceMapper;
import com.gov.commerce.mapper.ReconcileServiceMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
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

    private final FulfillmentServiceMapper mapper;
    private final ReconcileServiceMapper reconcileMapper;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final ObjectMapper om = new ObjectMapper();
    private final OutboxService outbox;
    private final OrderService orderService;

    public FulfillmentService(FulfillmentServiceMapper mapper, ReconcileServiceMapper reconcileMapper,
                              TransactionTemplate tx, Ids ids, OutboxService outbox, OrderService orderService) {
        this.mapper = mapper;
        this.reconcileMapper = reconcileMapper;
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
        Map<String, Object> order = mapper.selectOrder(orderNo);
        if (((Number) order.get("pay_status")).intValue() != 20) {
            throw new BizException("NOT_PAID", "未支付订单不允许进入履约分配（发货守卫）");
        }
        List<Map<String, Object>> items = mapper.selectItems(orderNo);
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
                mapper.insertFulfillmentOrder(ids.nextId(), fulfillNo, orderNo, e.getKey(), Timestamp.valueOf(LocalDateTime.now()), order.get("receiver_snapshot"));
                for (Map<String, Object> it : e.getValue()) {
                    mapper.insertFulfillmentItem(ids.nextId(), fulfillNo, 0, ((Number) it.get("sku_id")).longValue(), it.get("sku_snapshot"), ((Number) it.get("quantity")).intValue());
                }
                mapper.insertFulfillmentLog(ids.nextId(), fulfillNo);
            });
            outbox.publish("FULFILL_ALLOCATED", fulfillNo, json(Map.of("orderNo", orderNo, "warehouseId", e.getKey())));
        }
        if (byWarehouse.isEmpty()) {
            ReconcileService.recordDiffStatic(reconcileMapper, "INVENTORY", orderNo, "MISSING_LOCAL", "订单明细无可路由仓库", "库存记录缺失");
        }
    }

    /** WMS：履约单 → 出库单（状态 0→10→20 快进演示）+ 拣货任务；订单推进 30→40→50。 */
    public void processOutbound(String fulfillNo) {
        Map<String, Object> f = mapper.selectFulfillmentOrderProcessOutbound(fulfillNo);
        // 守卫：订单必须已支付
        Integer payStatus = mapper.selectPayStatus(f.get("order_no"));
        if (payStatus == null || payStatus != 20) {
            throw new BizException("NOT_PAID", "未支付订单不允许出库发货");
        }
        String orderNo = (String) f.get("order_no");
        String outboundNo = ids.outboundNo();
        tx.executeWithoutResult(s -> {
            mapper.insertOutboundOrder(// 演示：待拣货→拣货中→已出库 快进
                    ids.nextId(), outboundNo, fulfillNo, f.get("warehouse_id"), "WAVE-" + outboundNo.substring(2, 14), Timestamp.valueOf(LocalDateTime.now()));
            List<Map<String, Object>> fitems = mapper.selectFitems(fulfillNo);
            for (Map<String, Object> it : fitems) {
                Map<String, Object> loc;
                List<Map<String, Object>> locs = mapper.selectLocs(f.get("warehouse_id"));
                loc = locs.isEmpty() ? Map.of("id", 0) : locs.get(0);
                mapper.insertOutboundItem(ids.nextId(), outboundNo, ((Number) it.get("sku_id")).longValue(), ((Number) it.get("quantity")).intValue(), ((Number) loc.get("id")).longValue());
            }
            mapper.insertPickingTask(ids.nextId(), ids.taskNo(), outboundNo, 9001, Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()));
            // 履约状态 10→30 已出库
            mapper.updateFulfillmentOrderFulfillStatus(Timestamp.valueOf(LocalDateTime.now()), fulfillNo);
            mapper.insertFulfillmentLog2(ids.nextId(), fulfillNo);
        });
        // 订单推进：已分配→拣货中→已出库（CAS 幂等，重复消费不回退）
        orderService.transition(orderNo, 30, 40, "wms", "拣货完成 " + fulfillNo);
        orderService.transition(orderNo, 40, 50, "wms", "出库完成 " + fulfillNo);
        outbox.publish("OUTBOUND_DONE", outboundNo, json(Map.of("fulfillNo", fulfillNo)));
    }

    /** TMS：出库 → 运单 + 首条轨迹（已揽收）。运单唯一键 uk_fulfill_active 防重复创建。 */
    public void createWaybill(String fulfillNo) {
        List<Map<String, Object>> exist = mapper.selectExist(fulfillNo);
        if (!exist.isEmpty()) return; // 幂等：同一履约单只一个有效运单
        Map<String, Object> f = mapper.selectFulfillmentOrderCreateWaybill(fulfillNo);
        Map<String, Object> order = mapper.selectOrder2(f.get("order_no"));
        String carrierCode = "SF";
        String waybillNo = ids.waybillNo(carrierCode);
        long estimatedFee = 1200; // 顺丰首重（演示固定，真实走 t_freight_rule 计算）
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        tx.executeWithoutResult(s -> {
            String senderAddr = String.valueOf(f.get("wh_province")) + String.valueOf(f.get("wh_city"));
            mapper.insertWaybill(ids.nextId(), waybillNo, fulfillNo, f.get("order_no"), carrierCode, json(Map.of("name", String.valueOf(f.get("wh_name")), "address", senderAddr)), order.get("receiver_snapshot"), estimatedFee);
            insertTrack(waybillNo, 10, "快件已揽收", String.valueOf(f.get("wh_city")) + " · " + f.get("wh_name"), now);
            mapper.insertWaybillTrackOffset(ids.nextId(), waybillNo, now);
            // 运费账单（BMS）
            mapper.insertFreightBill(ids.nextId(), "FB" + waybillNo.substring(2), waybillNo, carrierCode, estimatedFee);
            // 履约 30→40 运输中
            mapper.updateFulfillmentOrderFulfillStatus2(fulfillNo);
            mapper.insertFulfillmentLog3(ids.nextId(), fulfillNo, carrierCode);
            mapper.insertCarrierRequestLog(ids.nextId(), carrierCode, "createWaybill", fulfillNo, "{\"fulfillNo\":\"" + fulfillNo + "\"}", "{\"waybillNo\":\"" + waybillNo + "\",\"result\":\"ok\"}");
        });
    }

    /** 轨迹推进（定时任务调用）：主状态只前进不回退。 */
    public void advanceTrack() {
        // 10 已揽收 → 20 运输中
        for (Map<String, Object> wb : mapper.selectWaybillAdvanceTrack()) {
            String no = (String) wb.get("waybill_no");
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int n = mapper.updateWaybillStatus(no);
            if (n == 1) {
                insertTrack(no, 20, "快件运输中：干线到达上海转运中心", "上海市", now);
                onTrackAdvanced(wb);
            }
        }
        // 20 → 30 派送中
        for (Map<String, Object> wb : mapper.selectWaybillAdvanceTrack2()) {
            String no = (String) wb.get("waybill_no");
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int n = mapper.updateWaybillStatus2(no);
            if (n == 1) {
                insertTrack(no, 30, "快件派送中：浦东新区张江营业点，快递员正在派件", "上海市浦东新区", now);
                onTrackAdvanced(wb);
            }
        }
        // 30 → 40 已签收
        for (Map<String, Object> wb : mapper.selectWaybillAdvanceTrack3()) {
            String no = (String) wb.get("waybill_no");
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int n = mapper.updateWaybillStatus3(no);
            if (n == 1) {
                insertTrack(no, 40, "快件已签收：本人签收", "上海市浦东新区", now);
                mapper.updateWaybillTrackOffsetLastTrackTime(now, no);
                String fulfillNo = (String) wb.get("fulfill_no");
                mapper.updateFulfillmentOrderFulfillStatus3(now, fulfillNo);
                mapper.insertFulfillmentLog4(ids.nextId(), fulfillNo);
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
        mapper.updateWaybillTrackOffsetLastTrackTime2(wb.get("waybill_no"));
    }

    private void insertTrack(String waybillNo, int status, String desc, Object location, Timestamp time) {
        try {
            mapper.insertWaybillTrack(ids.nextId(), waybillNo, status, desc, location == null ? "" : location.toString(), time, json(Map.of("carrier", "SF", "status", status)));
        } catch (org.springframework.dao.DuplicateKeyException ignored) {
            // 轨迹唯一键去重（append-only 只插不改）
        }
    }
}
