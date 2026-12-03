package com.gov.test.service;

import com.gov.test.mapper.ecommerce.FlashSaleMapper;
import com.gov.test.order.PendingOrders;
import com.gov.test.order.StockService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class FlashSaleService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final LocalTime OPEN = LocalTime.of(19, 0);
    private static final DefaultRedisScript<Long> RATE_LIMIT = new DefaultRedisScript<>("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') >= tonumber(ARGV[1])
               or tonumber(redis.call('GET', KEYS[2]) or '0') >= tonumber(ARGV[2]) then return 0 end
            if redis.call('INCR', KEYS[1]) == 1 then redis.call('PEXPIRE', KEYS[1], 5000) end
            if redis.call('INCR', KEYS[2]) == 1 then redis.call('PEXPIRE', KEYS[2], 1000) end
            return 1
            """, Long.class);

    private final FlashSaleMapper mapper;
    private final TransactionTemplate tx;
    private final PendingOrders orders;
    private final StockService stock;
    private final StringRedisTemplate redis;
    private final String ratePrefix;
    private final String userLimit;
    private final String globalLimit;

    public FlashSaleService(FlashSaleMapper mapper, @Qualifier("ecommerceTx") TransactionTemplate tx,
                            PendingOrders orders, StockService stock, StringRedisTemplate redis,
                            @Value("${app.redis.key-prefix:api-governance:v1:}") String keyPrefix,
                            @Value("${app.flash-sale.user-limit:5}") int userLimit,
                            @Value("${app.flash-sale.global-limit:100}") int globalLimit) {
        this.mapper = mapper;
        this.tx = tx;
        this.orders = orders;
        this.stock = stock;
        this.redis = redis;
        this.ratePrefix = keyPrefix + "flash:{submit}:";
        this.userLimit = Integer.toString(userLimit);
        this.globalLimit = Integer.toString(globalLimit);
    }

    public int openToday() {
        return open(ZonedDateTime.now(ZONE).toLocalDateTime());
    }

    int open(LocalDateTime now) {
        LocalDate day = now.toLocalDate();
        LocalDateTime starts = day.atTime(OPEN);
        if (now.isBefore(starts)) return 0;
        // An admin change waits for session creation and purchases already past the gate.
        return tx.execute(status -> Boolean.TRUE.equals(mapper.lockActivityEnabled())
                && mapper.createSession(day, starts, day.plusDays(1).atStartOfDay()) == 1
                ? mapper.snapshotOffers(day) : 0);
    }

    public Map<String, Object> activity() {
        ZonedDateTime now = ZonedDateTime.now(ZONE);
        LocalDate day = now.toLocalDate();
        var state = mapper.activityState(day);
        boolean enabled = state != null && state.enabled();
        if (enabled && !now.toLocalTime().isBefore(OPEN) && !state.sessionCreated()) {
            // A switch turned on after 19:00 can restore a session skipped by the scheduled job.
            open(now.toLocalDateTime());
            state = mapper.activityState(day);
            enabled = state != null && state.enabled();
        }
        return Map.of("saleDate", day.toString(), "serverTime", now.toInstant().toEpochMilli(),
                "startsAt", day.atTime(OPEN).atZone(ZONE).toInstant().toEpochMilli(),
                "endsAt", day.plusDays(1).atStartOfDay(ZONE).toInstant().toEpochMilli(),
                "enabled", enabled, "items", enabled ? mapper.listOffers(day, now.toLocalDateTime()) : List.of());
    }

    public Map<String, Object> buy(long userId, long offerId, PendingOrders.Delivery delivery) {
        limit(userId);
        Map<String, Object> offer = mapper.findOffer(offerId);
        if (offer == null) throw new IllegalStateException("该抢购商品不存在");
        LocalDate day = LocalDate.parse((String) offer.get("sale_date"));
        try {
            return tx.execute(status -> {
                stock.lockCheckout(userId);
                var existing = mapper.findOrder(day, userId);
                if (existing != null) return withReplay(existing, true);
                if (!Boolean.TRUE.equals(mapper.lockActivityEnabled())) {
                    throw new IllegalStateException("抢购活动已关闭");
                }

                LocalDateTime now = LocalDateTime.now(ZONE);
                if (!now.toLocalDate().equals(day) || now.toLocalTime().isBefore(OPEN)) {
                    throw new IllegalStateException("该场抢购已结束或尚未开始");
                }
                if (((Number) offer.get("available")).intValue() == 0
                        || !Boolean.TRUE.equals(mapper.lockProductEnabled(((Number) offer.get("product_id")).longValue(),
                        ((Number) offer.get("merchant_id")).longValue()))) {
                    throw new IllegalStateException("该商品已退出本场抢购");
                }
                if (mapper.reserveOffer(offerId, now) != 1) throw new IllegalStateException("抢购库存已售罄");
                BigDecimal price = (BigDecimal) offer.get("price");
                var item = Map.of("product_id", offer.get("product_id"), "name", offer.get("name"),
                        "sku", offer.get("sku"), "quantity", 1, "price", price);
                var order = orders.createFlash(userId, item, delivery, price);
                if (mapper.recordOrder(day, userId, offerId, order.orderNo()) != 1) {
                    throw new IllegalStateException("抢购订单创建失败，请重试");
                }
                return withReplay(mapper.findOrder(day, userId), false);
            });
        } catch (DuplicateKeyException conflict) {
            var existing = mapper.findOrder(day, userId);
            if (existing == null) throw conflict;
            return withReplay(existing, true);
        }
    }

    public void releaseQuota(String orderNo) {
        if (orderNo.startsWith(PendingOrders.FLASH_ORDER_PREFIX)) mapper.releaseOffer(orderNo);
    }

    private void limit(long userId) {
        try {
            Long allowed = redis.execute(RATE_LIMIT,
                    List.of(ratePrefix + "buyer:" + userId, ratePrefix + "global"), userLimit, globalLimit);
            if (!Long.valueOf(1).equals(allowed)) throw new RateLimited();
        } catch (DataAccessException e) {
            throw new IllegalStateException("抢购服务暂不可用，请稍后重试", e);
        }
    }

    private static Map<String, Object> withReplay(Map<String, Object> order, boolean replay) {
        var result = new HashMap<>(order);
        result.put("replayed", replay);
        return result;
    }

    public static final class RateLimited extends RuntimeException {}
}
