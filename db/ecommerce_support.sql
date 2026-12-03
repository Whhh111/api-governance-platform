-- Run against the ecommerce database.
CREATE TABLE IF NOT EXISTS ec_support_message (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  buyer_id BIGINT NOT NULL,
  sender VARCHAR(8) NOT NULL COMMENT 'buyer/agent',
  body VARCHAR(1000) NOT NULL,
  sent_at BIGINT NOT NULL COMMENT 'Unix epoch milliseconds',
  KEY idx_support_buyer_message (buyer_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='电商客服聊天记录';
