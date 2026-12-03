package com.gov.merchant.service;

import com.gov.cache.CatalogCacheKeys;
import com.gov.merchant.mapper.merchant.ProductCacheOutboxMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashMap;
import java.util.Map;

@Service
public class ProductCacheOutbox {
    private static final Logger log = LoggerFactory.getLogger(ProductCacheOutbox.class);
    private static final int BATCH_SIZE = 32;

    private final ProductCacheOutboxMapper mapper;
    private final StringRedisTemplate redis;
    private final TransactionTemplate deliveryTx;
    private final boolean enabled;
    private final String prefix;
    private final long delayMicros;

    public ProductCacheOutbox(ProductCacheOutboxMapper mapper, StringRedisTemplate redis,
                              @Qualifier("merchantTxManager") PlatformTransactionManager transactionManager,
                              @Value("${app.redis.enabled:true}") boolean enabled,
                              @Value("${app.redis.key-prefix:api-governance:v1:}") String prefix,
                              @Value("${app.redis.product-delete-delay-ms:750}") long delayMillis) {
        if (delayMillis <= 0) throw new IllegalArgumentException("商品缓存二次删除延迟必须为正数");
        this.mapper = mapper;
        this.redis = redis;
        this.enabled = enabled;
        this.prefix = prefix;
        this.delayMicros = Math.multiplyExact(delayMillis, 1000);
        this.deliveryTx = new TransactionTemplate(transactionManager);
        this.deliveryTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.deliveryTx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    /** 与商品更新共享商户侧 MySQL 事务。 */
    long enqueue(long productId) {
        if (!enabled) return 0;
        Map<String, Object> row = new HashMap<>();
        row.put("productId", productId);
        mapper.insert(row);
        return ((Number) row.get("id")).longValue();
    }

    /** 商品更新提交后立即尝试处理，未完成的任务留给后台轮询。 */
    public void tryImmediately(long eventId) {
        if (eventId == 0) return;
        try {
            deliver(eventId);
        } catch (RuntimeException e) {
            log.warn("商品缓存失效任务 {} 将由后台重试", eventId, e);
        }
    }

    @Scheduled(fixedDelayString = "${app.redis.product-delete-poll-ms:250}")
    public void poll() {
        if (!enabled) return;
        for (int count = 0; count < BATCH_SIZE; count++) {
            if (!deliver(null)) return;
        }
    }

    private boolean deliver(Long eventId) {
        return Boolean.TRUE.equals(deliveryTx.execute(status -> {
            var event = mapper.lockDue(eventId);
            if (event == null) return false;
            try {
                redis.delete(prefix + CatalogCacheKeys.product(event.productId()));
            } catch (DataAccessException e) {
                int delaySeconds = Math.min(30, 1 << event.retryCount());
                mapper.retry(event.id(), delaySeconds);
                log.warn("商品 {} 的缓存失效任务 {} 将在 {} 秒后重试", event.productId(), event.id(), delaySeconds);
                return true;
            }
            if (event.firstDone()) {
                mapper.complete(event.id());
            } else {
                mapper.scheduleSecond(event.id(), delayMicros);
            }
            return true;
        }));
    }
}
