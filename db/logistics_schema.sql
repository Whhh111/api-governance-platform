-- 物流演示库：供 logistics-api 使用（独立库，一服务一库）
CREATE DATABASE IF NOT EXISTS logistics_demo DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE logistics_demo;

-- 承运商（常见快递商）
CREATE TABLE IF NOT EXISTS lg_carrier (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  code        VARCHAR(32) NOT NULL COMMENT '承运商编码',
  name        VARCHAR(64) NOT NULL COMMENT '承运商名称',
  hotline     VARCHAR(32) COMMENT '客服电话',
  website     VARCHAR(128),
  status      VARCHAR(16) DEFAULT 'enabled',
  UNIQUE KEY uk_code (code)
) ENGINE=InnoDB COMMENT='承运商';

-- 取货通知（电商商户侧通知物流来取货）
CREATE TABLE IF NOT EXISTS lg_pickup_notice (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  notice_no       VARCHAR(64) NOT NULL COMMENT '通知单号',
  order_no        VARCHAR(64) NOT NULL COMMENT '电商订单号',
  merchant_id     BIGINT NOT NULL COMMENT '商户ID',
  carrier_code    VARCHAR(32) COMMENT '指定承运商',
  warehouse_name  VARCHAR(128) COMMENT '取货仓库',
  pickup_address  VARCHAR(300) COMMENT '取货地址',
  contact_name    VARCHAR(64) COMMENT '联系人',
  contact_phone   VARCHAR(20) COMMENT '联系电话',
  expect_pickup_at DATETIME COMMENT '期望取货时间',
  remark          VARCHAR(300) COMMENT '备注',
  status          VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT 'pending/accepted/picked_up/cancelled',
  accepted_at     DATETIME COMMENT '物流受理时间',
  picked_up_at    DATETIME COMMENT '实际取货时间',
  created_at      DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_notice_no (notice_no),
  KEY idx_order_no (order_no),
  KEY idx_status (status)
) ENGINE=InnoDB COMMENT='取货通知';

-- 运单主表（与电商订单 1:1）
CREATE TABLE IF NOT EXISTS lg_shipment (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  shipment_no       VARCHAR(64) NOT NULL COMMENT '运单号',
  order_no          VARCHAR(64) NOT NULL COMMENT '电商订单号',
  user_id           BIGINT NOT NULL COMMENT '下单用户',
  merchant_id       BIGINT COMMENT '商户ID',
  carrier_code      VARCHAR(32) NOT NULL COMMENT '承运商编码',
  carrier_name      VARCHAR(64) COMMENT '承运商名称',
  tracking_no       VARCHAR(64) NOT NULL COMMENT '物流单号',
  pickup_notice_id  BIGINT COMMENT '关联取货通知',
  receiver          VARCHAR(64) COMMENT '收货人',
  receiver_phone    VARCHAR(20),
  address           VARCHAR(300),
  status            VARCHAR(20) NOT NULL DEFAULT 'created' COMMENT 'created/picked_up/in_transit/out_for_delivery/delivered/signed/exception/returned',
  current_node      VARCHAR(128) COMMENT '当前节点描述',
  current_location  VARCHAR(128) COMMENT '当前所在位置',
  estimated_delivery DATETIME COMMENT '预计配送/送达时间',
  weight_kg         DECIMAL(8,2) COMMENT '重量(kg)',
  freight           DECIMAL(10,2) DEFAULT 0 COMMENT '运费',
  signer            VARCHAR(64) COMMENT '签收人',
  exception_reason  VARCHAR(300) COMMENT '异常原因',
  shipped_at        DATETIME COMMENT '发货时间',
  delivered_at      DATETIME COMMENT '送达时间',
  signed_at         DATETIME COMMENT '签收时间',
  created_at        DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at        DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_shipment_no (shipment_no),
  UNIQUE KEY uk_tracking_no (tracking_no),
  KEY idx_order_no (order_no),
  KEY idx_user (user_id),
  KEY idx_status (status),
  KEY idx_merchant (merchant_id)
) ENGINE=InnoDB COMMENT='运单';

-- 运单本地提交后回写电商订单，按订单去重。
CREATE TABLE IF NOT EXISTS lg_shipment_order_sync (
  order_no        VARCHAR(64) NOT NULL,
  shipment_id     BIGINT NOT NULL,
  shipped_synced  TINYINT NOT NULL DEFAULT 0,
  signed_requested TINYINT NOT NULL DEFAULT 0,
  signed_synced   TINYINT NOT NULL DEFAULT 0,
  attempts        INT NOT NULL DEFAULT 0,
  next_attempt_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (order_no),
  UNIQUE KEY uk_shipment (shipment_id),
  KEY idx_next_attempt (next_attempt_at, shipment_id)
) ENGINE=InnoDB COMMENT='运单发货与签收回写任务';

-- 物流轨迹明细
CREATE TABLE IF NOT EXISTS lg_tracking (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  shipment_id BIGINT NOT NULL COMMENT '运单ID',
  tracking_no VARCHAR(64) NOT NULL COMMENT '物流单号',
  node_time   DATETIME NOT NULL COMMENT '节点时间',
  location    VARCHAR(128) COMMENT '所在地',
  action      VARCHAR(32) NOT NULL COMMENT 'created/picked_up/arrived/departed/out_for_delivery/delivered/signed/exception/location_updated/eta_updated',
  description VARCHAR(300) NOT NULL COMMENT '轨迹描述',
  operator    VARCHAR(64) COMMENT '操作人/网点',
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_shipment (shipment_id),
  KEY idx_tracking (tracking_no)
) ENGINE=InnoDB COMMENT='物流轨迹';

-- 承运商种子数据（常见快递商）
INSERT INTO lg_carrier(code,name,hotline,website,status) VALUES
  ('SF','顺丰速运','95338','https://www.sf-express.com','enabled'),
  ('JD','京东物流','950616','https://www.jdl.com','enabled'),
  ('YTO','圆通速递','95554','https://www.yto.net.cn','enabled'),
  ('ZTO','中通快递','95311','https://www.zto.com','enabled'),
  ('YT','韵达速递','95546','https://www.yundaex.com','enabled'),
  ('STO','申通快递','95543','https://www.sto.cn','enabled'),
  ('EMS','中国邮政EMS','11183','https://www.ems.com.cn','enabled')
ON DUPLICATE KEY UPDATE name=VALUES(name);
