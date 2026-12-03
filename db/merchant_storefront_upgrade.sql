-- Run after merchant_schema.sql and ecommerce_product_merchant_upgrade.sql.
SET @shop_description_ddl = IF(EXISTS(
  SELECT 1 FROM information_schema.columns
  WHERE table_schema='merchant_demo' AND table_name='mc_merchant' AND column_name='shop_description'
), 'SELECT 1', 'ALTER TABLE merchant_demo.mc_merchant ADD shop_description VARCHAR(500) NOT NULL DEFAULT ''''');
PREPARE shop_description_stmt FROM @shop_description_ddl;
EXECUTE shop_description_stmt;
DEALLOCATE PREPARE shop_description_stmt;

SET @shop_heat_ddl = IF(EXISTS(
  SELECT 1 FROM information_schema.columns
  WHERE table_schema='merchant_demo' AND table_name='mc_merchant' AND column_name='heat'
), 'SELECT 1', 'ALTER TABLE merchant_demo.mc_merchant ADD heat INT UNSIGNED NOT NULL DEFAULT 0');
PREPARE shop_heat_stmt FROM @shop_heat_ddl;
EXECUTE shop_heat_stmt;
DEALLOCATE PREPARE shop_heat_stmt;

SET @shop_product_index_ddl = IF(EXISTS(
  SELECT 1 FROM information_schema.statistics
  WHERE table_schema='ecommerce_demo' AND table_name='ec_product' AND index_name='idx_ec_product_shop_status'
), 'SELECT 1', 'ALTER TABLE ecommerce_demo.ec_product ADD INDEX idx_ec_product_shop_status (merchant_id, status)');
PREPARE shop_product_index_stmt FROM @shop_product_index_ddl;
EXECUTE shop_product_index_stmt;
DEALLOCATE PREPARE shop_product_index_stmt;

START TRANSACTION;
UPDATE ecommerce_demo.ec_product p
JOIN merchant_demo.mc_merchant m ON m.merchant_no='M001'
SET p.merchant_id=m.id
WHERE p.merchant_id IS NULL;

INSERT INTO merchant_demo.mc_product
  (merchant_id, product_id, sku, name, category_name, brand, price, stock, sales, status)
SELECT p.merchant_id, p.id, p.sku, p.name, c.name, p.brand, p.price, p.stock, p.sales, p.status
FROM ecommerce_demo.ec_product p
JOIN merchant_demo.mc_merchant m ON m.id=p.merchant_id
LEFT JOIN ecommerce_demo.ec_category c ON c.id=p.category_id
ON DUPLICATE KEY UPDATE id=mc_product.id;
COMMIT;
