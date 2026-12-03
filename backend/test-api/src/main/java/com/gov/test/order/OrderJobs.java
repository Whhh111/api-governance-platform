package com.gov.test.order;

import com.gov.test.mapper.ecommerce.OrderJobsMapper;
import com.gov.test.service.FlashSaleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 订单超时取消 + 本地消息表投递。
 * <p>
 * 超时未支付（15 分钟）自动取消并释放预扣库存；
 * 支付和关单事件随业务事务写入本地发件箱。
 */
@Component
public class OrderJobs {

    private static final Logger log = LoggerFactory.getLogger(OrderJobs.class);
    @Value("${app.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes = 15;

    private final OrderJobsMapper mapper;
    private final TransactionTemplate tx;
    private final OrderStateMachine stateMachine;
    private final StockService stockService;
    private final FlashSaleService flash;

    public OrderJobs(OrderJobsMapper mapper,
                     @Qualifier("ecommerceTx") TransactionTemplate tx,
                     OrderStateMachine stateMachine, StockService stockService, FlashSaleService flash) {
        this.mapper = mapper;
        this.tx = tx;
        this.stateMachine = stateMachine;
        this.stockService = stockService;
        this.flash = flash;
    }

    /** 每分钟扫描超时未支付订单：释放库存 + 状态机取消 */
    @Scheduled(fixedDelayString = "${app.order.close-scan-interval-ms:60000}", initialDelay = 30000)
    public void cancelExpiredOrders() {
        List<Map<String, Object>> rows = mapper.selectOrderCancelExpiredOrders(payTimeoutMinutes);
        for (Map<String, Object> r : rows) {
            String orderNo = String.valueOf(r.get("order_no"));
            try {
                tx.executeWithoutResult(st -> {
                    var eligible = mapper.selectEligible(orderNo, payTimeoutMinutes);
                    if (eligible.isEmpty()) return;
                    flash.releaseQuota(orderNo);
                    stockService.release(orderNo);
                    if (!stateMachine.transition(orderNo, "cancelled", "timeout-job", "超时" + payTimeoutMinutes + "分钟未支付自动取消")) {
                        throw new IllegalStateException("状态机拒绝转移: " + orderNo);
                    }
                    mapper.insertOutbox(orderNo, "{\"reason\":\"pay_timeout\"}");
                    log.info("[超时取消] 订单 {} 已自动取消并释放库存", orderNo);
                });
            } catch (Exception e) {
                log.warn("[超时取消] 订单 {} 处理失败: {}", orderNo, e.getMessage());
            }
        }
    }

}
