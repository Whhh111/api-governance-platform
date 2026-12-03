package com.gov.commerce.service;

import com.gov.commerce.mapper.PaymentKafkaMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@ConditionalOnProperty(prefix = "app.payment.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentKafkaBridge {

    private static final Logger log = LoggerFactory.getLogger(PaymentKafkaBridge.class);
    private final PaymentKafkaMapper mapper;
    private final OutboxService outbox;
    private final OutboxDispatcher dispatcher;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate tx;
    private final String topic;

    public PaymentKafkaBridge(PaymentKafkaMapper mapper, OutboxService outbox, OutboxDispatcher dispatcher,
                              KafkaTemplate<String, String> kafka, TransactionTemplate tx,
                              @Value("${app.payment.kafka.topic}") String topic) {
        this.mapper = mapper;
        this.outbox = outbox;
        this.dispatcher = dispatcher;
        this.kafka = kafka;
        this.tx = tx;
        this.topic = topic;
    }

    @Scheduled(fixedDelayString = "${app.payment.kafka.poll-interval-ms:2000}")
    public void publishPending() {
        for (long id : mapper.listPublishableIds()) {
            if (!Boolean.TRUE.equals(tx.execute(status -> publishOne(id)))) return;
        }
    }

    private boolean publishOne(long id) {
        // 仅锁定发件箱这一行，支付回调和库存事务无需等待 Kafka。
        var event = mapper.lockPublishable(id);
        if (event == null) return true;
        try {
            kafka.send(topic, event.orderNo(), event.eventNo()).get(9, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("支付事件投递被中断", e);
        } catch (ExecutionException | TimeoutException | KafkaException e) {
            mapper.deferPublication(id);
            log.warn("支付事件 {} 暂未获得 Kafka 确认，将重试：{}", event.eventNo(), e.toString());
            return false;
        }
        outbox.markSent(id);
        return true;
    }

    @KafkaListener(topics = "${app.payment.kafka.topic}", groupId = "${app.payment.kafka.group}")
    public void onPayment(String eventNo) {
        try {
            tx.executeWithoutResult(status -> {
                var event = mapper.lockPaymentEvent(eventNo);
                if (event == null || !event.published()) return;
                dispatcher.onPaySuccess(event.orderNo(), event.eventNo());
                outbox.markConsumed(event.id());
            });
        } catch (RuntimeException failure) {
            // 消费事务已经回滚，持久化重试后才允许 Kafka 提交 offset。
            tx.executeWithoutResult(status -> {
                var event = mapper.lockPaymentEvent(eventNo);
                if (event == null || !event.published()) return;
                dispatcher.recordFailure(event.id(), "PAY_SUCCESS", event.orderNo(),
                        event.eventNo(), event.retryCount(), failure);
            });
        }
    }
}
