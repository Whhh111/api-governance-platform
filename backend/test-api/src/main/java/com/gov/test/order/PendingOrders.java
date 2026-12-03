package com.gov.test.order;

import com.gov.biz.api.id.SnowflakeIds;
import com.gov.test.mapper.ecommerce.EcommerceShopMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class PendingOrders {
    public static final String FLASH_ORDER_PREFIX = "ECF";
    private final EcommerceShopMapper mapper;
    private final StockService stock;
    private final int paymentMinutes;
    private final SnowflakeIds orderIds;

    public PendingOrders(EcommerceShopMapper mapper, StockService stock,
                         @Value("${app.order.pay-timeout-minutes:15}") int paymentMinutes,
                         @Value("${app.order.snowflake-worker-id:2}") int workerId) {
        this.mapper = mapper;
        this.stock = stock;
        this.paymentMinutes = paymentMinutes;
        this.orderIds = new SnowflakeIds(workerId);
    }

    /** The caller owns the transaction so the order and stock reservation commit together. */
    public Created create(long userId, List<Map<String, Object>> items, Delivery delivery, BigDecimal amount) {
        return create("EC", userId, items, delivery, amount);
    }

    public Created createFlash(long userId, Map<String, Object> item, Delivery delivery, BigDecimal amount) {
        return create(FLASH_ORDER_PREFIX, userId, List.of(item), delivery, amount);
    }

    private Created create(String prefix, long userId, List<Map<String, Object>> items,
                           Delivery delivery, BigDecimal amount) {
        LocalDateTime now = LocalDateTime.now();
        String orderNo = prefix + orderIds.nextId();
        BigDecimal total = amount.setScale(2, RoundingMode.HALF_UP);
        stock.reserve(orderNo, items);
        mapper.insertOrder(orderNo, userId, total, delivery.method(), delivery.receiver(), delivery.phone(),
                delivery.address(), Timestamp.valueOf(now));
        for (Map<String, Object> item : items) {
            BigDecimal price = (BigDecimal) item.get("price");
            int quantity = ((Number) item.get("quantity")).intValue();
            BigDecimal subtotal = price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            mapper.insertOrderItem(orderNo, item.get("product_id"), item.get("name"), item.get("sku"),
                    price, quantity, subtotal);
        }
        return new Created(orderNo, total, "pending_payment",
                now.plusMinutes(paymentMinutes).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
    }

    public record Created(String orderNo, BigDecimal amount, String status, String payExpireAt) {}
    public record Delivery(String receiver, String phone, String address, String method) {}
}
