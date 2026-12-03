# 统一 API 接入与治理平台 · 设计说明 v1

> 定位：网关控制面 + 治理平台，不是业务中台。数据面复用 Apache APISIX，不自研。
> 两条链路（传统 API / AI Agent）共享同一套认证、限流、可观测、审计基础设施。

---

## 一、架构图（文字版）

```
                        ┌──────────────── 控制面 Control Plane ────────────────┐
                        │  管理门户(Vue3)  接口目录/工具目录  开发者自助         │
                        │        ↓ REST                                        │
                        │  管理后端(Spring Boot)                                │
                        │   ├ Service/API/Route/Tool 资产管理 + 状态机           │
                        │   ├ Auth-Service(登录/签发/撤销/规则)                  │
                        │   ├ Registry-Sync(Nacos/Consul/Eureka/K8s)            │
                        │   └ MCP-Registry(工具注册/OpenAPI导入/描述模板)        │
                        │   ↓下发配置   ↓规则/凭证快照   ↓领域事件               │
                        │ etcd(APISIX配置)  Redis(热状态)   MQ(异步事件)          │
                        │                                       ↓                │
                        │                              本地缓存(业务服务)         │
                        └──────────────────────────────────────────────────────┘
                                        │ 元数据
                                        ↓
                                  MySQL(资产/审计/变更)

  传统链路：
  Client ──HTTPS──▶ [APISIX 数据面] ──▶ 微服务 A / B / C
                       │ 认证·限流·重试·超时·熔断·主动/被动健康检查
                       │ Prometheus 插件 → Prometheus → Grafana(告警)

  AI 链路：
  Agent ──MCP(JSON-RPC)──▶ [MCP Gateway] ──▶ 同一批微服务
                              │  ├ 透明网关: REST→Tool 协议翻译
                              │  ├ 原生托管: stdio→HTTP/SSE + 会话/子进程管理
                              │  └ 复用 APISIX 插件链(认证/限流/审计)
                              │ 凭证集中注入, Agent 上下文不暴露密钥
```

**关键边界**

- 网关层：认证(JWT 验签/有效期/身份提取)、粗粒度 scope、限流、畸形请求拦截、移除伪造同名 Header。
- Auth-Service：登录、Token 签发/撤销、规则管理、异步下发；不做每请求同步强依赖。
- 业务服务层：基于可信身份 + 资源状态做细粒度业务授权。网关不写业务态授权。
- 健康检查与请求量统计是两条独立采集链路，互不借用状态。

---

## 二、技术选型与取舍

| 组件 | 选型 | 理由 | 取舍 / 备选 |
|---|---|---|---|
| 网关数据面 | **Apache APISIX 3.x + etcd** | 动态路由热更新、插件体系完善(认证/限流/健康检查/Prometheus)、多注册中心发现、性能成熟 | 团队需运维 etcd；备选 Spring Cloud Gateway：Java 生态亲和、学习成本低，但动态配置/可观测/插件需自建，规模大时性能与生态不如 APISIX。团队强依赖 Java 且服务少才选 SCG |
| MCP Gateway | **Java 17 + Spring WebFlux + Spring AI MCP SDK** | 团队 Java 栈熟悉；WebFlux 天然适配 SSE/Streamable HTTP；MCP SDK 支持工具注册与 stdio 桥接 | Go 性能更好但团队成本高；一期先透明网关，原生托管二期 |
| 控制面后端 | **Spring Boot 3 + MyBatis-Plus + MySQL 8** | 团队熟悉，CRUD/状态机/审计快速落地 | 无 |
| 控制面前端 | **Vue 3 + Vite + Element Plus + TypeScript** | 团队既有栈，组件齐全 | 无 |
| 注册中心同步 | 定时全量对账(5min) + 事件增量 | 幂等、抗抖动(连续3次才置 missing) | 事件增量一期可先不做 |
| 可观测 | Prometheus + Grafana + Alertmanager | 事实标准；APISIX/MCP Gateway 直接暴露指标 | 指标端口走私有网络，标签基数受控 |
| Redis 7 | 限流计数 / Token 撤销 / 规则快照 / MCP 会话 | 多网关实例共享热状态；APISIX limit-count / consumer-restriction 原生支持；带 TTL 可重建 | 主从 + Sentinel 起步，会话量大再上 Cluster；仅做派生状态，不做配置真相源 |
| 消息队列 | Kafka 首选（审计 / 流量采样），RocketMQ / RabbitMQ 备选 | 审计与注册中心事件高吞吐、可重放；数据面 fire-and-forget 不阻塞请求 | 一期审计量小可先直写 MySQL；引入后须配 outbox + 消费者幂等 |
| 鉴权 | JWT(RS256) + API Key, 凭证集中托管 | 网关注入凭证，网关与业务服务共享可信身份 | OAuth2 预留 |
| 部署 | Docker Compose(一期) → K8s(二期) | 一期快速可运行 | - |

