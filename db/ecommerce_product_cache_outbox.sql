USE ecommerce_demo;

CREATE TABLE IF NOT EXISTS ec_product_cache_outbox (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  first_done BOOLEAN NOT NULL DEFAULT FALSE,
  retry_count INT NOT NULL DEFAULT 0,
  due_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_product_cache_due (due_at, id)
) ENGINE=InnoDB;
