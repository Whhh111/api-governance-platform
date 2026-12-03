-- Run against the governance database after schema.sql and any demo seed.
START TRANSACTION;

CREATE TEMPORARY TABLE buyer_query_tools (
  service_name VARCHAR(255) NOT NULL,
  path VARCHAR(512) NOT NULL,
  tool_name VARCHAR(128) NOT NULL PRIMARY KEY,
  description VARCHAR(255) NOT NULL
);

INSERT INTO buyer_query_tools (service_name, path, tool_name, description) VALUES
 ('test-api', '/test-api/ec/categories', 'buyer_categories', '查询商城商品分类'),
 ('test-api', '/test-api/ec/shops', 'buyer_shops', '查询营业中的店铺'),
 ('test-api', '/test-api/ec/shops/{id}', 'buyer_shop_detail', '按店铺 ID 查询店铺资料'),
 ('test-api', '/test-api/ec/products', 'buyer_products', '按店铺、分类、关键词或价格查询商城商品'),
 ('test-api', '/test-api/ec/products/{id}', 'buyer_product_detail', '按商品 ID 查询商品详情'),
 ('test-api', '/test-api/ec/products/sales-ranking', 'buyer_product_sales_ranking', '查询商品销量榜'),
 ('test-api', '/test-api/ec/stats', 'buyer_catalog_stats', '查询商城经营总览'),
 ('test-api', '/test-api/ec/stats/top-products', 'buyer_top_products', '查询热销商品'),
 ('test-api', '/test-api/ec/stats/category-sales', 'buyer_category_sales', '按商品分类查询销售统计'),
 ('test-api', '/test-api/ec/stats/daily-trend', 'buyer_daily_trend', '查询每日订单趋势'),
 ('test-api', '/test-api/ec/shop/me', 'buyer_profile', '查询当前登录买家的个人资料'),
 ('test-api', '/test-api/ec/shop/cart', 'buyer_cart', '查询当前登录买家的购物车'),
 ('test-api', '/test-api/ec/shop/orders', 'buyer_orders', '查询当前登录买家的订单列表，可按状态过滤'),
 ('test-api', '/test-api/ec/shop/orders/{id}', 'buyer_order_detail', '按订单 ID 查询当前登录买家的订单详情'),
 ('logistics-api', '/logistics-api/lg/carriers', 'buyer_carriers', '查询可用的物流承运商'),
 ('logistics-api', '/logistics-api/lg/stats', 'buyer_logistics_stats', '查询物流统计'),
 ('logistics-api', '/logistics-api/lg/my/shipments', 'buyer_shipments', '查询当前登录买家的运单列表，可按状态过滤'),
 ('logistics-api', '/logistics-api/lg/shipments/{id}', 'buyer_shipment_detail', '按运单 ID 查询当前登录买家的运单详情'),
 ('logistics-api', '/logistics-api/lg/shipments/by-order/{orderNo}', 'buyer_shipment_by_order', '按订单号查询当前登录买家的运单'),
 ('logistics-api', '/logistics-api/lg/tracking/{trackingNo}', 'buyer_tracking', '按运单号查询当前登录买家的物流轨迹');

INSERT INTO service (name, display_name, source, status, registry_type, registry_namespace, registry_ref)
SELECT names.service_name, names.display_name, 'both', 'managed', 'nacos', 'public',
       CONCAT('nacos:public:', names.service_name)
FROM (
  SELECT 'test-api' AS service_name, '电商服务' AS display_name
  UNION ALL SELECT 'logistics-api', '物流服务'
) names
WHERE NOT EXISTS (SELECT 1 FROM service s WHERE s.name = names.service_name AND s.deleted_at IS NULL)
ON DUPLICATE KEY UPDATE id = service.id;

CREATE TEMPORARY TABLE buyer_service_ids AS
SELECT s.name, MIN(s.id) AS id
FROM service s
WHERE s.name IN ('test-api', 'logistics-api') AND s.deleted_at IS NULL
GROUP BY s.name;

INSERT INTO api (service_id, method, path, name, description, version, status, source)
SELECT s.id, 'GET', b.path, b.description, b.description, 'v1', 'published', 'manual'
FROM buyer_query_tools b JOIN buyer_service_ids s ON s.name = b.service_name
ON DUPLICATE KEY UPDATE id = api.id;

INSERT INTO mcp_tool (api_id, tool_name, tool_description, mode, version, enabled)
SELECT a.id, b.tool_name, b.description, 'transparent', 'v1',
       IF(a.status IN ('published', 'deprecated') AND a.deleted_at IS NULL, 1, 0)
FROM buyer_query_tools b
JOIN buyer_service_ids s ON s.name = b.service_name
JOIN api a ON a.service_id = s.id AND a.method = 'GET' AND a.path = b.path AND a.version = 'v1'
ON DUPLICATE KEY UPDATE id = mcp_tool.id;

DROP TEMPORARY TABLE buyer_service_ids, buyer_query_tools;
COMMIT;
