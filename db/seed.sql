-- ============================================================
-- 统一 API 接入与治理平台 - 初始化演示数据
-- 可重复执行: 先清空业务表再插入
-- ============================================================
USE api_governance;

SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE changelog;
TRUNCATE TABLE audit_log;
TRUNCATE TABLE health_check_result;
TRUNCATE TABLE mcp_tool_version;
TRUNCATE TABLE mcp_tool;
TRUNCATE TABLE mcp_server;
TRUNCATE TABLE api_route;
TRUNCATE TABLE traffic_discovered_api;
TRUNCATE TABLE api;
TRUNCATE TABLE consumer_quota;
TRUNCATE TABLE credential;
TRUNCATE TABLE consumer;
TRUNCATE TABLE service_instance;
TRUNCATE TABLE service_aggregation;
TRUNCATE TABLE service;
TRUNCATE TABLE registry_source;
TRUNCATE TABLE user_team;
TRUNCATE TABLE platform_user;
TRUNCATE TABLE team;
TRUNCATE TABLE event_outbox;
SET FOREIGN_KEY_CHECKS = 1;

INSERT INTO team (code, name, description) VALUES
 ('platform', '平台团队', '网关与治理平台'),
 ('order', '订单团队', '订单服务'),
 ('user', '用户团队', '用户与权限'),
 ('inventory', '库存团队', '库存与履约');

INSERT INTO platform_user (username, display_name, email, is_admin) VALUES
 ('admin', '管理员', 'admin@example.com', 1),
 ('zhangsan', '张三', 'zhangsan@example.com', 0);

INSERT INTO user_team (user_id, team_code, role) VALUES (1, 'platform', 'owner'), (2, 'order', 'member');

INSERT INTO registry_source (name, type, endpoint, namespace, prefix_filter, enabled) VALUES
 ('nacos-prod', 'nacos', 'http://localhost:8848', 'public', '', 1),
 ('static-manual', 'static', '', '', '', 1);

INSERT INTO service (name, display_name, description, owner_team, source, lifecycle, status, registry_type, registry_namespace, registry_ref, registry_snapshot, claimed_by, claimed_at, tags) VALUES
 ('order-service', '订单服务', '订单创建/查询/取消', 'order', 'both', 'core', 'managed', 'nacos', 'public', 'nacos:public:order-service', JSON_OBJECT('instances', 3, 'healthy', 3), 1, NOW(), JSON_ARRAY('核心','交易')),
 ('user-service', '用户服务', '用户注册/登录/资料', 'user', 'registry', 'core', 'managed', 'nacos', 'public', 'nacos:public:user-service', JSON_OBJECT('instances', 2, 'healthy', 2), 1, NOW(), JSON_ARRAY('核心')),
 ('inventory-service', '库存服务', '库存扣减与查询', 'inventory', 'registry', 'core', 'managed', 'nacos', 'public', 'nacos:public:inventory-service', JSON_OBJECT('instances', 2, 'healthy', 1), NULL, NULL, JSON_ARRAY('交易')),
 ('payment-service', '支付服务', '支付网关对接', NULL, 'registry', 'generic', 'discovered', 'nacos', 'public', 'nacos:public:payment-service', JSON_OBJECT('instances', 1, 'healthy', 1), NULL, NULL, JSON_ARRAY()),
 ('notify-service', '通知服务', '消息通知', NULL, 'registry', 'generic', 'discovered', 'nacos', 'public', 'nacos:public:notify-service', JSON_OBJECT('instances', 1, 'healthy', 0), NULL, NULL, JSON_ARRAY()),
 ('legacy-report-service', '旧报表服务', '已下线注册中心', 'platform', 'manual', 'deprecated', 'stale', NULL, NULL, NULL, NULL, 1, NOW(), JSON_ARRAY('遗留'));

INSERT INTO service_instance (service_id, instance_key, health_status, weight, source) VALUES
 (1, '10.0.1.11:8080', 'healthy', 100, 'registry'),
 (1, '10.0.1.12:8080', 'healthy', 100, 'registry'),
 (1, '10.0.1.13:8080', 'healthy', 50, 'registry'),
 (2, '10.0.2.11:8080', 'healthy', 100, 'registry'),
 (2, '10.0.2.12:8080', 'healthy', 100, 'registry'),
 (3, '10.0.3.11:8080', 'healthy', 100, 'registry'),
 (3, '10.0.3.12:8080', 'unhealthy', 0, 'probe');

