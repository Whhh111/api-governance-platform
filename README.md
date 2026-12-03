# 统一 API 接入与治理平台

网关控制面 + 治理平台。数据面复用 Apache APISIX，本仓库实现**管理后端 + 管理门户**雏形，以及数据库表结构。

> 当前进度：**雏形（v0.1）** — 管理门户 7 个页面 + 管理后端 CRUD/状态机/统计已可运行；电商 / 物流 / 商户三个业务服务已接入 Nacos 与 Dubbo。
> 电商买家查询已接入管理平台托管的 MCP 服务。APISIX 数据面和通用网关按 `docs/DESIGN.md` 分阶段实现。

## 目录结构（前后端分离版 · D:\api-governance-platform）

```
api-governance-platform/
├── backend/                       # 所有后端 Java 模块（统一聚合）
│   ├── pom.xml                    # packaging=pom，一次编译全部后端
│   ├── settings.xml               # 腾讯镜像配置
│   ├── biz-api/                   # Dubbo RPC 契约（接口 + DTO，跨服务共享）
│   ├── redis-cache/               # 商城和物流共享的目录缓存
│   ├── admin-api/                 # 管理后端 (8080)
│   ├── test-api/                  # 电商服务 (8081, Dubbo 20881)
│   ├── logistics-api/             # 物流服务 (8082, Dubbo 20882)
│   ├── merchant-api/              # 商户侧服务 (8083, 纯消费方)
│   ├── reconcile-api/             # 对账服务 (8084)
│   └── commerce-api/              # 目标态电商中台 (8085)
├── frontend/                      # 所有前端 Vue3 模块
│   ├── admin-web/                 # 治理门户 / 运营后台 (5173)
│   ├── ec-web/                    # 买家端商城 (5174)
│   └── merchant-web/              # 商家中心 (5175)
├── docs/                          # 设计文档、设计 Token、Word 存档
├── db/                            # 全量建表与种子数据 SQL
├── deploy/                        # 本地 Kafka 与 Redis 编排
├── scripts/                       # 启停与开机自启脚本
├── logs/                          # 服务运行日志
└── README.md
```

> 目录按**前后端**分组：`backend/` 放全部 Java 服务，`frontend/` 放全部 Vue 应用，db/docs/scripts 为共享资源。
> 后端可用聚合工程一次编译（含 Dubbo 契约模块 `biz-api`）：
> ```bash
> cd backend
> mvn -s settings.xml package -DskipTests
> ```
> 前端首次运行需先安装依赖（本副本仅含源码，未带 node_modules）：
> ```bash
> cd frontend/admin-web && npm install && npm run dev
> ```

## 环境要求

- JDK **17**（Spring Boot 3.2.5）
- Maven 3.9+
- Node 18+ / npm
- MySQL 8.0+（本机 3306，root/123456）
- Nacos 2.x（服务注册 + Dubbo 注册中心）

## 快速启动

### 1. 初始化数据库

```bash
mysql -u root -p < db/schema.sql
mysql -u root -p < db/seed.sql
mysql --default-character-set=utf8mb4 -u root -p api_governance < db/buyer_mcp_tools.sql
```

### 2. 启动后端

```bash
cd backend/admin-api
mvn spring-boot:run
```

后端地址：`http://localhost:8080/admin-api`

### 3. 启动前端

```bash
cd frontend/admin-web
npm install
npm run dev
```

前端地址：`http://localhost:5173`（已配置代理到后端）

### 电商与物流中间件

本地开发可以从仓库根目录启动 Kafka 和 Redis，再启动电商中台、商城和物流服务。

```bash
docker compose -f deploy/compose.middleware.yml up -d --wait
```

- **Kafka** 默认是 `127.0.0.1:9092`。中台支付成功事件默认投递到 `commerce.payment.success.v1`，订单号为消息键，发件箱事件编号为消息值。付款与写发件箱同事务提交，收到 Kafka 确认后推进到已投递状态。履约消费者提交数据库事务后确认消息，重复消息由事件状态和消费记录防重。投递故障自动重试，消费耗尽重试后可在事件工作台人工重投。
- **Redis** 默认是 `127.0.0.1:6379`。商城商品详情缓存 15 秒，商品分类和物流承运商缓存 5 分钟。缓存不可用时查询回源数据库。库存写入需先获得 Redisson 锁，Redis 不可用或锁竞争超时则返回可重试错误。
- 已有中间件可通过 `KAFKA_BOOTSTRAP_SERVERS`、`PAYMENT_KAFKA_TOPIC`、`PAYMENT_KAFKA_GROUP`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`REDIS_DATABASE` 和 `REDIS_CACHE_PREFIX` 配置。外部 Kafka 关闭自动建主题时，先创建支付主题。共享环境请为不同数据库配置独立的主题、消费组和 Redis 前缀。
- 单机调试可用 `PAYMENT_KAFKA_ENABLED=false` 切回数据库轮询处理支付事件，或用 `REDIS_CACHE_ENABLED=false` 让目录查询直接读数据库。多实例切换 Kafka 模式时，各实例使用一致配置。

### 电商买家查询与 MCP

买家页面将查询发给 `test-api` 的 MCP 客户端。客户端通过 Spring `RestTemplate` 调用 `admin-api` 的 Streamable HTTP 端点 `/admin-api/mcp`，管理平台再通过 `RestTemplate` 转发到电商或物流的业务 GET 接口。用户资料、购物车、订单和运单查询沿用买家 JWT 及业务服务中的归属校验。