**指标三层**：核心(请求总量/QPS/错误率/P99/健康实例数/饱和度,常抓常告警) · 运营(流量占比/消费者量) · 诊断(错误码分布/失败模式,仅排查)。标签只用 route/upstream/consumer，禁用 user_id 与完整 URL。

---

## 三、代码仓库目录结构

```
api-governance-platform/
├── docs/
│   ├── DESIGN.md                 # 本文档
│   └── ARCHITECTURE.md           # 架构图与决策记录(ADR)
├── db/
│   ├── schema.sql                # 元数据表结构
│   └── seed.sql                  # 初始化数据
├── deploy/
│   ├── docker-compose.yml        # 一期: apisix/etcd/mysql/prometheus/grafana/mcp-gateway
│   ├── apisix/
│   │   ├── apisix.yaml           # 声明式路由/插件示例
│   │   └── config.yaml           # admin/prometheus 端口
│   ├── prometheus/prometheus.yml
│   └── grafana/dashboards/       # 网关总览/MCP 工具/健康检查
├── control-plane/
│   ├── admin-api/                # Spring Boot 管理后端
│   │   ├── common/               # 统一响应/异常/校验
│   │   ├── security/             # JWT/消费者身份/团队数据权限
│   │   ├── service/              # Service 认领与同步
│   │   ├── api/                  # API 资产 CRUD + 状态机 + changelog
│   │   ├── route/                # 路由关联 + APISIX Admin 下发
│   │   ├── mcp/                  # 工具注册/版本/描述模板/OpenAPI 导入
│   │   ├── registry/             # Nacos/Consul/Eureka/K8s 适配器
│   │   ├── auth/                 # 登录/凭证/规则
│   │   └── observability/        # 指标/Audit
│   └── admin-web/                # Vue3 管理门户
│       └── src/{api,views,router,stores,layout,components}
├── mcp-gateway/                  # 独立部署的 MCP 翻译层
│   ├── transport/                # stdio / SSE / Streamable HTTP
│   ├── translator/               # JSON-RPC tools/call ↔ HTTP
│   ├── registry/                 # 工具目录热加载
│   ├── plugin/                   # 认证/限流/审计(复用 APISIX 语义)
│   └── host/                     # 子进程生命周期 + session 管理
├── tests/
│   ├── contract/                 # 契约与 schema 校验
│   └── e2e/                      # 关键链路用例
└── README.md
```

> 落地说明（2026-12-02）：上图为目标架构蓝图。当前实际代码分为两组——
> `control-plane/` 放治理平台（admin-api、admin-web）；`business-services/` 为业务服务统一目录（test-api、logistics-api、merchant-api 三个后端 + ec-web、merchant-web 两个前端），并含 Maven 聚合父 `pom.xml` 可一次编译全部业务后端。
>
> 补充（Dubbo）：业务服务间调用已由「HTTP + DiscoveryClient」统一替换为 **Apache Dubbo 3.2.14**，
> 注册中心复用 Nacos 并采用**接口级注册**（`register-mode: interface`），与 Spring Cloud 的**应用级注册**互不覆盖。

> 补充（交易链路加固，2026-12-03）：按「电商+物流一体化」方案落地——
> 订单状态机唯一真相源（`OrderStateMachine` + `ec_order_state_log`）、库存两道闸门（预扣 `locked_stock` / 确认 / 释放，`ec_stock_flow` 幂等流水）、
> 待支付 15 分钟超时自动取消、本地消息表 `ec_outbox` 兜底事件、
> 承运商适配层（`CarrierAdapter` createWaybill/queryTrack/cancelWaybill + 7 家适配器）、
> 对账中心 `reconcile-api`(8084) 做数量/明细/状态三层对账（`reconcile_demo.rc_diff` / `rc_run_log`，Dubbo 消费两域 RPC）。
> SQL 见 `db/ecommerce_hardening_upgrade.sql`。分库分表 / MQ / ES / Seata 按「落地路径」原则留到规模期再上。
> RPC 契约集中在 `business-services/biz-api`（`EcommerceRpcService` / `LogisticsRpcService` + 6 个 DTO），
> 提供方 `@DubboService`、消费方 `@DubboReference`，Dubbo 协议端口 20881/20882/20883。
> 原 HTTP `/ec/internal/*`、`/lg/ops/*` 仅保留给前端与调试，不再承担服务间通信。

