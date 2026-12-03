-- Run against ecommerce_demo with permission to create triggers.
CREATE TABLE IF NOT EXISTS ec_product_search_pending (
    product_id BIGINT PRIMARY KEY,
    revision CHAR(36) CHARACTER SET ascii NOT NULL,
    queued_at DATETIME(6) NOT NULL,
    KEY idx_product_search_queue (queued_at, product_id)
) ENGINE=InnoDB;

DELIMITER $$
CREATE TRIGGER IF NOT EXISTS ec_product_search_insert AFTER INSERT ON ec_product
FOR EACH ROW
BEGIN
    INSERT INTO ec_product_search_pending VALUES (NEW.id, UUID(), CURRENT_TIMESTAMP(6))
    ON DUPLICATE KEY UPDATE revision=UUID(), queued_at=CURRENT_TIMESTAMP(6);
END$$

CREATE TRIGGER IF NOT EXISTS ec_product_search_update AFTER UPDATE ON ec_product
FOR EACH ROW
BEGIN
    IF NOT (CAST(OLD.name AS BINARY) <=> CAST(NEW.name AS BINARY)
            AND OLD.status <=> NEW.status AND OLD.category_id <=> NEW.category_id
            AND OLD.merchant_id <=> NEW.merchant_id AND OLD.price <=> NEW.price
            AND OLD.sales <=> NEW.sales AND OLD.rating <=> NEW.rating) THEN
        INSERT INTO ec_product_search_pending VALUES (NEW.id, UUID(), CURRENT_TIMESTAMP(6))
        ON DUPLICATE KEY UPDATE revision=UUID(), queued_at=CURRENT_TIMESTAMP(6);
    END IF;
END$$

CREATE TRIGGER IF NOT EXISTS ec_product_search_delete AFTER DELETE ON ec_product
FOR EACH ROW
BEGIN
    INSERT INTO ec_product_search_pending VALUES (OLD.id, UUID(), CURRENT_TIMESTAMP(6))
    ON DUPLICATE KEY UPDATE revision=UUID(), queued_at=CURRENT_TIMESTAMP(6);
END$$
DELIMITER ;
