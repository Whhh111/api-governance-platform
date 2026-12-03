-- Run against the ecommerce database.
CREATE TABLE IF NOT EXISTS ec_sales_report_delivery (
  report_date DATE PRIMARY KEY,
  state VARCHAR(16) NOT NULL,
  attempts INT NOT NULL DEFAULT 0,
  retry_at DATETIME(3) DEFAULT NULL,
  lease_until DATETIME(3) DEFAULT NULL,
  claim_token CHAR(36) DEFAULT NULL,
  sent_at DATETIME(3) DEFAULT NULL,
  last_result VARCHAR(80) DEFAULT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='飞书销售日报发送状态';

SET @sales_report_index_ddl = IF(
  EXISTS (SELECT 1 FROM information_schema.STATISTICS
          WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ec_payment'
            AND INDEX_NAME = 'idx_sales_report_paid_at'),
  'SELECT 1',
  'ALTER TABLE ec_payment ADD INDEX idx_sales_report_paid_at (paid_at, status, order_no)'
);
PREPARE sales_report_index_stmt FROM @sales_report_index_ddl;
EXECUTE sales_report_index_stmt;
DEALLOCATE PREPARE sales_report_index_stmt;