在已有环境中，只需对治理库执行 `db/buyer_mcp_tools.sql`，并更新 `admin-api`、`test-api` 和买家前端。脚本登记商品、商城统计、买家资料、购物车、订单、承运商和运单等 20 项查询，重复执行会保留已有的接口和工具配置。写操作继续使用原业务 API。治理查询、自定义 SQL、商户和物流运维接口属于各自的管理端。

- 管理门户「MCP 工具」中的描述和启停状态即时生效。买家前端使用脚本中登记的 `buyer_*` 工具名。
- 买家后端通过 `GET /test-api/ec/mcp/tools` 获取工具列表，通过 `POST /test-api/ec/mcp/tools/{name}` 传入 JSON 查询参数。
- `MCP_SERVER_URL` 配置买家后端连接的 MCP 服务，默认是 `http://127.0.0.1:8080/admin-api/mcp`。
- `MCP_ECOMMERCE_ORIGIN` 和 `MCP_LOGISTICS_ORIGIN` 配置管理平台转发的业务服务，默认分别为 `http://127.0.0.1:8081` 和 `http://127.0.0.1:8082`。这两个地址填协议、主机和端口。
- 管理平台的 MCP 端点默认接收后端发起且不带 `Origin` 的请求。需要接收指定浏览器来源时，用 `MCP_ALLOWED_ORIGINS` 配置允许的来源，以逗号分隔。

### Qwen 商城助手

买家登录后可从商城顶部打开「商城助手」。买家后端按商品、订单、物流等场景缩小工具候选，再通过阿里云百炼的 Chat Completions 接口让 Qwen 选择工具，以当前买家的身份调用 MCP。每次最多向模型提供 6 个候选。商品查询默认取 5 条、最多取 10 条，物流详情保留最新 3 条轨迹，回传字段按工具保留。

`test-api` 的「商城助手 Token 用量」日志按一次提问汇总模型调用次数和输入、输出、缓存 Token，并记录候选工具数及返回用量的调用次数。日志只记录计数。

运行 `test-api` 时配置 `DASHSCOPE_API_KEY`。默认模型是 `qwen-plus`，可通过 `QWEN_MODEL` 修改。若使用百炼工作空间专属域名，用 `QWEN_API_URL` 配置完整的 Chat Completions 地址。

每位买家的当前会话保存在 Redis List 中，最多 20 轮，距离最后一次写入 7 天后过期。Qwen 每次最多读取最近 4 轮上下文。刷新页面可以恢复会话，点击「新对话」清空当前会话。对话记录不写入 MySQL。

商城助手默认按买家账号限制每 60 秒发起 10 次新提问。可用 `QWEN_RATE_LIMIT_MAX_REQUESTS` 和 `QWEN_RATE_LIMIT_WINDOW_SECONDS` 调整。命中已保存答案的重试直接返回原答案，超出额度返回 HTTP 429，并通过 `Retry-After` 告知等待秒数。

## 飞书销售日报

`test-api` 每天默认在北京时间 09:00 汇总前一日商城数据，通过飞书群自定义机器人发送销售日报。日报包含支付金额、支付订单数、支付买家数、客单价、金额日环比和按件数排列的热销商品。支付金额按支付成功时间统计，为退款前金额。已退款订单数是统计日支付订单在生成日报时的退款状态。

启用前对商城库执行 `db/ecommerce_sales_report.sql`，然后在 `test-api` 的运行环境设置：

- `FEISHU_SALES_REPORT_ENABLED=true` 启用发送。
- `FEISHU_SALES_WEBHOOK_URL` 填写目标飞书群自定义机器人的 Webhook。
- `FEISHU_SALES_WEBHOOK_SECRET` 填写机器人签名密钥，适用于启用了签名校验的机器人。若机器人设置了关键词，可以使用「销售日报」。
- `FEISHU_SALES_REPORT_TIME` 可覆盖推送时间，格式为 `HH:mm`，使用北京时间。

已有 `DASHSCOPE_API_KEY`、`QWEN_API_URL` 和 `QWEN_MODEL` 设置可用于生成简评。Qwen 只接收汇总指标和商品名称。模型不可用或当日无支付时，仍发送系统统计正文。

同一天的发送记录由 `ec_sales_report_delivery` 去重。应用在当天推送时间之后启动，会尝试补发前一日尚未发送的日报。飞书明确拒绝时，间隔 5 分钟重试，最多尝试 3 次。已发出请求但结果无法确认时，记录为 `UNKNOWN`，由运维确认群内是否已收到。

## 商城商品搜索

商城顶部和商品列表的搜索框在输入一个字时就会联想在售商品。点选推荐项打开详情，直接按回车查看搜索结果。前端复用已注册的 MCP 工具 `buyer_products`。

1. 运行 `docker compose -p api-governance-search -f deploy/compose.search.yml up -d` 启动本机 Elasticsearch。
2. 对商城库执行 `db/ecommerce_product_search.sql`，创建商品同步队列和触发器。
3. 给 `test-api` 设置 `ELASTICSEARCH_PRODUCT_SEARCH_ENABLED=true` 后启动。默认地址为 `http://127.0.0.1:9200`，可用 `ELASTICSEARCH_URL` 覆盖。连接开启认证的集群时通过 `ELASTICSEARCH_API_KEY` 配置 API Key。

首次启动会把已有商品排入索引队列，之后合并同件商品的多次变更并批量同步。默认每 3 秒检查队列，推荐项的状态、价格等展示数据由商城库复核。Elasticsearch 暂不可用或索引尚未建完时，商品查询由 MySQL 提供。

## 商城 RAG 知识库

