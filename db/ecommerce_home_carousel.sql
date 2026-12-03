USE ecommerce_demo;

CREATE TABLE IF NOT EXISTS ec_home_carousel (
  id TINYINT NOT NULL PRIMARY KEY,
  slides JSON NOT NULL
) ENGINE=InnoDB;
