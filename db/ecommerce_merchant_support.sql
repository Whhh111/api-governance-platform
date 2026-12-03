-- Run against the ecommerce database. Earlier unassigned chats stay in ec_support_message.
CREATE TABLE IF NOT EXISTS ec_support_conversation (
  id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
  queue VARCHAR(12) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  merchant_id BIGINT NOT NULL,
  buyer_id BIGINT NOT NULL,
  order_no VARCHAR(64) NOT NULL,
  last_message_id BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_support_context (buyer_id, queue, merchant_id, order_no),
  KEY idx_support_inbox (merchant_id, queue, last_message_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS ec_support_conversation_message (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  conversation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  sender VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  body VARCHAR(1000) NOT NULL,
  sent_at BIGINT NOT NULL COMMENT 'Unix epoch milliseconds',
  UNIQUE KEY uk_support_event (event_id),
  KEY idx_support_history (conversation_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
