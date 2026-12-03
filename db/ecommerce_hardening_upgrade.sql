-- ============================================================
-- 电商交易链路加固升级（幂等执行）
-- 1) 库存两道闸门：locked_stock 预扣字段 + ec_stock_flow 幂等流水
-- 2) 订单状态机：ec_order_state_log 变更日志（唯一真相源）
-- 3) 本地消息表 ec_outbox：支付成功等事件不丢
-- 4) 对账中心库 reconcile_demo：rc_diff / rc_run_log
-- ============================================================

USE ecommerce_demo;

-- 1) 锁定库存字段
SET @sql = (SELECT IF(COUNT(*)=0,
  'ALTER TABLE ec_product ADD COLUMN locked_stock INT NOT NULL DEFAULT 0 COMMENT ''锁定库存(预扣未确认)'' AFTER stock',
  'SELECT 1')
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA='ecommerce_demo' AND TABLE_NAME='ec_product' AND COLUMN_NAME='locked_stock');
PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- 2) 库存操作流水表（幂等键：业务单号 + 操作类型 + 商品）
CREATE TABLE IF NOT EXISTS ec_stock_flow (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  biz_no     VARCHAR(64) NOT NULL COMMENT '业务单号(订单号)',
  op_type    VARCHAR(20) NOT NULL COMMENT 'RESERVE预扣/CONFIRM确认扣减/RELEASE释放',
  product_id BIGINT NOT NULL,
  quantity   INT NOT NULL,
  operator   VARCHAR(32) DEFAULT 'system',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_biz_op_product (biz_no, op_type, product_id),
  KEY idx_product (product_id)
) ENGINE=InnoDB COMMENT='库存操作流水(幂等键)';

-- 3) 订单状态机变更日志
CREATE TABLE IF NOT EXISTS ec_order_state_log (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  order_no    VARCHAR(64) NOT NULL,
  from_status VARCHAR(20) NOT NULL,
  to_status   VARCHAR(20) NOT NULL,
  operator    VARCHAR(32) DEFAULT 'system',
  remark      VARCHAR(200),
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_order (order_no)
) ENGINE=InnoDB COMMENT='订单状态机变更日志(唯一真相源)';

-- 4) 本地消息表（事务消息兜底，替代 MQ）
CREATE TABLE IF NOT EXISTS ec_outbox (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_type  VARCHAR(40) NOT NULL COMMENT 'ORDER_PAID/ORDER_CANCELLED/ORDER_SHIPPED...',
  biz_no      VARCHAR(64) NOT NULL,
  payload     TEXT,
  status      VARCHAR(12) DEFAULT 'NEW' COMMENT 'NEW/SENT/FAILED',
  retry_count INT DEFAULT 0,
  created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
  sent_at     DATETIME,
  KEY idx_status (status),
  KEY idx_biz (biz_no)
) ENGINE=InnoDB COMMENT='本地消息表(事件不丢兜底)';

-- 5) 历史存量订单：已扣库存的老订单视为已确认（补 CONFIRM 流水，避免对账误报）
INSERT IGNORE INTO ec_stock_flow(biz_no, op_type, product_id, quantity, operator)
SELECT o.order_no, 'RESERVE', i.product_id, i.quantity, 'migration'
FROM ec_order o JOIN ec_order_item i ON i.order_id=o.id
WHERE o.status IN ('paid','shipped','completed')
  AND NOT EXISTS (SELECT 1 FROM ec_stock_flow f WHERE f.biz_no=o.order_no AND f.op_type='RESERVE' AND f.product_id=i.product_id);

INSERT IGNORE INTO ec_stock_flow(biz_no, op_type, product_id, quantity, operator)
SELECT biz_no, 'CONFIRM', product_id, quantity, 'migration'
FROM ec_stock_flow WHERE op_type='RESERVE' AND operator='migration'
  AND NOT EXISTS (SELECT 1 FROM ec_stock_flow f2 WHERE f2.biz_no=biz_no AND f2.op_type='CONFIRM' AND f2.product_id=product_id);

-- 已取消订单：补 RELEASE 流水，锁定数归零
INSERT IGNORE INTO ec_stock_flow(biz_no, op_type, product_id, quantity, operator)
SELECT o.order_no, 'RELEASE', i.product_id, i.quantity, 'migration'
FROM ec_order o JOIN ec_order_item i ON i.order_id=o.id
WHERE o.status='cancelled'
  AND NOT EXISTS (SELECT 1 FROM ec_stock_flow f WHERE f.biz_no=o.order_no AND f.op_type='RELEASE' AND f.product_id=i.product_id);

-- ============================================================
-- 对账中心库
-- ============================================================
CREATE DATABASE IF NOT EXISTS reconcile_demo DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE reconcile_demo;

CREATE TABLE IF NOT EXISTS rc_diff (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  check_type    VARCHAR(16) NOT NULL COMMENT 'count数量/detail明细/status状态',
  biz_no        VARCHAR(64) NOT NULL COMMENT '业务单号',
  source_system VARCHAR(32) NOT NULL COMMENT '来源系统',
  target_system VARCHAR(32) NOT NULL COMMENT '目标系统',
  source_value  VARCHAR(200),
  target_value  VARCHAR(200),
  severity      VARCHAR(10) DEFAULT 'warn' COMMENT 'warn/error',
  status        VARCHAR(10) DEFAULT 'open' COMMENT 'open/resolved/ignored',
  detail        VARCHAR(500),
  created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
  resolved_at   DATETIME,
  KEY idx_status (status),
  KEY idx_biz (biz_no)
) ENGINE=InnoDB COMMENT='对账差异单';

CREATE TABLE IF NOT EXISTS rc_run_log (
  id             BIGINT PRIMARY KEY AUTO_INCREMENT,
  run_type       VARCHAR(12) NOT NULL COMMENT 'manual/scheduled',
  started_at     DATETIME NOT NULL,
  finished_at    DATETIME,
  checked_orders INT DEFAULT 0,
  checked_shipments INT DEFAULT 0,
  diff_count     INT DEFAULT 0,
  result_summary VARCHAR(500),
  KEY idx_started (started_at)
) ENGINE=InnoDB COMMENT='对账执行记录';