---

## 四、数据模型与状态机定义

### 4.1 四层对象模型（职责分离，引用不替代）

```
Service (服务)
  └── API (接口/契约)
        ├── Route (网关路由, 1:N — 负责流量)
        └── MCP Tool (AI 视图, 0:N — 负责工具化)
```

- **接口是资产**：描述契约(method/path/schema/error_codes/sla)。
- **路由是流量**：承载 env/weight/灰度/重试/超时/熔断，可多条。
- **Tool 是 AI 视图**：`tool_description` 与 `input_schema_override` 单独存，不污染 API 契约；一个 API 可暴露多个 Tool。
- 三者通过外键引用，互不替代；API 下线联动禁用 Route 与 Tool。

### 4.2 Service 状态机

```
   discovered ──认领(填 owner_team)──▶ managed
       │                                  │
       │ 超30天未认领                      ├─ 注册中心消失且无人工登记(连续3次)
       ▼                                  │      ▼
    archived ──恢复──▶ discovered        stale ◀──┘
                                          │
                        注册中心消失但有人工登记 → 保持 managed, 置 registry_missing=1
```

- 只有 **managed** 可挂 API / 生成 Route / 暴露 Tool。
- discovered 下发现的接口只能是 draft 且标注未认领。
- stale 禁止新增路由绑定，已有路由告警但不自动摘除。
- archived 自动禁用关联 MCP Tool。
- 幂等匹配键：`registry_type + namespace + name`（uk_registry_ref）。

### 4.3 API 状态机

```
   draft ──发布──▶ published ──弃用──▶ deprecated ──下线──▶ offline
     │                                                        │
     └──物理删除(唯一允许)                          恢复◀────────┘
```

- path/method 变更 = 新建版本(uk_api_version 含 version)，不原地改。
- schema 变更标记 `is_breaking`，写 changelog。
- 所有修改写 changelog(谁/何时/字段/旧值/新值)。
- **删除约束**：published/deprecated/offline 不允许物理删除；offline 前做引用检查(Route/Tool/近7与30天调用)，有引用给影响面清单，要求解绑或确认级联。
- deprecated 在网关响应头加 `Deprecation`；offline 自动禁用路由与 Tool；下线保留元数据与历史指标，可恢复。

### 4.4 变更 / 审计

- changelog：资产字段级变更，对调用方可见。
- audit_log：API 与 MCP 共用；MCP 字段含 Tool名/方法/路径/状态码/耗时/消费者身份；不落密钥与敏感头。

---

## 五、第一阶段任务拆解与验收标准

> 目标：传统 API 网关闭环（可运行 docker-compose + 路由/插件 + 指标告警 + 健康检查）。

| # | 任务 | 交付物 | 验收标准 |
|---|---|---|---|
| 1 | 基础设施编排 | deploy/docker-compose.yml + apisix/etcd/mysql/prometheus/grafana 配置 | `docker compose up -d` 一键起全栈，健康检查全绿 |
| 2 | 声明式路由示例 | apisix.yaml：静态上游 + 路径/Header/Host 匹配 + 权重灰度 | 3 条示例路由 curl 验证命中正确，权重生效 |
| 3 | 网关层鉴权 | JWT 验签/有效期/身份透传/伪造 Header 移除 + 粗粒度 scope | 无 Token 401、过期 401、越权 scope 403、伪造 Header 被剥离 |
| 4 | 限流与韧性 | 限流插件 + 重试/超时/熔断配置 | 压测触发限流返回 429；下游超时触发熔断与重试 |
| 5 | 可观测性 | APISIX prometheus 插件 + Prometheus 抓取 + Grafana 总览盘 + 告警规则 | /metrics 有 route/upstream/consumer 三维标签；P99/错误率可查；模拟错误触发告警 |
| 6 | 健康检查 | 主动探测 + 被动失败率摘除 | 下线后端实例后探活标记 unhealthy 并从上游摘除；恢复后自动加入 |
| 7 | 基础文档 | README：启动/配置/验证步骤 | 按 README 可在干净环境复现 1-6 |
| 8 | 元数据 schema | db/schema.sql 全表 + seed.sql | 脚本可执行，表数量与字段符合本设计 |