管理门户左侧的「知识库」支持录入买家指南、导入 UTF-8 TXT 或 Markdown、编辑与启停条目。执行 `db/commerce_knowledge.sql` 初始化治理库和商城示例指南，正文与发布状态保存在 MySQL。

在仓库根目录执行 `docker compose -f deploy/compose.rag.yml up -d` 启动 Qdrant。Docker 使用命名卷保存向量。默认 HTTP 地址是 `http://127.0.0.1:6333`，可用 `RAG_QDRANT_URL` 和 `RAG_QDRANT_COLLECTION` 调整，多个环境共用实例时分别配置集合名。启用 Qdrant API Key 的环境可配置 `RAG_QDRANT_API_KEY`。

`test-api` 异步切分已发布条目并生成 512 维向量。默认复用 `DASHSCOPE_API_KEY`，从已有 Qwen 工作空间推导 Embedding 地址，使用 `text-embedding-v4`。可用 `RAG_EMBEDDING_URL` 和 `RAG_EMBEDDING_MODEL` 覆盖。在索引更新中或 Qdrant 不可用时，助手使用 MySQL 中文全文检索。商城规则回答可展开查看检索来源，实时商品价格、库存、订单和物流继续通过 MCP 查询。

## 店铺管理

平台管理端的「店铺管理」可开设店铺、创建店主账号、调整营业状态和展示热度。买家端首页的「热门店铺」和店铺列表按热度降序排列，同热度按店铺 ID 排列。冻结店铺退出买家端陈列，已有订单仍可联系商家。

商家中心的「店铺管理」允许店主编辑本店资料和创建专用客服账号。「商品管理」以商品的商户归属隔离，专用客服账号只进入本店的电商客服工作台。买家可从店铺页或商品详情发起售前咨询，从订单详情发起对应商品的售后咨询。

平台管理端点击店铺名称或「进入后台」可打开对应店铺。商家账号角色为 `platform_admin` 时可进入任意店铺处理订单和电商客服。普通店主、员工和客服只进入所属店铺。跨店授权在当前标签页生效。部署时可用 `VITE_MERCHANT_WEB_URL` 配置商家中心地址。

商城结算按店铺拆单，各店铺分别备货。商家中心从电商订单读取本店商品、买家和付款状态。右上角「订单通知」在页面打开时每 10 秒刷新，买家付款后才可通知物流取货。历史跨店订单仍能查看本店明细，取货需协调处理。

旧库依次应用 `db/ecommerce_product_merchant_upgrade.sql`、`db/merchant_storefront_upgrade.sql` 和 `db/buyer_mcp_tools.sql`。店铺迁移将未分配归属的历史演示商品划给编号为 `M001` 的官方旗舰店，保留已有归属。

买家注册后可多选感兴趣的商品分类，也可跳过或在个人中心修改。首页默认列表会在分页前把匹配的在售商品排在前面，分类筛选、搜索和手动排序沿用各自的顺序。已有电商库应用 `db/ecommerce_user_interest_upgrade.sql`。

需要更多演示商品时，在电商和商户库初始化并应用店铺迁移后执行 `db/ecommerce_catalog_expansion_seed.sql`。脚本新增 50 家店铺，每家 20 件在售商品，重复执行只补齐缺少的记录。

## 人工在线客服

买家从订单详情联系商品所属的电商商户，或从已分配商户的运单联系物流客服。接待人员使用商家中心账号登录，在「电商客服」和「物流客服」接收各自队列的会话。服务端按订单归属、商户和业务队列隔离会话。重新连接加载最近 100 条消息，可按游标向前翻页。未登记商品商户的历史订单按 `SUPPORT_LEGACY_SELLER_ID` 路由，默认值 1 对应演示数据中的官方店。

对电商库执行 `mysql --default-character-set=utf8mb4 -u root -p ecommerce_demo < db/ecommerce_merchant_support.sql`，并启动 Kafka、`test-api`、`merchant-api` 和 `logistics-api`。若配置了 `MERCHANT_JWT_SECRET`，`test-api` 与 `merchant-api` 使用相同值。历史的未分配客服记录保留在原表，继续由原有数据权限管理。

Netty WebSocket 默认监听 `127.0.0.1:8086/support-ws`。商城和商家中心的 Vite 开发代理已配置。部署时将这两个站点的 `/support-ws` 转发至 Netty 并开启 WebSocket 升级，将 `/test-api` 转发至 `test-api`。使用 HTTPS 的页面通过 WSS 连接。可用 `SUPPORT_WS_HOST`、`SUPPORT_WS_PORT`、`SUPPORT_WS_ORIGINS` 配置入口，物流服务地址由 `SUPPORT_LOGISTICS_ORIGIN` 配置。

聊天消息以会话为 Kafka 分区键，单消费者每批最多拉取 `SUPPORT_KAFKA_BATCH_SIZE` 条，默认 200。每批通过一条多行 INSERT 写入聊天记录，并合并更新会话索引。记录按事件 ID 去重，事务提交后才推送消息，消费者随后提交偏移量。数据库异常时消息留在 Kafka 等待重试。共享 Kafka 环境使用独立的 `SUPPORT_KAFKA_TOPIC` 和 `SUPPORT_KAFKA_GROUP`，峰值期间关注消费积压，按最大预计中断时长设置主题保留期。当前凭证签发、WebSocket 推送和客服消息消费运行在同一 `test-api` 实例。

## 已实现功能（雏形）

