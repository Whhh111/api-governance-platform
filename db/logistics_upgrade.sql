-- 物流库增量迁移：新增取货通知表 + 运单扩展字段
USE logistics_demo;

CREATE TABLE IF NOT EXISTS lg_pickup_notice (
  id               BIGINT PRIMARY KEY AUTO_INCREMENT,
  notice_no        VARCHAR(64) NOT NULL COMMENT '通知单号',
  order_no         VARCHAR(64) NOT NULL COMMENT '电商订单号',
  merchant_id      BIGINT NOT NULL COMMENT '商户ID',
  carrier_code     VARCHAR(32) COMMENT '指定承运商',
  warehouse_name   VARCHAR(128) COMMENT '取货仓库',
  pickup_address   VARCHAR(300) COMMENT '取货地址',
  contact_name     VARCHAR(64) COMMENT '联系人',
  contact_phone    VARCHAR(20) COMMENT '联系电话',
  expect_pickup_at DATETIME COMMENT '期望取货时间',
  remark           VARCHAR(300) COMMENT '备注',
  status           VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT 'pending/accepted/picked_up/cancelled',
  accepted_at      DATETIME COMMENT '物流受理时间',
  picked_up_at     DATETIME COMMENT '实际取货时间',
  created_at       DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_notice_no (notice_no),
  KEY idx_order_no (order_no),
  KEY idx_status (status)
) ENGINE=InnoDB COMMENT='取货通知';

-- 运单扩展列（幂等：先查 information_schema 再 ADD）
SET @db = 'logistics_demo';
SET @tbl = 'lg_shipment';

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN merchant_id BIGINT COMMENT ''商户ID'' AFTER user_id', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='merchant_id');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN pickup_notice_id BIGINT COMMENT ''关联取货通知'' AFTER tracking_no', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='pickup_notice_id');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN current_location VARCHAR(128) COMMENT ''当前所在位置'' AFTER current_node', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='current_location');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN estimated_delivery DATETIME COMMENT ''预计送达时间'' AFTER current_location', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='estimated_delivery');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN signer VARCHAR(64) COMMENT ''签收人'' AFTER freight', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='signer');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN exception_reason VARCHAR(300) COMMENT ''异常原因'' AFTER signer', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='exception_reason');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN delivered_at DATETIME COMMENT ''送达时间'' AFTER shipped_at', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='delivered_at');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @sql = (SELECT IF(COUNT(*)=0, 'ALTER TABLE lg_shipment ADD COLUMN signed_at DATETIME COMMENT ''签收时间'' AFTER delivered_at', 'SELECT 1') FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=@db AND TABLE_NAME=@tbl AND COLUMN_NAME='signed_at');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 补充常见快递商
INSERT INTO lg_carrier(code,name,hotline,website,status) VALUES
  ('YT','韵达速递','95546','https://www.yundaex.com','enabled'),
  ('STO','申通快递','95543','https://www.sto.cn','enabled')
ON DUPLICATE KEY UPDATE name=VALUES(name);
