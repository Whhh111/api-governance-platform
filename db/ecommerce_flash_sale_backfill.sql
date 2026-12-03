USE ecommerce_demo;

-- Include settings saved after the current session was generated. Existing offers keep their allocation.
INSERT IGNORE INTO ec_flash_offer (sale_date, product_id, merchant_id, price, remaining)
SELECT s.sale_date, c.product_id, c.merchant_id, c.price, c.quantity
FROM ec_flash_session s
JOIN ec_flash_setting c ON c.enabled=TRUE
JOIN ec_product p ON p.id=c.product_id AND p.merchant_id=c.merchant_id AND p.status='on_sale'
JOIN merchant_demo.mc_merchant m ON m.id=c.merchant_id AND m.status='active'
LEFT JOIN ec_flash_offer f ON f.sale_date=s.sale_date AND f.product_id=c.product_id
WHERE s.sale_date=DATE(UTC_TIMESTAMP() + INTERVAL 8 HOUR)
  AND s.starts_at<=UTC_TIMESTAMP() + INTERVAL 8 HOUR
  AND s.ends_at>UTC_TIMESTAMP() + INTERVAL 8 HOUR
  AND f.id IS NULL;