| 模块 | 说明 |
|---|---|
| 仪表盘 | 服务/接口/路由/Tool 统计、接口状态饼图、最近变更、治理视图 |
| 服务管理 | 分页查询、增删改、服务关联的接口和工具统计、**discovered → managed 认领**、stale/archived 状态流转 |
| 接口目录 | 分页筛选、接口版本、字段变更记录、下线影响预览、确认下线后联动停用关联路由与工具 |
| 路由管理 | 路由关联 CRUD、环境/权重/主路由 |
| MCP 工具 | 工具目录 CRUD、启停切换、描述质量评分、买家查询工具运行时 |
| 消费者管理 | 消费者 CRUD、类型/scope |
| 审计日志 | 分页查询、链路/工具名/状态码筛选 |
| 客服会话 | 电商与物流商户接待、买家实时聊天、Kafka 批量写库 |

## API 一览

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin-api/dashboard/overview` | 仪表盘统计 |
| GET/POST/PUT/DELETE | `/admin-api/services` | 服务管理 |
| POST | `/admin-api/services/{id}/claim` | 认领服务 |
| POST | `/admin-api/services/{id}/status` | 服务状态流转 |
| GET/POST/PUT/DELETE | `/admin-api/apis` | 接口管理 |
| GET | `/admin-api/apis/{id}/offline-impact` | 启用中的关联路由与工具数量、近 7 天及 30 天审计日志匹配量 |
| POST | `/admin-api/apis/{id}/{publish\|deprecate\|offline\|restore}` | 接口状态机 |
| GET/POST/PUT/DELETE | `/admin-api/routes` | 路由管理 |
| GET/POST/PUT/DELETE | `/admin-api/tools` | 工具管理 |
| POST | `/admin-api/tools/{id}/toggle` | 工具启停 |
| GET/POST/PUT/DELETE | `/admin-api/consumers` | 消费者管理 |
| GET | `/admin-api/audit/page` | 审计查询 |
| GET | `/admin-api/changelog/page` | 变更记录 |

接口存在启用中的关联项或近期调用记录时，先查看影响，再用 `POST /admin-api/apis/{id}/offline?confirmed=true` 确认下线。调用量按审计日志中的方法和路径精确匹配，路径模板和不同版本共享路径时需要结合审计明细判断。恢复会将接口转回草稿，关联路由和工具保持停用。当前联动作用于治理平台保存的路由和工具配置。

## 测试服务 (test-api, 8081)

独立 Spring Boot 服务，连同一个 `api_governance` 库，供网关联调与数据查询用。

**探针接口（网关测试）**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/test-api/probe/health` | 健康检查，恒返回 200 |
| GET | `/test-api/probe/echo` | 回显请求头/参数（验证身份透传） |
| POST | `/test-api/probe/echo` | 回显请求体 |
| GET | `/test-api/probe/delay?ms=1000` | 延迟模拟（测超时/熔断） |
| GET | `/test-api/probe/error?code=500` | 指定状态码错误（测错误率） |
| GET | `/test-api/probe/flaky?errorRate=30` | 按比例随机失败 |

**查询接口（数据验证）**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/test-api/query/services?status=managed` | 服务列表 |
| GET | `/test-api/query/apis?serviceId=1&status=published` | 接口列表（联表） |
| GET | `/test-api/query/apis/{id}` | 接口详情 |
| GET | `/test-api/query/routes` | 路由列表 |
| GET | `/test-api/query/tools` | MCP 工具列表 |
| GET | `/test-api/query/consumers` | 消费者列表 |
| GET | `/test-api/query/audit?chain=mcp` | 审计日志 |
| GET | `/test-api/query/stats` | 全库聚合统计 |
| GET | `/test-api/query/sql?q=SELECT...` | 自定义查询（仅 SELECT） |

## 电商演示数据 (ecommerce_demo 库)

供网关联调的**真实业务场景**数据，独立于治理库：
- `db/ecommerce_schema.sql` — 6 张表：`ec_user`(用户)、`ec_category`(分类)、`ec_product`(商品)、`ec_order`(订单)、`ec_order_item`(明细)、`ec_payment`(支付)
- `db/ecommerce_seed.sql` — 10 用户 / 6 分类 / 18 商品 / 30 订单 / 60 明细 / 24 支付，时间跨度 2025-06 ~ 2025-08

**电商查询接口**（test-api 双数据源，治理库 + 电商库）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/test-api/ec/users?level=gold&city=北京` | 用户列表（会员等级/城市筛选） |
| GET | `/test-api/ec/users/{id}` | 用户详情 |
| GET | `/test-api/ec/users/{id}/summary` | 用户订单汇总（下单数/累计消费/最近订单） |
| GET | `/test-api/ec/categories` | 分类列表（含商品数与均价） |
| GET | `/test-api/ec/products?categoryId=1&keyword=iPhone&minPrice=1000&sortBy=sales&order=desc` | 商品查询（多条件+排序） |
| GET | `/test-api/ec/products/{id}` | 商品详情 |
| GET | `/test-api/ec/orders?userId=2&status=completed&startDate=2025-06-01` | 订单列表（多条件） |
| GET | `/test-api/ec/orders/{id}` | 订单详情（主单+明细+支付） |
| GET | `/test-api/ec/orders/no/{orderNo}` | 按订单号查询 |
| GET | `/test-api/ec/payments?method=alipay` | 支付记录 |
| GET | `/test-api/ec/stats` | 经营总览（GMV/客单价/状态分布/支付方式占比） |
| GET | `/test-api/ec/stats/top-products?limit=5` | 热销商品 TOP N |
| GET | `/test-api/ec/stats/category-sales` | 分类销售报表 |
| GET | `/test-api/ec/stats/daily-trend` | 每日订单趋势 |

实测数据：GMV 26.9 万、21 笔有效订单、客单价 1.28 万。