**一期明确不做**：MCP Gateway 闭环、接口资产完整 CRUD、注册中心认领流程、开发者门户（进入二期）。

---

## 六、待确认问题

1. 数据面是否确认 APISIX（否则需切换到 SCG，配置与指标方案要重做）。
2. 注册中心一期先接哪几个？（建议 Nacos + 静态地址）
3. MySQL / 监控组件是否已有现成实例可复用？
4. 一期是否需要原生 MCP Server 托管，还是严格按阶段放在二期？
5. MQ 是否确认 Kafka？若团队倾向减少运维组件，可改 RocketMQ / RabbitMQ；一期审计量小也可以先不引入 MQ。

---

## 七、Redis 与消息队列的落地位置

> 定位：Redis 只做「共享热状态」，MQ 只做「异步事件 / 削峰」。两者都不是配置真相源——网关配置仍在 etcd，资产元数据仍在 MySQL。

### 7.1 职责分工

控制面与数据面把热状态写入 Redis、把异步事件发布到 MQ；Redis 侧由网关本地缓存兜底，MQ 侧由消费者批量落库、刷新本地缓存并触发告警。

| 场景 | 组件 | 谁写 → 谁读 | 阶段 | 关键约束 |
|---|---|---|---|---|
| 分布式限流 / 消费者配额 | Redis | 网关写计数 | 一期 | TTL 滑窗 + 原子 INCR；多网关实例共享同一计数 |
| Token 撤销名单 | Redis | Auth-Service 写 → 网关读 | 一期 | key 用 jti，TTL = 剩余有效期；网关本地缓存约 10s，Redis 故障 fail-open |
| 权限规则 / 凭证快照 | Redis | 控制面写 → 网关 + 业务服务读 | 一/二期 | 满足「异步同步、不做每请求强依赖」；etcd/MySQL 仍是真相源 |
| MCP SSE 会话 / worker 映射 | Redis | MCP Gateway 读写 | 二期 | 会话元数据 + Pub/Sub 转发跨 worker 的 SSE 事件 |
| 审计事件流 | MQ | 数据面 fire-and-forget | 一期可选、二期必做 | 批量落库，不阻塞请求；脱敏后再发，密钥不进消息体 |
| 注册中心增量事件 | MQ | Registry-Sync 适配器发布 | 二期 | 可重放；按 registry_type+namespace+name 幂等消费 |
| 流量自动发现草稿 | MQ | 网关采样发布 → 聚合服务 | 二期 | 先聚合再落 traffic_discovered_api；不把完整 URL 当标签 |
| 资产变更领域事件 | MQ | 管理后端 outbox 发布 | 二期 | 本地事务 + outbox 保证不丢；消费者幂等 |

### 7.2 必须守住的边界

- **数据面不同步依赖 MQ**：审计与采样只能 fire-and-forget，本机短缓冲；MQ 挂了不能让请求失败。
- **Redis 不做配置真相源**：路由配置只走 etcd；Redis 里全是带 TTL 的派生状态，丢了能重建。网关对 Redis 走「本地缓存 + 超时降级」，避免每请求一次网络往返。
- **指标不进 Redis**：Prometheus 直接抓网关，不用 Redis 做二次聚合，保持「健康检查与请求量统计分离」。
- **key 与消息体不携带用户 ID、完整 URL、密钥**；配额计数按 consumer_id 聚合即可。

### 7.3 选型与落地节奏

- Redis 7 主从 + Sentinel 起步即可；只有 MCP 会话量很大时才需要 Cluster。APISIX 的 `limit-count`、`consumer-restriction` 插件原生支持 Redis，配置层改动小。
- MQ 首选 Kafka：审计与流量采样是高吞吐、可重放场景；若团队希望减少运维组件，RocketMQ / RabbitMQ 也够用。
- 一期不一定非上 MQ：审计量小可直接写 MySQL；Redis 一期就该上，否则多网关实例下限流与 Token 撤销会有漏洞。
- `schema.sql` 新增 `event_outbox` 表（本地事务发件箱），保证资产变更事件不丢。

### 7.4 新增表：event_outbox

字段：`event_id`（全局唯一，消费者幂等键）、`event_type`、`aggregate_type` / `aggregate_id`、`topic`、`payload`、`status`（pending/published/failed）、`retry_count`、`next_retry_at`、`published_at`。业务写入与事件落库同事务，后台任务扫描 pending 投递 MQ，失败按退避重试。
