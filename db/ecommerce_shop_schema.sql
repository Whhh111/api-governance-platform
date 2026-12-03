-- 电商前端所需扩展：登录密码、购物车
USE ecommerce_demo;

-- 用户表加密码字段（演示用，明文存储）
ALTER TABLE ec_user ADD COLUMN password VARCHAR(64) DEFAULT '123456' COMMENT '登录密码' AFTER phone;

-- 已有用户统一初始密码 123456
UPDATE ec_user SET password = '123456' WHERE password IS NULL OR password = '';

-- 购物车表
CREATE TABLE IF NOT EXISTS ec_cart (
  id         BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id    BIGINT NOT NULL COMMENT '用户ID',
  product_id BIGINT NOT NULL COMMENT '商品ID',
  quantity   INT NOT NULL DEFAULT 1 COMMENT '数量',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_product (user_id, product_id),
  KEY idx_user (user_id)
) ENGINE=InnoDB COMMENT='购物车';