## 电商前端 (ec-web, 5174)

基于 `ecommerce_demo` 库的完整购物流程演示，独立前端工程，代理 `/test-api` → 8081、`/logistics-api` → 8082。

```bash
cd frontend/ec-web
npm install
npm run dev
```

访问 `http://localhost:5174`，演示账号 `zhangsan / 123456`（种子用户密码统一为 123456）。

| 页面 | 功能 |
|---|---|
| 登录 / 注册 | 注册后自动登录；演示账号提示 |
| 首页 | 经营概览、分类筛选、关键词搜索、价格/销量/评分排序、商品卡片加购 |
| 商品详情 | 库存/销量/评分、数量选择、加购、立即购买 |
| 购物车 | 数量修改、删除、清空、合计金额、购物车角标实时同步 |
| 确认订单 | 收货信息、支付方式、提交后生成订单+明细+支付流水 |
| 我的订单 | 状态筛选、取消订单（库存回滚、退款）、订单详情、**查看物流进度** |
| 个人中心 | 会员信息、累计订单/消费/客单价统计 |
| 物流跟踪 | 运单概览（快递商/单号/当前位置/预计送达）+ **轨迹时间轴**、确认收货 |

**JWT 鉴权**：登录接口签发 HS256 Token（`app.jwt.secret`，有效期 24h），前端存 localStorage 并在 axios 拦截器统一附加 `Authorization: Bearer <token>`；后端 `JwtInterceptor` 校验所有 `/ec/shop/me`、`/ec/shop/cart*`、`/ec/shop/checkout`、`/ec/shop/orders*`，从 Token 解析 userId，**不信任前端传参**。401 自动清除登录态并跳转登录页。物流服务的买家接口用同一 secret 跨服务验签。

**交易接口（需 JWT）**

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/test-api/ec/shop/register` | 注册并签发 Token |
| POST | `/test-api/ec/shop/login` | 登录并签发 Token |
| GET | `/test-api/ec/shop/me` | 当前登录用户 |
| GET/POST/DELETE | `/test-api/ec/shop/cart` | 购物车查询 / 加购 / 清空 |
| PUT/DELETE | `/test-api/ec/shop/cart/{id}` | 改数量 / 删除 |
| POST | `/test-api/ec/shop/checkout` | 结算下单（事务：扣库存、写订单/明细/支付、清购物车） |
| GET | `/test-api/ec/shop/orders` | 我的订单（仅当前用户） |
| GET | `/test-api/ec/shop/orders/{id}` | 订单详情（校验归属） |
| POST | `/test-api/ec/shop/orders/{id}/cancel` | 取消订单（事务：回滚库存/销量、退款） |

初始化扩展表：`mysql -u root -p < db/ecommerce_shop_schema.sql`（用户密码字段 + `ec_cart` 购物车表）。

## 物流服务 (logistics-api, 8082) + 商户侧服务 (merchant-api, 8083)

参考淘宝履约链路，独立微服务 + 一服务一库。完整表结构、ER、状态机见 `docs/物流与商户侧表设计.md`。

**数据库初始化**

```bash
mysql -u root -p < db/logistics_schema.sql       # logistics_demo：承运商/取货通知/运单/轨迹
mysql -u root -p < db/logistics_upgrade.sql      # 增量字段（老库升级用）
mysql -u root -p < db/logistics_order_sync_upgrade.sql  # 旧物流库新增订单回写任务表
mysql -u root -p < db/merchant_schema.sql        # merchant_demo：店铺/账号/商品/通知/订单/日志
mysql -u root -p < db/ecommerce_logistics_upgrade.sql  # ec_order 增加运单号/确认收货时间
mysql -u root -p < db/ecommerce_product_merchant_upgrade.sql  # 旧电商库新增商品所属商户字段
```

商品新增在同一事务内写入 `merchant_demo` 和 `ecommerce_demo`，需要在同一个 MySQL 实例部署这两个库，并为商户服务数据源账号授予电商商品和分类的相应访问权限。

**买家端（`ec-web` 5174）**
- 订单列表/详情「查看物流」，订单详情直接展示**最近物流进度节点**
- 物流跟踪页：运单概览 + 轨迹时间轴（当前位置、预计送达、操作方）
- 发货时**可选快递商**（顺丰/京东/圆通/中通/韵达/申通/EMS 共 7 家）
- **用户确认收货**：仅派送中/已送达可操作，联动电商订单置为 `completed`

**商家中心（`merchant-web` 5175）** — 账号 `merchant / 123456`、`warehouse / 123456`
| 模块 | 功能 |
|---|---|
| 经营概览 | 商品/订单/成交额/取货通知统计、Nacos 服务注册状态、一键同步 |
| 商品管理 | 从电商库同步、改价、改库存、上下架 |
| 订单管理 | 同步电商订单、**通知物流上门取货（选快递商、仓库、期望时间）** |
| 取货通知 | 商户侧通知列表 + 物流侧待办（受理 / 上门取货生成运单） |
| 物流管理 | **更新商品当前位置、更新预计配送时间、推进节点、异常上报**、运单轨迹详情 |
| 操作日志 | 记录所有商户侧操作 |

**物流服务接口**
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/logistics-api/lg/carriers` | 常见快递商列表 |
| GET | `/logistics-api/lg/discovery` | 从 Nacos 发现的服务实例 |
| POST | `/logistics-api/lg/shipments` | 买家侧发货（可选 carrierCode） |
| GET | `/logistics-api/lg/my/shipments`、`/shipments/by-order/{orderNo}`、`/tracking/{no}` | 运单/轨迹查询 |
| POST | `/logistics-api/lg/shipments/{id}/confirm` | **用户确认收货**（联动订单完成） |
| GET/POST | `/logistics-api/lg/ops/pickup-notices` | 取货通知列表 / 商户通知取货 |
| POST | `/logistics-api/lg/ops/pickup-notices/{id}/accept\|pickup` | 物流受理 / 上门取货生成运单 |
| PUT | `/logistics-api/lg/ops/shipments/{id}/location\|eta` | **更新位置 / 预计配送时间** |
| POST | `/logistics-api/lg/ops/shipments/{id}/advance\|exception` | 推进节点 / 异常上报 |

