USE ecommerce_demo;

CREATE TABLE IF NOT EXISTS ec_flash_activity_config (
  id TINYINT NOT NULL PRIMARY KEY,
  enabled BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

INSERT IGNORE INTO ec_flash_activity_config (id, enabled) VALUES (1, TRUE);

CREATE TABLE IF NOT EXISTS ec_flash_setting (
  product_id BIGINT NOT NULL PRIMARY KEY,
  merchant_id BIGINT NOT NULL,
  price DECIMAL(12,2) NOT NULL,
  quantity INT NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  KEY idx_flash_setting_merchant (merchant_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ec_flash_session (
  sale_date DATE NOT NULL PRIMARY KEY,
  starts_at DATETIME NOT NULL,
  ends_at DATETIME NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ec_flash_offer (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  sale_date DATE NOT NULL,
  product_id BIGINT NOT NULL,
  merchant_id BIGINT NOT NULL,
  price DECIMAL(12,2) NOT NULL,
  remaining INT NOT NULL,
  UNIQUE KEY uk_flash_offer_day_product (sale_date, product_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS ec_flash_order (
  sale_date DATE NOT NULL,
  user_id BIGINT NOT NULL,
  offer_id BIGINT NOT NULL,
  order_id BIGINT NOT NULL,
  released BOOLEAN NOT NULL DEFAULT FALSE,
  PRIMARY KEY (sale_date, user_id),
  UNIQUE KEY uk_flash_order_id (order_id)
) ENGINE=InnoDB;
