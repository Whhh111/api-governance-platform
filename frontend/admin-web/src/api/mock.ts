// 前端雏形 mock 数据：后端未启动时提供演示数据。
// 后端就绪后把 src/main.ts 里的 USE_MOCK 改为 false 即可走真实 API。
const now = Date.now()
const fmt = (offsetMin: number) => new Date(now - offsetMin * 60000).toLocaleString('zh-CN', { hour12: false })

export const mockData: Record<string, any> = {
  '/dashboard/overview': {
    services: 6, managedServices: 3, discoveredServices: 2,
    apis: 10, publishedApis: 5, routes: 6, tools: 5, consumers: 4,
    audit24h: 8, error24h: 3,
    apiStatus: [
      { name: 'draft', value: 2 }, { name: 'published', value: 5 },
      { name: 'deprecated', value: 1 }, { name: 'offline', value: 2 }
    ],
    recentChanges: [
      { createdAt: fmt(5), entityType: 'api', action: 'publish', field: 'status', newValue: 'published', actorName: '管理员' },
      { createdAt: fmt(32), entityType: 'api', action: 'update', field: 'response_schema', newValue: '{orderId,status}', actorName: '张三', isBreaking: 1 },
      { createdAt: fmt(90), entityType: 'service', action: 'claim', field: 'status', newValue: 'managed', actorName: '管理员' },
      { createdAt: fmt(180), entityType: 'mcp_tool', action: 'create', field: null, newValue: 'create_order', actorName: '管理员' },
      { createdAt: fmt(420), entityType: 'api', action: 'update', field: 'status', newValue: 'deprecated', actorName: '张三' }
    ]
  },
  '/services/page': {
    total: 6,
    records: [
      { id: 1, name: 'order-service', displayName: '订单服务', source: 'both', status: 'managed', ownerTeam: 'order', apiCount: 4, toolCount: 2, createdAt: fmt(10080) },
      { id: 2, name: 'user-service', displayName: '用户服务', source: 'registry', status: 'managed', ownerTeam: 'user', apiCount: 3, toolCount: 2, createdAt: fmt(9000) },
      { id: 3, name: 'inventory-service', displayName: '库存服务', source: 'registry', status: 'managed', ownerTeam: 'inventory', apiCount: 2, toolCount: 1, createdAt: fmt(7200) },
      { id: 4, name: 'payment-service', displayName: '支付服务', source: 'registry', status: 'discovered', ownerTeam: null, apiCount: 1, toolCount: 0, createdAt: fmt(240) },
      { id: 5, name: 'notify-service', displayName: '通知服务', source: 'registry', status: 'discovered', ownerTeam: null, apiCount: 0, toolCount: 0, createdAt: fmt(120) },
      { id: 6, name: 'legacy-report-service', displayName: '旧报表服务', source: 'manual', status: 'stale', ownerTeam: 'platform', apiCount: 0, toolCount: 0, createdAt: fmt(20000) }
    ]
  },
  '/apis/page': {
    total: 10,
    records: [
      { id: 1, serviceId: 1, method: 'POST', path: '/api/v1/orders', name: '创建订单', serviceName: 'order-service', version: 'v1', status: 'published', source: 'openapi', owner: 'order-team' },
      { id: 2, serviceId: 1, method: 'GET', path: '/api/v1/orders/{id}', name: '查询订单', serviceName: 'order-service', version: 'v1', status: 'published', source: 'openapi', owner: 'order-team' },
      { id: 3, serviceId: 1, method: 'DELETE', path: '/api/v1/orders/{id}', name: '取消订单', serviceName: 'order-service', version: 'v1', status: 'deprecated', source: 'manual', owner: 'order-team' },
      { id: 4, serviceId: 1, method: 'GET', path: '/api/v1/orders', name: '订单列表', serviceName: 'order-service', version: 'v2', status: 'draft', source: 'manual', owner: 'order-team' },
      { id: 5, serviceId: 2, method: 'POST', path: '/api/v1/users/register', name: '用户注册', serviceName: 'user-service', version: 'v1', status: 'published', source: 'openapi', owner: 'user-team' },
      { id: 6, serviceId: 2, method: 'POST', path: '/api/v1/auth/login', name: '用户登录', serviceName: 'user-service', version: 'v1', status: 'published', source: 'openapi', owner: 'user-team' },
      { id: 7, serviceId: 2, method: 'GET', path: '/api/v1/users/{id}', name: '查询用户', serviceName: 'user-service', version: 'v1', status: 'offline', source: 'manual', owner: 'user-team' },
      { id: 8, serviceId: 3, method: 'POST', path: '/api/v1/inventory/deduct', name: '扣减库存', serviceName: 'inventory-service', version: 'v1', status: 'published', source: 'manual', owner: 'inventory-team' },
      { id: 9, serviceId: 3, method: 'GET', path: '/api/v1/inventory/{skuId}', name: '查询库存', serviceName: 'inventory-service', version: 'v1', status: 'published', source: 'manual', owner: 'inventory-team' },
      { id: 10, serviceId: 4, method: 'GET', path: '/api/v1/payments/{id}', name: '查询支付单', serviceName: 'payment-service', version: 'v1', status: 'draft', source: 'traffic_discovery', owner: null }
    ]
  },
  '/routes/page': {
    total: 6,
    records: [
      { id: 1, gatewayRouteId: 'route-order-prod', apiName: '创建订单', env: 'prod', uri: '/api/v1/orders', weight: 100, isPrimary: 1, status: 'enabled' },
      { id: 2, gatewayRouteId: 'route-order-prod', apiName: '查询订单', env: 'prod', uri: '/api/v1/orders/*', weight: 100, isPrimary: 1, status: 'enabled' },
      { id: 3, gatewayRouteId: 'route-user-prod', apiName: '用户注册', env: 'prod', uri: '/api/v1/users/register', weight: 100, isPrimary: 1, status: 'enabled' },
      { id: 4, gatewayRouteId: 'route-user-prod', apiName: '用户登录', env: 'prod', uri: '/api/v1/auth/login', weight: 100, isPrimary: 1, status: 'enabled' },
      { id: 5, gatewayRouteId: 'route-inventory-prod', apiName: '扣减库存', env: 'prod', uri: '/api/v1/inventory/deduct', weight: 100, isPrimary: 1, status: 'enabled' },
      { id: 6, gatewayRouteId: 'route-order-gray', apiName: '查询订单', env: 'staging', uri: '/api/v1/orders/*', weight: 20, isPrimary: 0, status: 'enabled' }
    ]
  },
  '/tools/page': {
    total: 5,
    records: [
      { id: 1, toolName: 'create_order', toolDescription: '创建新订单。当用户要求下单、购买、创建订单时调用。需要客户ID和商品清单。', apiName: '创建订单', mode: 'transparent', descriptionQuality: 85, enabled: 1 },
      { id: 2, toolName: 'get_order', toolDescription: '查询订单详情。根据订单ID返回订单状态、金额、商品明细。', apiName: '查询订单', mode: 'transparent', descriptionQuality: 90, enabled: 1 },
      { id: 3, toolName: 'register_user', toolDescription: '用户注册。根据手机号注册新用户账号。', apiName: '用户注册', mode: 'transparent', descriptionQuality: 70, enabled: 1 },
      { id: 4, toolName: 'login', toolDescription: '用户登录。根据用户名和密码登录并返回访问令牌。', apiName: '用户登录', mode: 'transparent', descriptionQuality: 88, enabled: 1 },
      { id: 5, toolName: 'deduct_inventory', toolDescription: '扣减库存。根据SKU ID扣减库存数量。', apiName: '扣减库存', mode: 'transparent', descriptionQuality: 60, enabled: 0 }
    ]
  },
  '/consumers/page': {
    total: 4,
    records: [
      { id: 1, name: 'web-app', type: 'human', ownerTeam: 'platform', description: '管理门户前端', scopes: '["api:read","api:write"]', status: 'active' },
      { id: 2, name: 'order-agent', type: 'agent', ownerTeam: 'order', description: '订单智能体', scopes: '["tool:create_order","tool:get_order"]', status: 'active' },
      { id: 3, name: 'inventory-agent', type: 'agent', ownerTeam: 'inventory', description: '库存智能体', scopes: '["tool:deduct_inventory"]', status: 'active' },
      { id: 4, name: 'partner-service', type: 'service', ownerTeam: null, description: '合作方系统', scopes: '["api:read"]', status: 'active' }
    ]
  },
  '/audit/page': {
    total: 8,
    records: [
      { id: 1, createdAt: fmt(2), chain: 'mcp', consumerName: 'order-agent', toolName: 'create_order', method: 'POST', path: '/api/v1/orders', statusCode: 200, durationMs: 145, errorCode: null, traceId: 't-0001' },
      { id: 2, createdAt: fmt(5), chain: 'api', consumerName: 'web-app', toolName: null, method: 'GET', path: '/api/v1/orders/1001', statusCode: 200, durationMs: 89, errorCode: null, traceId: 't-0002' },
      { id: 3, createdAt: fmt(12), chain: 'mcp', consumerName: 'inventory-agent', toolName: 'deduct_inventory', method: 'POST', path: '/api/v1/inventory/deduct', statusCode: 200, durationMs: 212, errorCode: null, traceId: 't-0003' },
      { id: 4, createdAt: fmt(20), chain: 'mcp', consumerName: 'order-agent', toolName: 'get_order', method: 'GET', path: '/api/v1/orders/9999', statusCode: 404, durationMs: 67, errorCode: 'NOT_FOUND', traceId: 't-0004' },
      { id: 5, createdAt: fmt(60), chain: 'api', consumerName: 'partner-service', toolName: null, method: 'GET', path: '/api/v1/inventory/SKU001', statusCode: 200, durationMs: 120, errorCode: null, traceId: 't-0005' },
      { id: 6, createdAt: fmt(120), chain: 'mcp', consumerName: 'order-agent', toolName: 'create_order', method: 'POST', path: '/api/v1/orders', statusCode: 500, durationMs: 3010, errorCode: 'UPSTREAM_TIMEOUT', traceId: 't-0006' },
      { id: 7, createdAt: fmt(180), chain: 'api', consumerName: 'web-app', toolName: null, method: 'POST', path: '/api/v1/auth/login', statusCode: 200, durationMs: 156, errorCode: null, traceId: 't-0007' },
      { id: 8, createdAt: fmt(300), chain: 'mcp', consumerName: 'inventory-agent', toolName: 'deduct_inventory', method: 'POST', path: '/api/v1/inventory/deduct', statusCode: 429, durationMs: 12, errorCode: 'RATE_LIMITED', traceId: 't-0008' }
    ]
  },
  '/changelog/page': { total: 6, records: [] },
  '/teams': [
    { id: 1, code: 'platform', name: '平台团队' },
    { id: 2, code: 'order', name: '订单团队' },
    { id: 3, code: 'user', name: '用户团队' },
    { id: 4, code: 'inventory', name: '库存团队' }
  ]
}
