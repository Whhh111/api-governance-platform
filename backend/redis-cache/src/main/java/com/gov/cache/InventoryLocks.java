package com.gov.cache;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class InventoryLocks {
    private static final Logger log = LoggerFactory.getLogger(InventoryLocks.class);
    private static final long WAIT_NANOS = TimeUnit.SECONDS.toNanos(2);

    private final ObjectProvider<RedissonClient> client;
    private final String keyPrefix;

    InventoryLocks(ObjectProvider<RedissonClient> client, String keyPrefix) {
        this.client = client;
        this.keyPrefix = keyPrefix + "inventory-lock:";
    }

    public void acquire(String scope, Collection<Long> ids) {
        if (ids.isEmpty()) return;
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("库存锁需要在数据库事务中获取");
        }

        List<RLock> acquired = new ArrayList<>();
        try {
            RedissonClient redisson = client.getObject();
            long deadline = System.nanoTime() + WAIT_NANOS;
            for (Long id : ids.stream().distinct().sorted().toList()) {
                RLock lock = redisson.getLock(keyPrefix + scope + ":" + id);
                long remaining = Math.max(0, deadline - System.nanoTime());
                if (!lock.tryLock(remaining, TimeUnit.NANOSECONDS)) {
                    throw new LockUnavailableException("库存操作繁忙，请重试", null);
                }
                acquired.add(lock);
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    unlock(acquired);
                }
            });
        } catch (InterruptedException e) {
            unlock(acquired);
            Thread.currentThread().interrupt();
            throw new LockUnavailableException("库存操作已中断，请重试", e);
        } catch (RedisException | BeansException e) {
            unlock(acquired);
            throw new LockUnavailableException("库存锁服务暂不可用，请重试", e);
        } catch (RuntimeException e) {
            unlock(acquired);
            throw e;
        }
    }

    private static void unlock(List<RLock> acquired) {
        for (int i = acquired.size() - 1; i >= 0; i--) {
            RLock lock = acquired.get(i);
            try {
                lock.unlock();
            } catch (RedisException | IllegalMonitorStateException e) {
                log.warn("释放库存锁 {} 失败", lock.getName(), e);
            }
        }
    }

    public static final class LockUnavailableException extends IllegalStateException {
        private LockUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