INSERT INTO api (service_id, method, path, name, description, version, status, source, owner, tags, sla, params_schema, request_schema, response_schema, error_codes) VALUES
 (1, 'POST', '/api/v1/orders', '创建订单', '创建新订单', 'v1', 'published', 'openapi', 'order-team', JSON_ARRAY('交易'), JSON_OBJECT('p99_ms', 300), JSON_OBJECT('customerId', 'string'), JSON_OBJECT('items', 'array'), JSON_OBJECT('orderId', 'string'), JSON_ARRAY('INVALID_PARAM')),
 (1, 'GET', '/api/v1/orders/{id}', '查询订单', '按 ID 查询订单详情', 'v1', 'published', 'openapi', 'order-team', JSON_ARRAY('交易'), JSON_OBJECT('p99_ms', 200), JSON_OBJECT('id', 'string'), NULL, JSON_OBJECT('orderId', 'string'), JSON_ARRAY('NOT_FOUND')),
 (1, 'DELETE', '/api/v1/orders/{id}', '取消订单', '取消未支付订单', 'v1', 'deprecated', 'manual', 'order-team', JSON_ARRAY('交易'), NULL, JSON_OBJECT('id', 'string'), NULL, NULL, NULL),
 (1, 'GET', '/api/v1/orders', '订单列表', '分页查询订单', 'v2', 'draft', 'manual', 'order-team', JSON_ARRAY(), NULL, JSON_OBJECT('page', 'int'), NULL, JSON_OBJECT('list', 'array'), NULL),
 (2, 'POST', '/api/v1/users/register', '用户注册', '新用户注册', 'v1', 'published', 'openapi', 'user-team', JSON_ARRAY('认证'), JSON_OBJECT('p99_ms', 500), JSON_OBJECT('phone', 'string'), NULL, JSON_OBJECT('userId', 'string'), NULL),
 (2, 'POST', '/api/v1/auth/login', '用户登录', '账号密码登录', 'v1', 'published', 'openapi', 'user-team', JSON_ARRAY('认证'), JSON_OBJECT('p99_ms', 300), JSON_OBJECT('username', 'string'), NULL, JSON_OBJECT('token', 'string'), NULL),
 (2, 'GET', '/api/v1/users/{id}', '查询用户', '按 ID 查询用户资料', 'v1', 'offline', 'manual', 'user-team', JSON_ARRAY(), NULL, JSON_OBJECT('id', 'string'), NULL, NULL, NULL),
 (3, 'POST', '/api/v1/inventory/deduct', '扣减库存', '扣减 SKU 库存', 'v1', 'published', 'manual', 'inventory-team', JSON_ARRAY('交易'), JSON_OBJECT('p99_ms', 150), JSON_OBJECT('skuId', 'string'), NULL, NULL, NULL),
 (3, 'GET', '/api/v1/inventory/{skuId}', '查询库存', '查询 SKU 库存余量', 'v1', 'published', 'manual', 'inventory-team', JSON_ARRAY(), NULL, JSON_OBJECT('skuId', 'string'), NULL, NULL, NULL),
 (4, 'GET', '/api/v1/payments/{id}', '查询支付单', '支付单详情', 'v1', 'draft', 'traffic_discovery', NULL, JSON_ARRAY(), NULL, JSON_OBJECT('id', 'string'), NULL, NULL, NULL);

INSERT INTO traffic_discovered_api (method, path, sample_count, first_seen_at, last_seen_at, status) VALUES
 ('GET', '/api/v1/payments/{id}', 128, NOW() - INTERVAL 3 DAY, NOW(), 'pending'),
 ('POST', '/api/v1/notify/send', 45, NOW() - INTERVAL 2 DAY, NOW(), 'pending');

INSERT INTO api_route (api_id, gateway_route_id, env, uri, weight, is_primary, match_config, traffic_policy, status) VALUES
 (1, 'route-order-prod', 'prod', '/api/v1/orders', 100, 1, JSON_OBJECT('methods', JSON_ARRAY('POST')), JSON_OBJECT('timeout', 3, 'retries', 2), 'enabled'),
 (2, 'route-order-prod', 'prod', '/api/v1/orders/*', 100, 1, JSON_OBJECT('methods', JSON_ARRAY('GET')), JSON_OBJECT('timeout', 2), 'enabled'),
 (5, 'route-user-prod', 'prod', '/api/v1/users/register', 100, 1, NULL, JSON_OBJECT('timeout', 5), 'enabled'),
 (6, 'route-user-prod', 'prod', '/api/v1/auth/login', 100, 1, NULL, JSON_OBJECT('timeout', 3), 'enabled'),
 (8, 'route-inventory-prod', 'prod', '/api/v1/inventory/deduct', 100, 1, NULL, JSON_OBJECT('timeout', 2, 'circuitBreaker', TRUE), 'enabled'),
 (2, 'route-order-gray', 'staging', '/api/v1/orders/*', 20, 0, JSON_OBJECT('headers', JSON_OBJECT('x-gray', 'true')), NULL, 'enabled');

INSERT INTO mcp_tool (api_id, tool_name, tool_description, input_schema_override, mode, version, enabled, description_quality) VALUES
 (1, 'create_order', '创建新订单。当用户要求下单、购买、创建订单时调用。需要客户ID和商品清单。', NULL, 'transparent', 'v1', 1, 85),
 (2, 'get_order', '查询订单详情。根据订单ID返回订单状态、金额、商品明细。', NULL, 'transparent', 'v1', 1, 90),
 (5, 'register_user', '用户注册。根据手机号注册新用户账号。', NULL, 'transparent', 'v1', 1, 70),
 (6, 'login', '用户登录。根据用户名和密码登录并返回访问令牌。', NULL, 'transparent', 'v1', 1, 88),
 (8, 'deduct_inventory', '扣减库存。根据SKU ID扣减库存数量。', NULL, 'transparent', 'v1', 0, 60);

