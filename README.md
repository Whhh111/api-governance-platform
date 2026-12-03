# 统一 API 接入与治理平台

网关控制面 + 治理平台。数据面复用 Apache APISIX，本仓库实现**管理后端 + 管理门户**雏形，以及数据库表结构。

> 当前进度：**雏形（v0.1）** — 管理门户 7 个页面 + 管理后端 CRUD/状态机/统计已可运行；电商 / 物流 / 商户三个业务服务已接入 Nacos 与 Dubbo。
> APISIX 数据面、MCP Gateway、鉴权等按 `docs/DESIGN.md` 的分阶段规划后续实现。

## 目录结构（前后端分离版 · D:\api-governance-platform）

```
api-governance-platform/
├── backend/                       # 所有后端 Java 模块（统一聚合）
│   ├── pom.xml                    # packaging=pom，一次编译全部后端
│   ├── settings.xml               # 腾讯镜像配置
│   ├── biz-api/                   # Dubbo RPC 契约（接口 + DTO，跨服务共享）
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

## 已实现功能（雏形）

| 模块 | 说明 |
|---|---|
| 仪表盘 | 服务/接口/路由/Tool 统计、接口状态饼图、最近变更、治理视图 |
| 服务管理 | 分页查询、增删改、**discovered → managed 认领**、stale/archived 状态流转 |
| 接口目录 | 分页/筛选、增删改、**draft → published → deprecated → offline 状态机**、已发布禁物理删 |
| 路由管理 | 路由关联 CRUD、环境/权重/主路由 |
| MCP 工具 | 工具目录 CRUD、启停切换、描述质量评分 |
| 消费者管理 | 消费者 CRUD、类型/scope |
| 审计日志 | 分页查询、链路/工具名/状态码筛选 |

## API 一览

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/admin-api/dashboard/overview` | 仪表盘统计 |
| GET/POST/PUT/DELETE | `/admin-api/services` | 服务管理 |
| POST | `/admin-api/services/{id}/claim` | 认领服务 |
| POST | `/admin-api/services/{id}/status` | 服务状态流转 |
| GET/POST/PUT/DELETE | `/admin-api/apis` | 接口管理 |
| POST | `/admin-api/apis/{id}/{publish\|deprecate\|offline\|restore}` | 接口状态机 |
| GET/POST/PUT/DELETE | `/admin-api/routes` | 路由管理 |
| GET/POST/PUT/DELETE | `/admin-api/tools` | 工具管理 |
| POST | `/admin-api/tools/{id}/toggle` | 工具启停 |
| GET/POST/PUT/DELETE | `/admin-api/consumers` | 消费者管理 |
| GET | `/admin-api/audit/page` | 审计查询 |
| GET | `/admin-api/changelog/page` | 变更记录 |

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
mysql -u root -p < db/merchant_schema.sql        # merchant_demo：店铺/账号/商品/通知/订单/日志
mysql -u root -p < db/ecommerce_logistics_upgrade.sql  # ec_order 增加运单号/确认收货时间
```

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
- **库存两道闸门**：下单只做 **预扣**（`ec_product.locked_stock`，可售 = stock − locked_stock），支付成功才 **确认扣减**（stock−qty / locked−qty / sales+qty），取消或超时则 **释放**；所有操作以「订单号+操作类型+商品」联合唯一键写 `ec_stock_flow` 幂等流水，支付回调重试不会重复扣减。
- **待支付与超时取消**：下单后订单为 `pending_payment`，15 分钟未支付由定时任务自动取消并释放库存；新增 `POST /ec/shop/orders/pay` 模拟支付回调，`ec-web` 订单列表/详情提供「去支付」按钮。
- **本地消息表**：支付成功/订单取消写 `ec_outbox`（NEW→SENT 投递），事件不丢，为后续接 MQ 留好切换点。
- **承运商适配层**：`logistics-api` 内 `CarrierAdapter` 标准接口（`createWaybill / queryTrack / cancelWaybill`）+ 7 家承运商适配器 + 注册表（未接入编码降级通用适配器），TMS 业务只依赖标准接口，新增快递商只需新增适配器；运单号/运费/时效由适配器给出（如顺丰面单 `SF17962...`）。
- **对账中心（reconcile-api, 8084）**：新建服务，经 Dubbo 拉取电商域与物流域数据做 **数量/明细/状态三层对账**，差异入 `reconcile_demo.rc_diff` 异常队列（去重），执行记录 `rc_run_log`；每 5 分钟定时对账 + 手动触发。接口：`POST /rc/run`、`GET /rc/diffs?status=open`、`POST /rc/diffs/{id}/resolve`、`GET /rc/summary`。首跑即发现种子数据 15 笔「已发货/完成但物流域无运单」的真实差异。

## 企业级目标态设计与实装（commerce-api, 8085）

- `db/enterprise_schema.sql` — 遵循通用约定的 54 张表完整 DDL，四库分域：`shop_center`（用户/商品/购物车/订单/支付退款/售后/营销/Outbox）、`inventory_center`（库存/预扣/流水/盘点）、`logistics_center`（OMS 履约/WMS 仓储/TMS 运输/适配层日志）、`billing_center`（运费/仓储费/对账）。雪花 ID、金额 BIGINT 分、TINYINT 状态字典、每表状态流水、软删纳入唯一索引、核心表 version 乐观锁、幂等唯一键兜底、JSON 快照。**已执行**（本地 MySQL），种子数据见 `db/enterprise_seed.sql`。
- `docs/核心链路设计.md` — 三条核心链路的目标态设计文档。
- `backend/commerce-api`（8085，Spring Boot + JdbcTemplate 直连四库）— **已实装并全链路实测通过**：
  - **链路一（下单扣库存）**：`POST /cm/checkout` 本地事务 = 订单落库+明细快照+同步预扣（CAS `WHERE available_qty>=? AND version=?`，3 次重试），库存不足返回带原因文案；`POST /cm/orders/{no}/cancel` CAS 状态机 + 释放库存（biz_type=3 流水）+ 关闭支付单；超时取消与锁定释放定时任务。
  - **链路二（支付→履约→出库→运单）**：`POST /cm/pay` 只做"落回调原始报文（唯一键防重）+ CAS 改支付单 + 写 Outbox"；Outbox 消费器异步驱动 PAY_SUCCESS→订单推进+库存确认扣减→OMS 按仓拆履约单→WMS 出库单/拣货任务→TMS 顺丰面单+首条轨迹；轨迹定时任务推进 揽收→运输→派送→签收，同步履约/订单状态（主状态只前进不回退）；消费端 `t_event_consume` 唯一键幂等，失败指数退避重试 5 次进死信。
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
- 测试服务：Spring Boot 3.2.5 + JdbcTemplate
- 说明：设计文档中的 Redis / MQ 已纳入设计（`DESIGN.md` 第七章），雏形阶段未接入代码，按分阶段规划实现。

## 后续阶段

见 `docs/DESIGN.md` 第五、六、七章：APISIX 数据面、Prometheus/Grafana、健康检查、MCP Gateway、注册中心同步、Redis/MQ。
