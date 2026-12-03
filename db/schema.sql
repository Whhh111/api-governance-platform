-- ============================================================
-- 统一 API 接入与治理平台 - 元数据表结构 (MySQL 8.0)
-- 说明: 网关数据面配置存 etcd, 本库只存控制面资产/治理/审计元数据
-- 约定: id BIGINT 自增主键; *_at DATETIME(3); 软删除用 deleted_at
-- ============================================================
CREATE DATABASE IF NOT EXISTS api_governance DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE api_governance;

-- ---------- 1. 组织与权限 ----------
CREATE TABLE team (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  code          VARCHAR(64)  NOT NULL COMMENT '团队编码, 用于 owner_team 引用',
  name          VARCHAR(128) NOT NULL COMMENT '团队名称',
  description   VARCHAR(512),
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_team_code (code)
) ENGINE=InnoDB COMMENT='团队, 数据权限按 owner_team 隔离';

CREATE TABLE platform_user (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  username      VARCHAR(64)  NOT NULL,
  display_name  VARCHAR(128),
  email         VARCHAR(128),
  is_admin      TINYINT NOT NULL DEFAULT 0 COMMENT '1=管理员可跨团队',
  status        VARCHAR(16)  NOT NULL DEFAULT 'active',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB COMMENT='平台用户';

CREATE TABLE user_team (
  user_id       BIGINT NOT NULL,
  team_code     VARCHAR(64) NOT NULL,
  role          VARCHAR(16) NOT NULL DEFAULT 'member' COMMENT 'owner/member/viewer',
  PRIMARY KEY (user_id, team_code)
) ENGINE=InnoDB COMMENT='用户-团队关系, 决定可见数据范围';

-- ---------- 2. 注册中心来源 ----------
CREATE TABLE registry_source (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  name          VARCHAR(128) NOT NULL COMMENT '来源名称',
  type          VARCHAR(32)  NOT NULL COMMENT 'nacos/consul/eureka/kubernetes',
  endpoint      VARCHAR(512) NOT NULL,
  namespace     VARCHAR(128) COMMENT 'namespace/group',
  prefix_filter VARCHAR(256) COMMENT '服务名前缀过滤',
  filter_config JSON COMMENT '黑白名单等同步范围配置',
  sync_interval_sec INT NOT NULL DEFAULT 300 COMMENT '全量对账周期, 默认5分钟',
  enabled       TINYINT NOT NULL DEFAULT 1,
  last_full_sync_at DATETIME(3),
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_source (type, namespace, name)
) ENGINE=InnoDB COMMENT='注册中心来源与同步范围配置';

-- ---------- 3. Service 服务 ----------
CREATE TABLE service (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  name            VARCHAR(255) NOT NULL COMMENT '服务名(注册中心名或手动登记名)',
  display_name    VARCHAR(255),
  description     TEXT,
  owner_team      VARCHAR(64)  COMMENT '负责团队 code; discovered 未认领时可为空',
  source          VARCHAR(16)  NOT NULL COMMENT 'manual/registry/both',
  lifecycle       VARCHAR(32)  COMMENT '生命周期标签, 如 core/generic/deprecated',
  status          VARCHAR(20)  NOT NULL DEFAULT 'discovered' COMMENT 'discovered/managed/stale/archived',
  registry_source_id BIGINT COMMENT '主注册中心来源',
  registry_type   VARCHAR(32),
  registry_namespace VARCHAR(128),
  registry_ref    VARCHAR(512) COMMENT '幂等键: registry_type+namespace+name 的规范化串',
  registry_snapshot JSON COMMENT '注册中心服务快照(实例数/健康摘要等)',
  registry_missing TINYINT NOT NULL DEFAULT 0 COMMENT '连续对账未发现标记',
  missing_rounds  INT NOT NULL DEFAULT 0 COMMENT '连续未发现次数, 达阈值(3)置 missing',
  claimed_by      BIGINT COMMENT '认领人 user_id',
  claimed_at      DATETIME(3),
  tags            JSON,
  deleted_at      DATETIME(3),
  created_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_registry_ref (registry_ref),
  KEY idx_status (status),
  KEY idx_owner_team (owner_team),
  KEY idx_name (name)
) ENGINE=InnoDB COMMENT='服务: 注册中心发现 + 人工认领双轨制';

CREATE TABLE service_instance (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  service_id    BIGINT NOT NULL,
  instance_key  VARCHAR(255) NOT NULL COMMENT 'host:port 或注册中心实例ID',
  health_status VARCHAR(16)  NOT NULL DEFAULT 'unknown' COMMENT 'healthy/unhealthy/unknown',
  weight        INT,
  last_heartbeat DATETIME(3),
  source        VARCHAR(16)  NOT NULL DEFAULT 'registry' COMMENT 'registry/probe',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_service_instance (service_id, instance_key),
  KEY idx_service (service_id)
) ENGINE=InnoDB COMMENT='实例健康摘要: 仅同步摘要, 不落明细, 避免与网关探活状态双源冲突';

CREATE TABLE service_aggregation (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  primary_id    BIGINT NOT NULL COMMENT '主服务',
  related_id    BIGINT NOT NULL COMMENT '被聚合的同名服务(不同注册中心)',
  relation_type VARCHAR(16) NOT NULL DEFAULT 'alias' COMMENT 'alias/group',
  created_by    BIGINT,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_pair (primary_id, related_id)
) ENGINE=InnoDB COMMENT='多注册中心同名服务的手动聚合关系, 不自动合并';

-- ---------- 4. API 接口资产 ----------
CREATE TABLE api (
  id              BIGINT PRIMARY KEY AUTO_INCREMENT,
  service_id      BIGINT NOT NULL,
  method          VARCHAR(16)  NOT NULL COMMENT 'GET/POST/...',
  path            VARCHAR(512) NOT NULL,
  name            VARCHAR(255) NOT NULL COMMENT '接口名称',
  description     TEXT,
  version         VARCHAR(32)  NOT NULL DEFAULT 'v1',
  status          VARCHAR(20)  NOT NULL DEFAULT 'draft' COMMENT 'draft/published/deprecated/offline',
  source          VARCHAR(20)  NOT NULL DEFAULT 'manual' COMMENT 'manual/openapi/traffic_discovery',
  owner           VARCHAR(64)  COMMENT '接口负责人',
  tags            JSON,
  sla             JSON COMMENT 'SLA 配置',
  params_schema   JSON COMMENT '参数定义',
  request_schema  JSON,
  response_schema JSON,
  error_codes     JSON,
  audit_fields    JSON COMMENT '审计字段配置',
  deprecated_at   DATETIME(3),
  deleted_at      DATETIME(3),
  created_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_api_version (service_id, method, path, version),
  KEY idx_service (service_id),
  KEY idx_status (status),
  KEY idx_path (path)
) ENGINE=InnoDB COMMENT='接口资产/契约: path 或 method 变更视为新建版本';

CREATE TABLE traffic_discovered_api (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  method        VARCHAR(16) NOT NULL,
  path          VARCHAR(512) NOT NULL,
  sample_count  INT NOT NULL DEFAULT 1,
  first_seen_at DATETIME(3) NOT NULL,
  last_seen_at  DATETIME(3) NOT NULL,
  service_id    BIGINT COMMENT '认领后归属服务',
  status        VARCHAR(16) NOT NULL DEFAULT 'pending' COMMENT 'pending/claimed/ignored',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_method_path (method, path)
) ENGINE=InnoDB COMMENT='从流量发现的待认领接口草稿';

-- ---------- 5. Route 路由关联 (1:N) ----------
CREATE TABLE api_route (
  id                BIGINT PRIMARY KEY AUTO_INCREMENT,
  api_id            BIGINT NOT NULL,
  gateway_route_id  VARCHAR(128) COMMENT '网关侧路由ID(APISIX route id)',
  env               VARCHAR(32)  NOT NULL COMMENT 'prod/staging/test',
  uri               VARCHAR(512) COMMENT '网关实际匹配URI',
  weight            INT NOT NULL DEFAULT 100,
  is_primary        TINYINT NOT NULL DEFAULT 0,
  match_config      JSON COMMENT 'path/header/host/consumer 匹配规则',
  traffic_policy    JSON COMMENT '灰度/重试/超时/熔断',
  status            VARCHAR(16) NOT NULL DEFAULT 'enabled' COMMENT 'enabled/disabled',
  created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_api (api_id),
  KEY idx_gateway_route (gateway_route_id)
) ENGINE=InnoDB COMMENT='接口-路由关联: 一个 API 可有多条路由';

-- ---------- 6. MCP Tool (0:N) ----------
CREATE TABLE mcp_tool (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  api_id        BIGINT COMMENT '透明网关模式关联 API; native 模式可为空',
  tool_name     VARCHAR(128) NOT NULL COMMENT '全局唯一工具名',
  tool_description TEXT COMMENT 'AI 语义描述, 与 API 契约描述分离存储',
  input_schema_override JSON COMMENT '输入 schema 覆盖(不污染 API 契约)',
  mode          VARCHAR(16) NOT NULL DEFAULT 'transparent' COMMENT 'transparent/native',
  server_id     BIGINT COMMENT 'native 模式挂载的 MCP Server',
  version       VARCHAR(32) NOT NULL DEFAULT 'v1',
  enabled       TINYINT NOT NULL DEFAULT 1,
  description_quality TINYINT COMMENT '描述质量评分, 用于 Agent 调用准确率治理',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_tool_name (tool_name),
  KEY idx_api (api_id),
  KEY idx_server (server_id)
) ENGINE=InnoDB COMMENT='MCP Tool: 接口的 AI 可调用视图';

CREATE TABLE mcp_tool_version (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  tool_id       BIGINT NOT NULL,
  version       VARCHAR(32) NOT NULL,
  tool_description TEXT,
  input_schema  JSON,
  status        VARCHAR(16) NOT NULL DEFAULT 'draft' COMMENT 'draft/published/deprecated',
  published_at  DATETIME(3),
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_tool_version (tool_id, version)
) ENGINE=InnoDB COMMENT='工具版本管理';

CREATE TABLE mcp_server (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  name          VARCHAR(128) NOT NULL,
  transport     VARCHAR(24)  NOT NULL DEFAULT 'stdio' COMMENT 'stdio/sse/streamable_http',
  command       VARCHAR(512) COMMENT 'stdio 启动命令',
  args          JSON,
  env_ref       VARCHAR(512) COMMENT '环境变量密钥引用, 不存明文',
  endpoint      VARCHAR(512) COMMENT '托管后对外地址',
  session_mode  VARCHAR(16)  NOT NULL DEFAULT 'stateless' COMMENT 'stateless/stateful',
  worker_count  INT NOT NULL DEFAULT 1 COMMENT '多 worker 共享子进程',
  status        VARCHAR(16)  NOT NULL DEFAULT 'stopped' COMMENT 'running/stopped/error',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_server_name (name)
) ENGINE=InnoDB COMMENT='原生 MCP Server 托管: stdio 转 HTTP/SSE + 生命周期';

-- ---------- 7. 消费者与凭证 ----------
CREATE TABLE consumer (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  name          VARCHAR(128) NOT NULL,
  type          VARCHAR(16)  NOT NULL COMMENT 'human/agent/service',
  owner_team    VARCHAR(64),
  description   TEXT,
  scopes        JSON COMMENT '粗粒度 scope 准入',
  status        VARCHAR(16)  NOT NULL DEFAULT 'active',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_consumer_name (name)
) ENGINE=InnoDB COMMENT='消费者(人或 Agent)';

CREATE TABLE credential (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  consumer_id   BIGINT NOT NULL,
  name          VARCHAR(128) NOT NULL,
  type          VARCHAR(16)  NOT NULL COMMENT 'jwt/apikey/oauth2',
  secret_ref    VARCHAR(512) COMMENT '凭证引用/哈希, 禁止明文落库',
  public_key    TEXT COMMENT 'JWT 验签公钥或 JWKS 引用',
  expires_at    DATETIME(3),
  revoked_at    DATETIME(3),
  status        VARCHAR(16)  NOT NULL DEFAULT 'active' COMMENT 'active/revoked/expired',
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_consumer (consumer_id),
  UNIQUE KEY uk_consumer_name (consumer_id, name)
) ENGINE=InnoDB COMMENT='访问凭证: 集中托管, 网关注入, 不进 Agent 上下文';

CREATE TABLE consumer_quota (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  consumer_id   BIGINT NOT NULL,
  scope         VARCHAR(16)  NOT NULL DEFAULT 'global' COMMENT 'global/api/tool',
  target_id     BIGINT COMMENT 'scope 对应的 api/tool ID',
  qps_limit     INT,
  daily_limit   BIGINT,
  enabled       TINYINT NOT NULL DEFAULT 1,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  KEY idx_consumer (consumer_id)
) ENGINE=InnoDB COMMENT='消费者级配额(含 MCP 工具配额)';

-- ---------- 8. 变更记录与审计 ----------
CREATE TABLE changelog (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  entity_type   VARCHAR(32)  NOT NULL COMMENT 'service/api/route/mcp_tool/mcp_server',
  entity_id     BIGINT NOT NULL,
  action        VARCHAR(16)  NOT NULL COMMENT 'create/update/delete/claim/publish/offline/restore',
  field         VARCHAR(64),
  old_value     TEXT,
  new_value     TEXT,
  is_breaking   TINYINT NOT NULL DEFAULT 0 COMMENT 'schema 变更是否 breaking',
  actor_id      BIGINT COMMENT '操作人',
  actor_name    VARCHAR(64),
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_entity (entity_type, entity_id),
  KEY idx_created (created_at)
) ENGINE=InnoDB COMMENT='变更记录: 谁/何时/字段/旧值新值, 对调用方可见';

CREATE TABLE audit_log (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  trace_id      VARCHAR(128),
  chain         VARCHAR(16)  NOT NULL COMMENT 'api/mcp',
  consumer_id   BIGINT,
  consumer_name VARCHAR(128),
  tool_name     VARCHAR(128) COMMENT 'MCP 调用工具名',
  method        VARCHAR(16),
  path          VARCHAR(512),
  status_code   INT,
  duration_ms   INT,
  error_code    VARCHAR(64),
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_consumer_time (consumer_id, created_at),
  KEY idx_tool_time (tool_name, created_at),
  KEY idx_trace (trace_id)
) ENGINE=InnoDB COMMENT='统一审计日志: API 与 MCP 链路共用, 不含密钥/敏感头';

-- ---------- 9. 健康检查与导入 ----------
CREATE TABLE health_check_result (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  target_type   VARCHAR(16)  NOT NULL COMMENT 'upstream/service',
  target_id     BIGINT NOT NULL,
  healthy       TINYINT NOT NULL,
  latency_ms    INT,
  error_code    VARCHAR(64),
  detail        JSON,
  checked_at    DATETIME(3) NOT NULL,
  KEY idx_target (target_type, target_id, checked_at)
) ENGINE=InnoDB COMMENT='主动探测结果(与请求量统计分离)';

CREATE TABLE openapi_import (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  service_id    BIGINT NOT NULL,
  source_name   VARCHAR(255) COMMENT 'OpenAPI 文件名/title',
  conflict_policy VARCHAR(16) NOT NULL DEFAULT 'skip' COMMENT 'overwrite/skip/new_version',
  imported_count INT NOT NULL DEFAULT 0,
  skipped_count INT NOT NULL DEFAULT 0,
  created_count INT NOT NULL DEFAULT 0,
  operator_id   BIGINT,
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  KEY idx_service (service_id)
) ENGINE=InnoDB COMMENT='OpenAPI 导入记录';

-- ---------- 10. 领域事件发件箱 ----------
CREATE TABLE event_outbox (
  id            BIGINT PRIMARY KEY AUTO_INCREMENT,
  event_id      VARCHAR(64)  NOT NULL COMMENT '全局唯一事件ID, 消费者幂等键',
  event_type    VARCHAR(64)  NOT NULL COMMENT 'service.claimed/api.published/tool.disabled 等',
  aggregate_type VARCHAR(32) NOT NULL COMMENT 'service/api/route/mcp_tool',
  aggregate_id  BIGINT NOT NULL,
  topic         VARCHAR(128) NOT NULL COMMENT 'MQ topic',
  payload       JSON NOT NULL COMMENT '事件体, 禁止包含密钥/敏感头',
  status        VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT 'pending/published/failed',
  retry_count   INT NOT NULL DEFAULT 0,
  next_retry_at DATETIME(3),
  published_at  DATETIME(3),
  created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  UNIQUE KEY uk_event_id (event_id),
  KEY idx_status_retry (status, next_retry_at),
  KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB COMMENT='本地事务发件箱: 业务写入与事件落库同事务, 异步投递MQ';
