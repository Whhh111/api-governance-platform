-- 电商演示库：供 test-api 查询接口使用
CREATE DATABASE IF NOT EXISTS ecommerce_demo DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE ecommerce_demo;

-- 用户表
CREATE TABLE IF NOT EXISTS ec_user (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  username      VARCHAR(64)  NOT NULL COMMENT '用户名',
  nickname      VARCHAR(64)  COMMENT '昵称',
  phone         VARCHAR(20)  COMMENT '手机号',
  email         VARCHAR(100),
  city          VARCHAR(64)  COMMENT '所在城市',
  member_level  VARCHAR(16)  DEFAULT 'normal' COMMENT 'normal/silver/gold/platinum',
  status        VARCHAR(16)  DEFAULT 'active',
  created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB COMMENT='电商用户';

-- 商品分类
CREATE TABLE IF NOT EXISTS ec_category (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  name          VARCHAR(64)  NOT NULL COMMENT '分类名',
  parent_id     BIGINT       DEFAULT 0,
  sort_order    INT          DEFAULT 0,
  UNIQUE KEY uk_name (name)
) ENGINE=InnoDB COMMENT='商品分类';

CREATE TABLE IF NOT EXISTS ec_user_interest (
  user_id      BIGINT NOT NULL,
  category_id  BIGINT NOT NULL,
  PRIMARY KEY (user_id, category_id),
  KEY idx_interest_category (category_id),
  CONSTRAINT fk_ec_interest_user FOREIGN KEY (user_id) REFERENCES ec_user(id) ON DELETE CASCADE,
  CONSTRAINT fk_ec_interest_category FOREIGN KEY (category_id) REFERENCES ec_category(id) ON DELETE CASCADE
) ENGINE=InnoDB COMMENT='买家关注的商品分类';

-- 商品表
CREATE TABLE IF NOT EXISTS ec_product (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  sku           VARCHAR(64)  NOT NULL COMMENT 'SKU编码',
  name          VARCHAR(200) NOT NULL COMMENT '商品名',
  category_id   BIGINT       NOT NULL,
  merchant_id   BIGINT       COMMENT '新增商品所属商户，历史公共商品为空',
  brand         VARCHAR(64),
  price         DECIMAL(12,2) NOT NULL COMMENT '售价',
  original_price DECIMAL(12,2) COMMENT '原价',
  stock         INT          DEFAULT 0 COMMENT '库存',
  sales         INT          DEFAULT 0 COMMENT '销量',
  rating        DECIMAL(3,2) DEFAULT 5.00 COMMENT '评分',
  status        VARCHAR(16)  DEFAULT 'on_sale' COMMENT 'on_sale/off_sale',
  created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sku (sku),
  KEY idx_category (category_id)
) ENGINE=InnoDB COMMENT='商品';

-- 订单表
CREATE TABLE IF NOT EXISTS ec_order (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_no      VARCHAR(64)  NOT NULL COMMENT '订单号',
  user_id       BIGINT       NOT NULL,
  total_amount  DECIMAL(12,2) NOT NULL COMMENT '订单总额',
  pay_amount    DECIMAL(12,2) NOT NULL COMMENT '实付金额',
  discount      DECIMAL(12,2) DEFAULT 0 COMMENT '优惠金额',
  status        VARCHAR(20)  NOT NULL COMMENT 'pending/paid/shipped/completed/cancelled/refunding',
  pay_method    VARCHAR(20)  COMMENT 'alipay/wechat/card',
  receiver      VARCHAR(64)  COMMENT '收货人',
  receiver_phone VARCHAR(20),
  address       VARCHAR(300),
  created_at    DATETIME     NOT NULL,
  paid_at       DATETIME,
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_user (user_id),
  KEY idx_status (status),
  KEY idx_created (created_at)
) ENGINE=InnoDB COMMENT='订单';

-- 订单明细
CREATE TABLE IF NOT EXISTS ec_order_item (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_id      BIGINT       NOT NULL,
  product_id    BIGINT       NOT NULL,
  product_name  VARCHAR(200) NOT NULL COMMENT '商品名快照',
  sku           VARCHAR(64),
  price         DECIMAL(12,2) NOT NULL COMMENT '下单单价',
  quantity      INT          NOT NULL,
  subtotal      DECIMAL(12,2) NOT NULL COMMENT '小计',
  KEY idx_order (order_id)
) ENGINE=InnoDB COMMENT='订单明细';

-- 支付记录
CREATE TABLE IF NOT EXISTS ec_payment (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_no      VARCHAR(64)  NOT NULL,
  user_id       BIGINT       NOT NULL,
  amount        DECIMAL(12,2) NOT NULL,
  method        VARCHAR(20)  NOT NULL,
  status        VARCHAR(16)  DEFAULT 'success' COMMENT 'success/failed/refunded',
  transaction_no VARCHAR(100) COMMENT '第三方流水号',
  paid_at       DATETIME     NOT NULL,
  KEY idx_order_no (order_no)
) ENGINE=InnoDB COMMENT='支付记录';