## Nacos 服务注册与发现

四个后端均接入 Spring Cloud Alibaba 2023.0.1.0（Spring Cloud 2023.0.1 / Boot 3.2.5），注册到 `127.0.0.1:8848`：

| 服务名 | HTTP 端口 | Dubbo 端口 | 角色 |
|---|---|---|---|
| `api-governance-admin` | 8080 | — | 治理平台 |
| `test-api` | 8081 | 20881 | 电商域 RPC 提供方 |
| `logistics-api` | 8082 | 20882 | 物流域 RPC 提供方 + 电商域消费方 |
| `merchant-api` | 8083 | 20883（纯消费方不监听） | 电商域 / 物流域消费方 |

- 控制台：`http://localhost:8848/nacos`（本机 Nacos 2.2.3 standalone，内置 Derby，无鉴权）
- 配置了 `fail-fast: false`：Nacos 未启动时服务仍可正常启动，注册中心恢复后客户端自动重连补注册
- **服务间调用已全部改为 Dubbo RPC**（见下节）；HTTP 只用于前端访问，`DiscoveryClient` 仅保留在「注册中心信息展示」接口
- 本机启动命令（若用 Docker 里的 Nacos 镜像，跑起来暴露 8848/9848/9849 即可，配置无需改动）：
  ```bash
  docker run -d --name nacos -e MODE=standalone -p 8848:8848 -p 9848:9848 -p 9849:9849 nacos/nacos-server:v2.3.2
  ```
  本机已解压版启动：`java -Dnacos.standalone=true -Dnacos.home=<nacos目录> -jar <nacos目录>/target/nacos-server.jar`

## Dubbo RPC 服务间调用

服务间调用由「HTTP + DiscoveryClient」统一替换为 **Apache Dubbo 3.2.14**，注册中心复用同一个 Nacos，采用**接口级注册**（`register-mode: interface`），与 Spring Cloud 的**应用级注册**完全隔离，互不覆盖。

**契约模块 `biz-api`**（纯接口 + DTO，不引入 Spring / Dubbo 依赖）

| 接口 | 提供方 | 能力 |
|---|---|---|
| `com.gov.biz.api.EcommerceRpcService` | test-api | 查订单、订单台账、回写运单号并置已发货、确认收货置完成 |
| `com.gov.biz.api.LogisticsRpcService` | logistics-api | 承运商、取货通知（创建/受理/上门取货）、运单、轨迹、更新位置 / ETA、推进节点、异常上报 |

**调用关系**

```
merchant-api  ──@DubboReference──▶ EcommerceRpcService (test-api:20881)
              └─@DubboReference──▶ LogisticsRpcService (logistics-api:20882)

logistics-api ──@DubboReference──▶ EcommerceRpcService (test-api:20881)
```

**配置要点**

```yaml
dubbo:
  application:
    name: test-api
    qos-enable: false          # 同机多服务必须关闭 QoS，否则 22222 端口冲突
    register-mode: interface   # 接口级注册，Nacos 中服务名为接口全限定名
  registry:
    address: nacos://127.0.0.1:8848
    group: DEFAULT_GROUP
  protocol:
    name: dubbo
    port: 20881                # test-api 20881 / logistics-api 20882 / merchant-api 20883
  consumer:
    check: false               # 提供方未就绪时不阻塞启动
    timeout: 5000
    retries: 0
```

**DTO 与前端契约**：DTO 标了 `@JsonNaming(SnakeCaseStrategy)`，HTTP 出参仍是 `shipment_no`、`current_location` 等蛇形字段，**前端零改动**；Dubbo 走 fastjson2 序列化，按 Java 字段名传输，不受影响。

**Nacos 控制台可见两类服务**（互不干扰）：

```
providers:com.gov.biz.api.EcommerceRpcService:1.0.0:
providers:com.gov.biz.api.LogisticsRpcService:1.0.0:
test-api / logistics-api / merchant-api / api-governance-admin
```

**实测结论**：商户端取承运商（7 家，来自 logistics-api）、订单同步（来自 test-api）、更新位置 / ETA / 推进节点、通知取货均通过 Dubbo 成功；买家发货时 logistics-api 经 Dubbo 查订单并回写，电商订单状态同步为 `shipped`。

## 交易链路加固（订单状态机 / 库存两道闸门 / 对账中心）

参考「电商+物流一体化架构」落地的核心硬能力（SQL：`db/ecommerce_hardening_upgrade.sql`）：

