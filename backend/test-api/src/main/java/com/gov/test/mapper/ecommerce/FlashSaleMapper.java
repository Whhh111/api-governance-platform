package com.gov.test.mapper.ecommerce;

import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface FlashSaleMapper {

    @Select("""
            SELECT enabled, EXISTS(SELECT 1 FROM ec_flash_session WHERE sale_date=#{day}) AS session_created
            FROM ec_flash_activity_config WHERE id=1
            """)
    ActivityState activityState(@Param("day") LocalDate day);

    @Select("SELECT enabled FROM ec_flash_activity_config WHERE id=1 FOR SHARE")
    Boolean lockActivityEnabled();

    record ActivityState(boolean enabled, boolean sessionCreated) {}

    @Insert("""
            INSERT IGNORE INTO ec_flash_session (sale_date, starts_at, ends_at)
            VALUES (#{day}, #{starts}, #{ends})
            """)
    int createSession(@Param("day") LocalDate day, @Param("starts") LocalDateTime starts,
                      @Param("ends") LocalDateTime ends);

    @Insert("""
            INSERT INTO ec_flash_offer (sale_date, product_id, merchant_id, price, remaining)
            SELECT #{day}, c.product_id, c.merchant_id, c.price, c.quantity
              FROM ec_flash_setting c
              JOIN ec_product p ON p.id=c.product_id AND p.merchant_id=c.merchant_id AND p.status='on_sale'
              JOIN merchant_demo.mc_merchant m ON m.id=c.merchant_id AND m.status='active'
             WHERE c.enabled=TRUE
            """)
    int snapshotOffers(@Param("day") LocalDate day);

    @Select("""
            SELECT f.id, f.price, p.price AS regular_price, p.name, p.sku, p.id AS product_id,
                   c.name AS category_name, m.shop_name,
                   GREATEST(0, LEAST(f.remaining, p.stock-p.locked_stock)) AS available
              FROM ec_flash_session s
              JOIN ec_flash_offer f ON f.sale_date=s.sale_date
              JOIN ec_flash_setting cfs ON cfs.product_id=f.product_id AND cfs.merchant_id=f.merchant_id AND cfs.enabled=TRUE
              JOIN ec_product p ON p.id=f.product_id AND p.merchant_id=f.merchant_id AND p.status='on_sale'
              JOIN merchant_demo.mc_merchant m ON m.id=f.merchant_id AND m.status='active'
              LEFT JOIN ec_category c ON c.id=p.category_id
              JOIN ec_flash_activity_config cfg ON cfg.id=1 AND cfg.enabled=TRUE
             WHERE s.sale_date=#{day} AND s.starts_at<=#{now} AND s.ends_at>#{now}
             ORDER BY available>0 DESC, f.id
            """)
    List<Map<String, Object>> listOffers(@Param("day") LocalDate day, @Param("now") LocalDateTime now);

    @Select("""
            SELECT CAST(f.sale_date AS CHAR) AS sale_date, f.product_id, f.merchant_id, f.price, p.name, p.sku,
                   CASE WHEN p.status='on_sale' AND p.merchant_id=f.merchant_id AND m.status='active'
                        THEN 1 ELSE 0 END AS available
              FROM ec_flash_offer f
              LEFT JOIN ec_product p ON p.id=f.product_id
              LEFT JOIN merchant_demo.mc_merchant m ON m.id=f.merchant_id
             WHERE f.id=#{offerId}
            """)
    Map<String, Object> findOffer(@Param("offerId") long offerId);

    @Select("""
            SELECT enabled FROM ec_flash_setting WHERE product_id=#{productId} AND merchant_id=#{merchantId} FOR SHARE
            """)
    Boolean lockProductEnabled(@Param("productId") long productId, @Param("merchantId") long merchantId);

    @Select("""
            SELECT o.id AS orderId, o.order_no AS orderNo, o.pay_amount AS amount, o.status
              FROM ec_flash_order f JOIN ec_order o ON o.id=f.order_id
             WHERE f.sale_date=#{day} AND f.user_id=#{userId}
            """)
    Map<String, Object> findOrder(@Param("day") LocalDate day, @Param("userId") long userId);

    @Update("""
            UPDATE ec_flash_offer f SET f.remaining=f.remaining-1
             WHERE f.id=#{offerId} AND f.remaining>0
               AND EXISTS (SELECT 1 FROM ec_flash_session s WHERE s.sale_date=f.sale_date
                            AND s.starts_at<=#{now} AND s.ends_at>#{now})
            """)
    int reserveOffer(@Param("offerId") long offerId, @Param("now") LocalDateTime now);

    @Insert("""
            INSERT INTO ec_flash_order (sale_date, user_id, offer_id, order_id)
            SELECT #{day}, #{userId}, #{offerId}, id FROM ec_order WHERE order_no=#{orderNo}
            """)
    int recordOrder(@Param("day") LocalDate day, @Param("userId") long userId,
                    @Param("offerId") long offerId, @Param("orderNo") String orderNo);

    @Update("""
            UPDATE ec_flash_order o JOIN ec_flash_offer f ON f.id=o.offer_id
              JOIN ec_order e ON e.id=o.order_id
               SET f.remaining=f.remaining+1, o.released=TRUE
             WHERE e.order_no=#{orderNo} AND o.released=FALSE
            """)
    int releaseOffer(@Param("orderNo") String orderNo);
}
