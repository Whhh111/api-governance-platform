package com.gov.logistics.service;

import com.gov.logistics.mapper.ShipmentOrderSyncMapper;
import com.gov.logistics.client.EcommerceClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ShipmentOrderSync {

    private static final Logger log = LoggerFactory.getLogger(ShipmentOrderSync.class);
    private final ShipmentOrderSyncMapper mapper;
    private final EcommerceClient ecommerce;

    public ShipmentOrderSync(ShipmentOrderSyncMapper mapper, EcommerceClient ecommerce) {
        this.mapper = mapper;
        this.ecommerce = ecommerce;
    }

    /** 与运单、首批轨迹同事务落库，订单号主键同时阻止并发创建两张运单。 */
    public void enqueueShipment(long shipmentId, String orderNo) {
        mapper.insertShipmentOrderSync(orderNo, shipmentId);
    }

    /** 老运单首次签收时也补发发货回调，始终先发货、后签收。 */
    public void enqueueReceipt(long shipmentId, String orderNo) {
        mapper.insertShipmentOrderSync2(orderNo, shipmentId);
        if (!Boolean.TRUE.equals(mapper.hasShipmentOrderSync(shipmentId))) {
            throw new IllegalStateException("该订单已关联其他运单，请核对后再确认收货");
        }
    }

    @Scheduled(fixedDelayString = "${app.order-sync.interval-ms:5000}", initialDelay = 5000)
    public void dispatchPending() {
        List<Long> ids = mapper.selectPendingShipmentIds();
        ids.forEach(this::dispatch);
    }

    /** 本地提交后可立即尝试。抢占有时限，进程退出后任务仍可重试。 */
    public void dispatch(long shipmentId) {
        try {
            dispatchClaimed(shipmentId);
        } catch (Exception e) {
            log.warn("运单 {} 的回写任务暂时无法执行：{}", shipmentId, e.getMessage());
        }
    }

    private void dispatchClaimed(long shipmentId) {
        int claimed = mapper.updateShipmentOrderSyncNextAttemptAt(shipmentId);
        if (claimed == 0) return;
        Map<String, Object> job = mapper.selectJob(shipmentId);
        int attempt = ((Number) job.get("attempts")).intValue();
        String orderNo = (String) job.get("order_no");
        try {
            if (!on(job, "shipped_synced")) {
                ecommerce.updateOrderLogistics(orderNo, (String) job.get("shipment_no"), (String) job.get("tracking_no"));
                mapper.updateShipmentOrderSyncShippedSynced(shipmentId);
            }
            if (on(job, "signed_requested") && !on(job, "signed_synced")) {
                ecommerce.confirmOrder(orderNo);
                mapper.updateShipmentOrderSyncSignedSynced(shipmentId);
            }
            mapper.updateShipmentOrderSyncAttempts(shipmentId, attempt);
        } catch (Exception e) {
            int delay = Math.min(300, 5 << Math.min(attempt - 1, 6));
            mapper.updateShipmentOrderSyncNextAttemptAt2(delay, shipmentId, attempt);
            log.warn("运单 {} 回写订单 {} 失败，将在 {} 秒后重试：{}", shipmentId, orderNo, delay, e.getMessage());
        }
    }

    private static boolean on(Map<String, Object> job, String key) {
        Object value = job.get(key);
        return value instanceof Boolean flag ? flag : ((Number) value).intValue() != 0;
    }
}