- **订单状态机（唯一真相源）**：`test-api` 的 `OrderStateMachine` 维护合法转移表（`pending_payment→paid/cancelled`、`paid→shipped/...`、`shipped→completed`），所有状态变更必须经它校验并用 `UPDATE ... WHERE status=当前状态` 乐观锁原子转移，每次转移写 `ec_order_state_log`；物流回写接口同样带守卫，延迟回调不能把已完成订单拉回。
- **库存两道闸门**：商城和电商中台按商品或 SKU 获取 Redisson 分布式锁，多商品按编号顺序加锁，数据库事务提交或回滚后释放。下单先预扣，支付成功才确认扣减，取消或超时则释放。条件更新和唯一流水在数据库内一起提交，库存不足、异常回滚和支付重试均受数据库约束。
- **待支付与超时取消**：下单后订单为 `pending_payment`，15 分钟未支付由定时任务自动取消并释放库存；新增 `POST /ec/shop/orders/pay` 模拟支付回调，`ec-web` 订单列表/详情提供「去支付」按钮。
- **本地发件箱**：商城演示支付和关单事件随事务写入 `ec_outbox` 并保持 `NEW`。电商中台用 `t_event_outbox` 可靠投递支付成功事件到 Kafka，并通过 Kafka 消费驱动履约。
- **订单超时**：商城和电商中台通过 `app.order.pay-timeout-minutes` 控制支付时限，默认 15 分钟。定时任务关闭未支付订单并在同一事务释放库存。电商中台的支付确认、用户取消和超时关闭使用同一把数据库订单行锁。
- **订单号**：商城普通订单使用 `EC`，秒杀订单使用 `ECF`，电商中台订单使用 `SO`，前缀后拼接完整的十进制雪花 ID。商城和中台分别通过 `ECOMMERCE_SNOWFLAKE_WORKER_ID`（默认 2）和 `COMMERCE_SNOWFLAKE_WORKER_ID`（默认 1）配置节点编号，取值为 0 至 1023。同一服务的各实例使用不同的节点编号。
- **订单回写**：物流发货和签收随运单状态写入 `lg_shipment_order_sync`。回写优先立即尝试，失败由定时任务按退避时间重试。同一订单先回写发货，再回写签收。
- **承运商适配层**：`logistics-api` 内 `CarrierAdapter` 标准接口（`createWaybill / queryTrack / cancelWaybill`）+ 7 家承运商适配器 + 注册表（未接入编码降级通用适配器），TMS 业务只依赖标准接口，新增快递商只需新增适配器；运单号/运费/时效由适配器给出（如顺丰面单 `SF17962...`）。
- **对账中心（reconcile-api, 8084）**：新建服务，经 Dubbo 拉取电商域与物流域数据做 **数量/明细/状态三层对账**，差异入 `reconcile_demo.rc_diff` 异常队列（去重），执行记录 `rc_run_log`；每 5 分钟定时对账 + 手动触发。接口：`POST /rc/run`、`GET /rc/diffs?status=open`、`POST /rc/diffs/{id}/resolve`、`GET /rc/summary`。首跑即发现种子数据 15 笔「已发货/完成但物流域无运单」的真实差异。

`reconcile-api` 按主键分页读取电商订单和物流运单。更新对账中心时，先更新提供相应分页接口的 `test-api` 和 `logistics-api`，再启动对账中心。

## 企业级目标态设计与实装（commerce-api, 8085）

- `db/enterprise_schema.sql` — 遵循通用约定的 54 张表完整 DDL，四库分域：`shop_center`（用户/商品/购物车/订单/支付退款/售后/营销/Outbox）、`inventory_center`（库存/预扣/流水/盘点）、`logistics_center`（OMS 履约/WMS 仓储/TMS 运输/适配层日志）、`billing_center`（运费/仓储费/对账）。雪花 ID、金额 BIGINT 分、TINYINT 状态字典、每表状态流水、软删纳入唯一索引、核心表 version 乐观锁、幂等唯一键兜底、JSON 快照。**已执行**（本地 MySQL），种子数据见 `db/enterprise_seed.sql`。
- `docs/核心链路设计.md` — 三条核心链路的目标态设计文档。
- `backend/commerce-api`（8085，Spring Boot + MyBatis 直连四库）：
  - **链路一（下单扣库存）**：`POST /cm/checkout` 本地事务 = 订单落库+明细快照+同步预扣（CAS `WHERE available_qty>=? AND version=?`，3 次重试），库存不足返回带原因文案；`POST /cm/orders/{no}/cancel` CAS 状态机 + 释放库存（biz_type=3 流水）+ 关闭支付单；超时取消与锁定释放定时任务。
  - **链路二（支付→履约→出库→运单）**：`POST /cm/pay` 原子写入支付状态和 Outbox，`PAY_SUCCESS` 经 Kafka 推进订单状态、确认扣减库存并分仓履约。出库和运单生成继续由本地 Outbox 驱动，`t_event_consume` 记录支付事件消费结果。
  - **链路三（退货回补）**：售后申请→审核→退货签收（建退货入库单）→质检 CAS 0→10→20→**合格品回补退货仓库存（biz_type=7 幂等流水）**→退款（refund_no/渠道退款单号唯一键幂等）；签收≠回补。
  - **对账闭环**：`POST /cm/reconcile/run` 三层对账（订单vs支付/出库vs运单/已取消vs仍锁定），差异入 `billing_center.t_reconcile_diff` 去重；`POST /cm/reconcile/auto-heal` 按差异类型**真实补偿**：INVENTORY/STATUS→补释放预扣、WAYBILL/MISSING_REMOTE→补发运单、ORDER/STATUS→自动退款（refund_no 幂等）、EVENT/DEAD_LETTER→重投死信；不可补偿转人工（status=20），人工确认闭环必须填处理说明（status=30）。`/cm/reconcile/summary|diffs|diffs/{id}/resolve`。
  - **Outbox 死信闭环**：重试耗尽事件 status=40（清空 next_retry_time 停止轮询）+ 登记 EVENT/DEAD_LETTER 差异；`GET /cm/events?status=40` 查死信、`POST /cm/events/{id}/retry` 人工重投、`POST /cm/events/{id}/ignore` 人工忽略。
  - **异常分支闭环**：`POST /cm/pay/fail` 模拟支付失败（原始报文落库+CAS 关支付单，订单保持待支付可重试）；售后审核不通过复位订单 after_sale_status=0；`POST /cm/orders/{no}/confirm` 确认收货 70→80 已完成。
  - **实测**：下单→支付→10 秒内全链路自动推进 0→10→20→30→40→50→60→70 十步状态流水；库存 total/locked/available 三口径流水可完整解释；取消释放、重付幂等、重复质检幂等均验证通过。异常闭环实测：支付失败→重试成功、售后拒绝复位、三类差异自动补偿（补释放/补运单/自动退款 ¥6499）+ 重复补偿幂等、死信 5 次重试后停轮询+人工重投/忽略、确认收货 70→80。
