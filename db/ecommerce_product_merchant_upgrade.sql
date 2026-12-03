USE ecommerce_demo;

SET @product_owner_column = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema = DATABASE() AND table_name = 'ec_product' AND column_name = 'merchant_id'
);
SET @product_owner_ddl = IF(@product_owner_column = 0,
    'ALTER TABLE ec_product ADD COLUMN merchant_id BIGINT NULL COMMENT ''新增商品所属商户，历史公共商品为空'' AFTER category_id',
    'SELECT 1');
PREPARE product_owner_stmt FROM @product_owner_ddl;
EXECUTE product_owner_stmt;
DEALLOCATE PREPARE product_owner_stmt;
