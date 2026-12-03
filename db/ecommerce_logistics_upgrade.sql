-- 电商库增量：订单增加物流联动字段
USE ecommerce_demo;

SET @db = 'ecommerce_demo';
SET @tbl = 'ec_order';

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE ec_order ADD COLUMN shipment_no VARCHAR(64) COMMENT ''运单号'' AFTER address', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='shipment_no');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE ec_order ADD COLUMN tracking_no VARCHAR(64) COMMENT ''物流单号'' AFTER shipment_no', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='tracking_no');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE ec_order ADD COLUMN shipped_at DATETIME COMMENT ''发货时间'' AFTER paid_at', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='shipped_at');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE ec_order ADD COLUMN confirmed_at DATETIME COMMENT ''确认收货时间'' AFTER shipped_at', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='confirmed_at');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;