- **B 端页面（admin-web「电商中台」菜单）**：订单列表（三状态标签并排+异常筛选+二次确认取消）、订单详情（概览/支付/履约/物流/售后/日志六 Tab 下钻，轨迹时间线最新置顶，模拟支付失败/确认收货按钮）、库存总览（可售高亮+版本号+append-only 流水）、履约与运单（异常筛选+轨迹抽屉）、**对账与事件**（差异工作台：本地/远端值并排+自动补偿+人工确认闭环；Outbox 事件：死信重投/忽略）。复用 `design-tokens.css` 的 `.status-tag/.timeline/.amount` 组件与五色规范。
- 启动：`scripts/start-commerce.bat`；已加入 `start-all.bat` / `start-everything.bat`（8085）。

## 页面与视觉设计规范（新增）

- `docs/页面与视觉设计规范.md` — C 端电商 + B 端运营/仓储/物流后台的完整页面设计：总原则（三状态标签并排、异常可解释、单据下钻、防呆）、C 端 11 个页面清单与防错设计、B 端菜单信息架构与关键页面要点、状态标签/颜色规范（success/warning/danger/info/neutral 两端一致）、文案规范（禁止"系统异常"单独出现）、组件交互规范、P0~P2 落地优先级。
- `docs/design/design-tokens.css` — 共享 Design Token 源（主色 C 端橙 `#ff5a1f` / B 端蓝 `#1677ff`、语义状态色、间距/圆角/字号阶梯、阴影、等宽数字），已分发到三个前端 `src/design-tokens.css` 并在 `main.ts` 接入：
  - `ec-web`：C 端默认主题；
  - `merchant-web`、`admin-web`：`body.admin-theme` 启用 B 端覆盖（主色蓝、紧凑圆角）；
  - 内置公共组件样式：`.status-tag--*` 五色状态标签、`.timeline`（最新实心主色/异常红色）、`.amount`（右对齐等宽/负数红）、`.empty-state`、焦点态与 `prefers-reduced-motion`。
  - 三个前端已全部重新构建验证通过。

## JDK 与开机自启

- **JDK 17**：已安装到 `D:\dev\jdk-17.0.21.1`，系统环境变量 `JAVA_HOME` 指向该目录，PATH 已配置，重启后全局生效。
- **Maven 仓库**：用户级 `~/.m2/settings.xml` 已改为腾讯公共镜像 + 本地仓库 `D:\dev\repo`（原内网私服 192.168.11.112 不可用）；备份在 `settings.xml.bak-20261202`。
- **开机自启**：启动文件夹中的 `API治理平台-自动启动.vbs` 会在登录后无窗口拉起 admin-api(8080) 与 test-api(8081)。
  - MySQL 为 Automatic 服务，登录前已启动。
  - 日志：`logs/admin-api.log`、`logs/test-api.log`、`logs/logistics-api.log`、`logs/merchant-api.log`、`logs/startup.log`。
  - 一键启动：`scripts/start-everything.bat`（5 个后端 + 3 个前端）、`scripts/start-all.bat`（只启 5 个后端）；单独启动：`start-admin.bat`、`start-test.bat`、`start-logistics.bat`、`start-merchant.bat`、`start-reconcile.bat`、`start-admin-web.bat`、`start-ec-web.bat`、`start-merchant-web.bat`。
  - 取消自启：删除启动文件夹里的 `API治理平台-自动启动.vbs`。
- **目录组织**：后端统一在 `backend/`（含 Maven 聚合父 pom 与 Dubbo 契约模块 `biz-api`），前端统一在 `frontend/`。

## 技术选型

- 后端：Spring Boot 3.2.5 + MyBatis-Plus 3.5.7（显式覆盖 mybatis-spring 3.0.3 以兼容 Spring 6）+ MySQL 8 + Lombok
- 微服务：Spring Cloud 2023.0.1 + Spring Cloud Alibaba 2023.0.1.0（Nacos 注册发现）+ **Apache Dubbo 3.2.14**（服务间 RPC，Nacos 作为注册中心）
- 前端：Vue 3 + Vite 5 + Element Plus + ECharts + TypeScript
- 业务服务：Spring Boot 3.2.5 + MyBatis。固定 SQL 与动态筛选写在各模块的 `src/main/resources/mapper` XML 中，绑定参数由 Mapper 接口声明。演示自定义查询仍执行调用方提供的查询语句。
- Kafka 处理电商中台支付成功事件，Redis 缓存商城与物流的公共目录查询。

## 后续阶段

见 `docs/DESIGN.md` 第五、六、七章：APISIX 数据面、Prometheus/Grafana、健康检查、MCP Gateway、注册中心同步，以及治理侧的 Redis/MQ 规划。
