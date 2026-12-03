-- 商户侧演示库：供 merchant-api 使用（电商商户侧 + 物流商户侧）
CREATE DATABASE IF NOT EXISTS merchant_demo DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE merchant_demo;

-- 商户/店铺
CREATE TABLE IF NOT EXISTS mc_merchant (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  merchant_no  VARCHAR(64) NOT NULL COMMENT '商户编号',
  shop_name    VARCHAR(128) NOT NULL COMMENT '店铺名称',
  shop_description VARCHAR(500) NOT NULL DEFAULT '' COMMENT '店铺简介',
  heat         INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '店铺展示热度',
  owner_name   VARCHAR(64) COMMENT '负责人',
  phone        VARCHAR(20),
  warehouse_name VARCHAR(128) COMMENT '默认发货仓库',
  pickup_address VARCHAR(300) COMMENT '默认取货地址',
  status       VARCHAR(16) DEFAULT 'active' COMMENT 'active/frozen',
  created_at   DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_merchant_no (merchant_no)
) ENGINE=InnoDB COMMENT='商户/店铺';

-- 商户后台账号
CREATE TABLE IF NOT EXISTS mc_account (
  id           BIGINT PRIMARY KEY AUTO_INCREMENT,
  username     VARCHAR(64) NOT NULL COMMENT '登录账号',
  password     VARCHAR(64) NOT NULL COMMENT '密码(演示明文)',
  real_name    VARCHAR(64) COMMENT '姓名',
  role         VARCHAR(32) DEFAULT 'operator' COMMENT 'platform_admin/admin/operator/warehouse/support',
  merchant_id  BIGINT NOT NULL COMMENT '所属商户',
  status       VARCHAR(16) DEFAULT 'active',
  created_at   DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_username (username),
  KEY idx_merchant (merchant_id)
) ENGINE=InnoDB COMMENT='商户后台账号';

-- 商户商品（电商侧，SKU 级库存与上下架）
CREATE TABLE IF NOT EXISTS mc_product (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  merchant_id   BIGINT NOT NULL COMMENT '商户ID',
  product_id    BIGINT NOT NULL COMMENT '电商库商品ID',
  sku           VARCHAR(64) COMMENT 'SKU',
  name          VARCHAR(200) NOT NULL COMMENT '商品名',
  category_name VARCHAR(64) COMMENT '分类',
  brand         VARCHAR(64),
  price         DECIMAL(12,2) COMMENT '售价',
  stock         INT DEFAULT 0 COMMENT '可售库存',
  locked_stock  INT DEFAULT 0 COMMENT '锁定库存(待发货占用)',
  sales         INT DEFAULT 0 COMMENT '销量',
  status        VARCHAR(16) DEFAULT 'on_sale' COMMENT 'on_sale/off_sale',
  updated_at    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_merchant (merchant_id),
  UNIQUE KEY uk_merchant_product (merchant_id, product_id)
) ENGINE=InnoDB COMMENT='商户商品';

-- 发货/取货通知（电商商户通知物流来取货）
CREATE TABLE IF NOT EXISTS mc_delivery_notice (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  notice_no         VARCHAR(64) NOT NULL COMMENT '通知单号',
  merchant_id       BIGINT NOT NULL COMMENT '商户ID',
  order_no          VARCHAR(64) NOT NULL COMMENT '电商订单号',
  carrier_code      VARCHAR(32) COMMENT '指定快递商',
  carrier_name      VARCHAR(64) COMMENT '快递商名称',
  warehouse_name    VARCHAR(128) COMMENT '取货仓库',
  pickup_address    VARCHAR(300) COMMENT '取货地址',
  contact_name      VARCHAR(64) COMMENT '联系人',
  contact_phone     VARCHAR(20) COMMENT '联系电话',
  expect_pickup_at  DATETIME COMMENT '期望上门取货时间',
  item_count        INT DEFAULT 0 COMMENT '包裹件数',
  weight_kg         DECIMAL(8,2) COMMENT '预估重量',
  remark            VARCHAR(300) COMMENT '备注',
  status            VARCHAR(20) DEFAULT 'pending' COMMENT 'pending/accepted/picked_up/shipped/cancelled',
  logistics_notice_no VARCHAR(64) COMMENT '物流侧通知单号',
  shipment_no       VARCHAR(64) COMMENT '生成运单号',
  tracking_no       VARCHAR(64) COMMENT '物流单号',
  operator          VARCHAR(64) COMMENT '操作人',
  created_at        DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at        DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_notice_no (notice_no),
  KEY idx_order_no (order_no),
  KEY idx_merchant (merchant_id),
  KEY idx_status (status)
) ENGINE=InnoDB COMMENT='发货/取货通知';

-- 商户侧订单视图（本地台账，同步电商订单状态）
CREATE TABLE IF NOT EXISTS mc_order (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  merchant_id   BIGINT NOT NULL COMMENT '商户ID',
  order_no      VARCHAR(64) NOT NULL COMMENT '电商订单号',
  user_id       BIGINT COMMENT '买家ID',
  buyer_name    VARCHAR(64) COMMENT '买家',
  total_amount  DECIMAL(12,2) COMMENT '订单金额',
  status        VARCHAR(20) DEFAULT 'pending_ship' COMMENT 'pending_ship/shipped/completed/cancelled/refunding',
  receiver      VARCHAR(64) COMMENT '收货人',
  address       VARCHAR(300) COMMENT '收货地址',
  order_time    DATETIME COMMENT '下单时间',
  ship_time     DATETIME COMMENT '发货时间',
  remark        VARCHAR(300),
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_merchant (merchant_id),
  KEY idx_status (status)
) ENGINE=InnoDB COMMENT='商户订单台账';

-- 操作日志
CREATE TABLE IF NOT EXISTS mc_operation_log (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  merchant_id BIGINT COMMENT '商户ID',
  username    VARCHAR(64) COMMENT '操作账号',
  module      VARCHAR(32) COMMENT 'product/order/notice/logistics',
  action      VARCHAR(64) COMMENT '操作类型',
  target_no   VARCHAR(64) COMMENT '关联单号',
  detail      VARCHAR(500) COMMENT '操作详情',
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_merchant (merchant_id)
) ENGINE=InnoDB COMMENT='商户操作日志';

-- 种子数据
INSERT INTO mc_merchant(merchant_no,shop_name,owner_name,phone,warehouse_name,pickup_address,status) VALUES
  ('M001','云商城官方旗舰店','王经理','13900000001','华北一号仓','北京市顺义区物流园A区1号仓','active'),
  ('M002','数码优选专营店','李店长','13900000002','华东二号仓','上海市青浦区华新镇仓储中心B3','active')
ON DUPLICATE KEY UPDATE id=mc_merchant.id;

INSERT INTO mc_account(username,password,real_name,role,merchant_id,status) VALUES
  ('merchant','123456','王经理','platform_admin',1,'active'),
  ('warehouse','123456','仓管员','warehouse',1,'active'),
  ('shop2','123456','李店长','admin',2,'active')
ON DUPLICATE KEY UPDATE id=mc_account.id;
