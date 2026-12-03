package com.gov.commerce.service;

import com.gov.commerce.mapper.OutboxDispatcherMapper;
import com.gov.commerce.mapper.ReconcileServiceMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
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

    private final OutboxDispatcherMapper mapper;
    private final ReconcileServiceMapper reconcileMapper;
    private final OutboxService outbox;
    private final OrderService orderService;
    private final InventoryService inventory;
    private final FulfillmentService fulfillment;
    private final com.gov.commerce.common.Ids ids;
    private final TransactionTemplate tx;

    @Value("${app.outbox.retry-max:5}")
    private int retryMax;

    @Value("${app.payment.kafka.enabled:true}")
    private boolean paymentKafkaEnabled;

    @Value("${app.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes;

    public OutboxDispatcher(OutboxDispatcherMapper mapper, ReconcileServiceMapper reconcileMapper,
                            OutboxService outbox, OrderService orderService,
                            InventoryService inventory, FulfillmentService fulfillment, com.gov.commerce.common.Ids ids,
                            TransactionTemplate tx) {
        this.mapper = mapper;
        this.reconcileMapper = reconcileMapper;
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
        List<Map<String, Object>> events = mapper.selectLocalEvents(paymentKafkaEnabled);
        for (Map<String, Object> ev : events) {
            long id = ((Number) ev.get("id")).longValue();
            String type = (String) ev.get("event_type");
            String bizNo = (String) ev.get("biz_no");
            String eventNo = (String) ev.get("event_no");
            try {
                consume(type, bizNo, eventNo);
                outbox.markConsumed(id);
            } catch (Exception e) {
                recordFailure(id, type, bizNo, eventNo, mapper.selectRetryCount(id), e);
            }
        }
    }

    void recordFailure(long id, String type, String bizNo, String eventNo, int retryCount, Exception failure) {
        String reason = failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage();
        log.warn("[outbox] 事件 {}({}) 消费失败第 {} 次: {}", type, bizNo, retryCount + 1, reason);
        if (retryCount >= retryMax) {
            ReconcileService.recordDiffStatic(reconcileMapper, "EVENT", eventNo, "DEAD_LETTER",
                    type + "/" + bizNo, reason.substring(0, Math.min(200, reason.length())));
        }
        outbox.markFailed(id, retryCount, retryMax, 5);
    }

    private void consume(String type, String bizNo, String eventNo) {
        switch (type) {
            case "PAY_SUCCESS" -> onPaySuccess(bizNo, eventNo);
            case "FULFILL_ALLOCATED" -> fulfillment.processOutbound(bizNo);
            case "OUTBOUND_DONE" -> onOutboundDone(bizNo);
            default -> throw new IllegalStateException("未注册的事件类型：" + type);
        }
    }

    /** PAY_SUCCESS：订单状态推进 + 库存确认扣减 + OMS 按仓分配。 */
    void onPaySuccess(String orderNo, String eventNo) {
        // 已消费先返回（不进事务，避免无谓开销）
        Integer done = mapper.countDone(eventNo);
        if (done != null && done > 0) return;

        // 全部业务步骤 + 消费标记同一事务：任一步失败整体回滚，事件可被安全重试
        tx.executeWithoutResult(st -> {
            Map<String, Object> order = orderService.lockForPayment(orderNo);
            int status = ((Number) order.get("order_status")).intValue();
            if (status == 90) {
                ReconcileService.recordDiffStatic(reconcileMapper, "ORDER", orderNo, "STATUS",
                        "订单已取消", "收到支付成功事件");
                return;
            }
            if (status != 0) return;
            int payStatus = ((Number) order.get("pay_status")).intValue();
            if (payStatus < 20) orderService.setPayStatus(orderNo, payStatus, 20, "payment");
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
                mapper.insertEventConsume(ids.nextId(), eventNo, "order-cmd");
            } catch (DuplicateKeyException ignored) {
                // 并发下另一实例已消费，幂等返回
            }
        });
    }

    /** OUTBOUND_DONE：TMS 创建运单（订单推进由 WMS 出库与轨迹任务负责）。 */
    private void onOutboundDone(String outboundNo) {
        Map<String, Object> ob = mapper.selectOutboundOrderOnOutboundDone(outboundNo);
        fulfillment.createWaybill((String) ob.get("fulfill_no"));
    }

    /** 未支付超时自动取消。 */
    @Scheduled(fixedDelay = 30000)
    public void payTimeoutJob() {
        List<Map<String, Object>> orders = mapper.selectOrders(payTimeoutMinutes);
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

    /** 预扣锁定超时也走订单取消，复用支付检查和释放事务。 */
    @Scheduled(fixedDelay = 60000)
    public void lockTimeoutJob() {
        List<Map<String, Object>> locks = mapper.selectExpiredInventoryLocks(payTimeoutMinutes);
        for (Map<String, Object> l : locks) {
            try {
                orderService.cancel((String) l.get("order_no"), "库存预扣超时，系统自动取消", "lock-job");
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
