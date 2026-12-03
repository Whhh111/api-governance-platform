package com.gov.test.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * outbox 事件由定时任务投递置 SENT，保证「支付成功/取消」事件不丢。
 */
@Component
public class OrderJobs {

    private static final Logger log = LoggerFactory.getLogger(OrderJobs.class);
    private static final int PAY_TIMEOUT_MINUTES = 15;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final OrderStateMachine stateMachine;
    private final StockService stockService;

    public OrderJobs(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc,
                     @Qualifier("ecommerceTx") TransactionTemplate tx,
                     OrderStateMachine stateMachine, StockService stockService) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.stateMachine = stateMachine;
        this.stockService = stockService;
    }

    /** 每分钟扫描超时未支付订单：释放库存 + 状态机取消 */
    @Scheduled(fixedDelay = 60000, initialDelay = 30000)
    public void cancelExpiredOrders() {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT order_no FROM ec_order WHERE status='pending_payment' " +
                "AND created_at < DATE_SUB(NOW(), INTERVAL ? MINUTE) LIMIT 50", PAY_TIMEOUT_MINUTES);
        for (Map<String, Object> r : rows) {
            String orderNo = String.valueOf(r.get("order_no"));
            try {
                tx.executeWithoutResult(st -> {
                    stockService.release(orderNo);
                    if (!stateMachine.transition(orderNo, "cancelled", "timeout-job", "超时" + PAY_TIMEOUT_MINUTES + "分钟未支付自动取消")) {
                        throw new IllegalStateException("状态机拒绝转移: " + orderNo);
                    }
                    jdbc.update("INSERT INTO ec_outbox(event_type,biz_no,payload,status) VALUES('ORDER_CANCELLED',?,?,'NEW')",
                            orderNo, "{\"reason\":\"pay_timeout\"}");
                });
                log.info("[超时取消] 订单 {} 已自动取消并释放库存", orderNo);
            } catch (Exception e) {
                log.warn("[超时取消] 订单 {} 处理失败: {}", orderNo, e.getMessage());
            }
        }
    }

    /** 每 10 秒投递本地消息表事件（无 MQ 场景下的兜底投递） */
    @Scheduled(fixedDelay = 10000, initialDelay = 20000)
    public void dispatchOutbox() {
        List<Map<String, Object>> events = jdbc.queryForList(
                "SELECT id,event_type,biz_no FROM ec_outbox WHERE status='NEW' ORDER BY id LIMIT 50");
        for (Map<String, Object> e : events) {
            long id = ((Number) e.get("id")).longValue();
            // 投递动作：本演示场景事件消费方为物流/商户域（已通过 Dubbo 同步链路消费），此处标记已投递保证事件可追溯
            jdbc.update("UPDATE ec_outbox SET status='SENT', sent_at=? WHERE id=? AND status='NEW'",
                    Timestamp.valueOf(LocalDateTime.now()), id);
        }
    }
}
