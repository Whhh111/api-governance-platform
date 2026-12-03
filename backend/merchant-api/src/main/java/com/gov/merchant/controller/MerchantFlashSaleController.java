package com.gov.merchant.controller;

import com.gov.merchant.common.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

@RestController
@RequestMapping("/mc/flash-sale")
class MerchantFlashSaleController {
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private static final ZoneId SALE_ZONE = ZoneId.of("Asia/Shanghai");
    private final JdbcTemplate jdbc;

    MerchantFlashSaleController(@Qualifier("merchantDataSource") DataSource source) {
        this.jdbc = new JdbcTemplate(source);
    }

    @GetMapping
    Map<String, Object> list(@RequestAttribute("merchantId") long merchantId) {
        return ApiResponse.ok(jdbc.queryForList("""
                SELECT p.id AS product_id, p.name, p.sku, p.price AS regular_price, p.status,
                       GREATEST(0,p.stock-p.locked_stock) AS available,
                       s.price AS flash_price, s.quantity, COALESCE(s.enabled,0) AS enabled
                  FROM ecommerce_demo.ec_product p
                  LEFT JOIN ecommerce_demo.ec_flash_setting s ON s.product_id=p.id AND s.merchant_id=p.merchant_id
                 WHERE p.merchant_id=? ORDER BY s.enabled DESC, p.id DESC
                """, merchantId));
    }

    @PutMapping("/{productId}")
    @Transactional("merchantTxManager")
    public Map<String, Object> save(@RequestAttribute("merchantId") long merchantId,
                                    @PathVariable long productId, @RequestBody Settings settings) {
        BigDecimal price = settings.price();
        Integer quantity = settings.quantity();
        if (price == null || price.signum() <= 0 || price.compareTo(MAX_PRICE) > 0
                || price.stripTrailingZeros().scale() > 2 || quantity == null || quantity <= 0
                || settings.enabled() == null) {
            return ApiResponse.fail("请填写有效的抢购价和正整数库存");
        }
        LocalDateTime now = LocalDateTime.now(SALE_ZONE);
        LocalDate day = now.toLocalDate();
        // Lock the session before saving, so opening the day cannot miss a concurrent settings change.
        boolean active = !jdbc.queryForList("""
                SELECT sale_date FROM ecommerce_demo.ec_flash_session
                WHERE sale_date=? AND starts_at<=? AND ends_at>? FOR SHARE
                """, LocalDate.class, day, now, now).isEmpty();
        int saved = jdbc.update("""
                INSERT INTO ecommerce_demo.ec_flash_setting (product_id, merchant_id, price, quantity, enabled)
                SELECT id, merchant_id, ?, ?, ? FROM ecommerce_demo.ec_product WHERE id=? AND merchant_id=?
                ON DUPLICATE KEY UPDATE price=VALUES(price), quantity=VALUES(quantity), enabled=VALUES(enabled)
                """, price, quantity, settings.enabled(), productId, merchantId);
        if (saved == 0 && !Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ecommerce_demo.ec_product WHERE id=? AND merchant_id=?)
                """, Boolean.class, productId, merchantId))) {
            return ApiResponse.fail("商品不存在或不属于本店");
        }
        if (active && settings.enabled()) {
            jdbc.update("""
                    INSERT IGNORE INTO ecommerce_demo.ec_flash_offer (sale_date, product_id, merchant_id, price, remaining)
                    SELECT ?, c.product_id, c.merchant_id, c.price, c.quantity
                    FROM ecommerce_demo.ec_flash_setting c
                    JOIN ecommerce_demo.ec_product p
                      ON p.id=c.product_id AND p.merchant_id=c.merchant_id AND p.status='on_sale'
                    JOIN merchant_demo.mc_merchant m ON m.id=c.merchant_id AND m.status='active'
                    WHERE c.product_id=? AND c.merchant_id=? AND c.enabled=TRUE
                    """, day, productId, merchantId);
        }
        return ApiResponse.ok("抢购设置已保存");
    }

    record Settings(BigDecimal price, Integer quantity, Boolean enabled) {}
}
