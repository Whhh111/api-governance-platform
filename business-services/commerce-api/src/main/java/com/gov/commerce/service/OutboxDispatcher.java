package com.gov.commerce.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

/**
 * Outbox 消费器 + 后台任务：
 *  PAY_SUCCESS       → 订单已支付 + 库存确认扣减 + OMS 分配履约单
 *  FULFILL_ALLOCATED → WMS 出库
 *  OUTBOUND_DONE     → TMS 创建运单 + 订单已出库/运输中
 *  定时：未支付超时取消、预扣锁定超时释放、轨迹推进（揽收→运输→派送→签收）。
 */
@Component
public class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);

    private final JdbcTemplate jdbc;
    private final OutboxService outbox;
    private final OrderService orderService;
    private final InventoryService inventory;
    private final FulfillmentService fulfillment;
    private final com.gov.commerce.common.Ids ids;
    private final TransactionTemplate tx;
    private final ObjectMapper om = new ObjectMapper();

    @Value("${app.outbox.retry-max:5}")
    private int retryMax;

    @Value("${app.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes;

    public OutboxDispatcher(JdbcTemplate jdbc, OutboxService outbox, OrderService orderService,
                            InventoryService inventory, FulfillmentService fulfillment, com.gov.commerce.common.Ids ids,
                            TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.outbox = outbox;
        this.orderService = orderService;
        this.inventory = inventory;
        this.fulfillment = fulfillment;
        this.ids = ids;
        this.tx = tx;
    }

    /** 消费轮询：status=0 待投递 或 status=20 且到达 next_retry_time。 */
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:2000}")
    public void poll() {
        List<Map<String, Object>> events = jdbc.queryForList(
                "SELECT id, event_no, event_type, biz_no FROM shop_center.t_event_outbox " +
                "WHERE status=0 OR (status=20 AND next_retry_time IS NOT NULL AND next_retry_time <= NOW()) " +
                "ORDER BY id LIMIT 20");
        for (Map<String, Object> ev : events) {
            long id = ((Number) ev.get("id")).longValue();
            String type = (String) ev.get("event_type");
            String bizNo = (String) ev.get("biz_no");
            String eventNo = (String) ev.get("event_no");
            try {
                consume(type, bizNo, eventNo);
                outbox.markConsumed(id);
            } catch (DuplicateKeyException e) {
                outbox.markConsumed(id); // 消费幂等：已处理过
            } catch (Exception e) {
                int retryCount = jdbc.queryForObject(
                        "SELECT retry_count FROM shop_center.t_event_outbox WHERE id=?", Integer.class, id);
                log.warn("[outbox] 事件 {}({}) 消费失败第 {} 次: {}", type, bizNo, retryCount, e.getMessage());
                if (retryCount >= retryMax) {
                    // 重试耗尽 → 死信（status=40）+ 差异单，进入人工兜底
                    ReconcileService.recordDiffStatic(jdbc, "EVENT", eventNo, "DEAD_LETTER",
                            type + "/" + bizNo, e.getMessage() == null ? "消费失败" : e.getMessage().substring(0, Math.min(200, e.getMessage().length())));
                    log.error("[outbox] 事件 {}({}) 重试耗尽转死信，已登记对账差异", type, bizNo);
                }
                outbox.markFailed(id, retryCount, retryMax, 5);
            }
        }
    }

    private void consume(String type, String bizNo, String eventNo) {
        switch (type) {
            case "PAY_SUCCESS" -> onPaySuccess(bizNo, eventNo);
            case "FULFILL_ALLOCATED" -> fulfillment.processOutbound(bizNo);
            case "OUTBOUND_DONE" -> onOutboundDone(bizNo);
            default -> { /* 未知事件直接视为已消费 */ }
        }
    }

    /** PAY_SUCCESS：订单状态推进 + 库存确认扣减 + OMS 按仓分配。 */
    private void onPaySuccess(String orderNo, String eventNo) {
        // 已消费先返回（不进事务，避免无谓开销）
        Integer done = jdbc.queryForObject(
                "SELECT COUNT(*) FROM shop_center.t_event_consume WHERE event_no=? AND consumer='order-cmd'",
                Integer.class, eventNo);
        if (done != null && done > 0) return;

        // 全部业务步骤 + 消费标记同一事务：任一步失败整体回滚，事件可被安全重试
        tx.executeWithoutResult(st -> {
            orderService.setPayStatus(orderNo, 0, 20, "payment");
            // 支付成功但订单已取消的兜底（正常在 PaymentService 已拦截）
            Integer status = jdbc.queryForObject("SELECT order_status FROM shop_center.t_order WHERE order_no=?", Integer.class, orderNo);
            if (status != null && status == 90) return;
            orderService.transition(orderNo, 0, 10, "payment", "支付成功");
            // 2) 库存确认扣减（第二道闸门）
            inventory.confirm(orderNo);
            // 3) OMS 按仓分配（内部按仓拆履约单 → 发 FULFILL_ALLOCATED）
            fulfillment.allocateFromOrder(orderNo);
            // 4) 订单推进：已支付→待分配→已分配
            orderService.transition(orderNo, 10, 20, "oms", "OMS 分配履约单");
            orderService.transition(orderNo, 20, 30, "oms", "分仓分配完成");
            // 5) 业务全部成功后才落消费标记（唯一键兜底并发重复消费）
            try {
                jdbc.update("INSERT INTO shop_center.t_event_consume (id, event_no, consumer) VALUES (?,?,?)",
                        ids.nextId(), eventNo, "order-cmd");
            } catch (DuplicateKeyException ignored) {
                // 并发下另一实例已消费，幂等返回
            }
        });
    }

    /** OUTBOUND_DONE：TMS 创建运单（订单推进由 WMS 出库与轨迹任务负责）。 */
    private void onOutboundDone(String outboundNo) {
        Map<String, Object> ob = jdbc.queryForMap(
                "SELECT outbound_no, fulfill_no FROM logistics_center.t_outbound_order WHERE outbound_no=?", outboundNo);
        fulfillment.createWaybill((String) ob.get("fulfill_no"));
    }

    /** 未支付超时自动取消。 */
    @Scheduled(fixedDelay = 30000)
    public void payTimeoutJob() {
        List<Map<String, Object>> orders = jdbc.queryForList(
                "SELECT order_no FROM shop_center.t_order WHERE order_status=0 AND create_time < DATE_SUB(NOW(), INTERVAL ? MINUTE)",
                payTimeoutMinutes);
        for (Map<String, Object> o : orders) {
            String no = (String) o.get("order_no");
            try {
                orderService.cancel(no, "超时未支付，系统自动取消", "timeout-job");
                log.info("[timeout-job] 订单 {} 超时未支付已自动取消并释放库存", no);
            } catch (Exception e) {
                log.warn("[timeout-job] 订单 {} 自动取消失败: {}", no, e.getMessage());
            }
        }
    }

    /** 预扣锁定超时释放（CAS 抢占 status=0）。 */
    @Scheduled(fixedDelay = 60000)
    public void lockTimeoutJob() {
        List<Map<String, Object>> locks = jdbc.queryForList(
                "SELECT DISTINCT order_no FROM inventory_center.t_inventory_lock WHERE status=0 AND expire_time < NOW() LIMIT 200");
        for (Map<String, Object> l : locks) {
            try {
                inventory.release((String) l.get("order_no"));
                log.info("[lock-job] 订单 {} 预扣锁定超时已释放", l.get("order_no"));
            } catch (Exception e) {
                log.warn("[lock-job] 释放失败 order_no={}: {}", l.get("order_no"), e.getMessage());
            }
        }
    }

    /** 轨迹推进：揽收→运输中→派送中→签收（主状态只前进）。 */
    @Scheduled(fixedDelayString = "${app.track.advance-interval-ms:8000}")
    public void trackAdvanceJob() {
        fulfillment.advanceTrack();
    }
}
