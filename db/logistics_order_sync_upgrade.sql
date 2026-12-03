-- 现有物流库部署新版服务前执行。仅新增任务表，不迁移历史运单状态。
USE logistics_demo;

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
