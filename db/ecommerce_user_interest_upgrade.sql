USE ecommerce_demo;

CREATE TABLE IF NOT EXISTS ec_user_interest (
  user_id      BIGINT NOT NULL,
  category_id  BIGINT NOT NULL,
  PRIMARY KEY (user_id, category_id),
  KEY idx_interest_category (category_id),
  CONSTRAINT fk_ec_interest_user FOREIGN KEY (user_id) REFERENCES ec_user(id) ON DELETE CASCADE,
  CONSTRAINT fk_ec_interest_category FOREIGN KEY (category_id) REFERENCES ec_category(id) ON DELETE CASCADE
) ENGINE=InnoDB COMMENT='买家关注的商品分类';