INSERT INTO mcp_server (name, transport, command, endpoint, session_mode, worker_count, status) VALUES
 ('order-native-server', 'stdio', 'node /opt/mcp/order-server.js', 'http://mcp-gateway:3000/servers/order', 'stateful', 2, 'running');

INSERT INTO consumer (name, type, owner_team, description, scopes, status) VALUES
 ('web-app', 'human', 'platform', '管理门户前端', JSON_ARRAY('api:read','api:write'), 'active'),
 ('order-agent', 'agent', 'order', '订单智能体', JSON_ARRAY('tool:create_order','tool:get_order'), 'active'),
 ('inventory-agent', 'agent', 'inventory', '库存智能体', JSON_ARRAY('tool:deduct_inventory'), 'active'),
 ('partner-service', 'service', NULL, '合作方系统', JSON_ARRAY('api:read'), 'active');

INSERT INTO consumer_quota (consumer_id, scope, qps_limit, daily_limit) VALUES
 (1, 'global', 100, 1000000),
 (2, 'tool', 20, 10000),
 (3, 'tool', 10, 5000),
 (4, 'global', 5, 10000);

INSERT INTO changelog (entity_type, entity_id, action, field, old_value, new_value, is_breaking, actor_name) VALUES
 ('service', 1, 'claim', 'status', 'discovered', 'managed', 0, '管理员'),
 ('api', 1, 'publish', 'status', 'draft', 'published', 0, '管理员'),
 ('api', 3, 'update', 'status', 'published', 'deprecated', 0, '张三'),
 ('mcp_tool', 1, 'create', NULL, NULL, 'create_order', 0, '管理员'),
 ('api', 2, 'update', 'response_schema', '{"orderId":"string"}', '{"orderId":"string","status":"string"}', 1, '张三'),
 ('service', 3, 'update', 'registry_snapshot', '{"instances":2,"healthy":2}', '{"instances":2,"healthy":1}', 0, 'system');

INSERT INTO audit_log (trace_id, chain, consumer_id, consumer_name, tool_name, method, path, status_code, duration_ms, error_code, created_at) VALUES
 ('t-0001', 'mcp', 2, 'order-agent', 'create_order', 'POST', '/api/v1/orders', 200, 145, NULL, NOW() - INTERVAL 2 MINUTE),
 ('t-0002', 'api', 1, 'web-app', NULL, 'GET', '/api/v1/orders/1001', 200, 89, NULL, NOW() - INTERVAL 5 MINUTE),
 ('t-0003', 'mcp', 3, 'inventory-agent', 'deduct_inventory', 'POST', '/api/v1/inventory/deduct', 200, 212, NULL, NOW() - INTERVAL 12 MINUTE),
 ('t-0004', 'mcp', 2, 'order-agent', 'get_order', 'GET', '/api/v1/orders/9999', 404, 67, 'NOT_FOUND', NOW() - INTERVAL 20 MINUTE),
 ('t-0005', 'api', 4, 'partner-service', NULL, 'GET', '/api/v1/inventory/SKU001', 200, 120, NULL, NOW() - INTERVAL 1 HOUR),
 ('t-0006', 'mcp', 2, 'order-agent', 'create_order', 'POST', '/api/v1/orders', 500, 3010, 'UPSTREAM_TIMEOUT', NOW() - INTERVAL 2 HOUR),
 ('t-0007', 'api', 1, 'web-app', NULL, 'POST', '/api/v1/auth/login', 200, 156, NULL, NOW() - INTERVAL 3 HOUR),
 ('t-0008', 'mcp', 3, 'inventory-agent', 'deduct_inventory', 'POST', '/api/v1/inventory/deduct', 429, 12, 'RATE_LIMITED', NOW() - INTERVAL 5 HOUR);

INSERT INTO health_check_result (target_type, target_id, healthy, latency_ms, checked_at) VALUES
 ('upstream', 1, 1, 23, NOW()), ('upstream', 2, 1, 31, NOW()),
 ('upstream', 3, 0, 3000, NOW()), ('upstream', 4, 1, 45, NOW());

INSERT INTO event_outbox (event_id, event_type, aggregate_type, aggregate_id, topic, payload, status, published_at) VALUES
 ('evt-0001', 'service.claimed', 'service', 1, 'governance.service', JSON_OBJECT('serviceId', 1, 'ownerTeam', 'order'), 'published', NOW()),
 ('evt-0002', 'api.published', 'api', 1, 'governance.api', JSON_OBJECT('apiId', 1), 'published', NOW());

SELECT 'seed done' AS result;
