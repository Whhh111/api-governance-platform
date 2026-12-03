-- ============================================================================
-- 企业级电商 + 物流域完整表设计（目标态 / 设计资产，独立于演示库 ecommerce_demo）
-- 约定：
--   1. 主键 BIGINT UNSIGNED 雪花 ID，不用自增（分库分表友好）
--   2. 业务单号独立字段（order_no / waybill_no ...），前缀+日期+序列，全局唯一索引
--   3. 金额统一 BIGINT 存分，禁止 FLOAT/DOUBLE
--   4. 状态 TINYINT + 注释字典；状态变更必写流水表
--   5. create_time / update_time 每表必有；业务时间独立字段
--   6. 软删除 deleted_at DATETIME NULL（仅基础数据表；流水/日志表不软删）
--   7. 核心写表 version INT 乐观锁
--   8. 多商户业务表 tenant_id，参与联合索引/分片前缀
--   9. 幂等：外部回调 biz_no+biz_type 联合唯一；流水表唯一索引兜底
--  10. 快照：订单/履约/运单快照商品与收发信息 JSON，不依赖实时表
--  11. utf8mb4 / utf8mb4_0900_ai_ci（MySQL 8）
--  12. t_order.order_no 采用基因法：编码内嵌 user_id 分片基因，运营按单号查询不扫全分片
-- ============================================================================

SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS shop_center DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS inventory_center DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS logistics_center DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS billing_center DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- ============================================================================
-- 一、电商域（shop_center）
-- ============================================================================

-- ---------------------------------------------------------------
-- 1. 用户与地址
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_user (
  id          BIGINT UNSIGNED NOT NULL,
  tenant_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  phone       VARCHAR(20)  NOT NULL,
  email       VARCHAR(64)  DEFAULT '',
  nickname    VARCHAR(64)  DEFAULT '',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 0禁用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted_at  DATETIME     NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_phone (phone, tenant_id, deleted_at) COMMENT '软删纳入唯一索引',
  KEY idx_tenant_create (tenant_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户';

CREATE TABLE shop_center.t_user_address (
  id          BIGINT UNSIGNED NOT NULL,
  user_id     BIGINT UNSIGNED NOT NULL,
  receiver    VARCHAR(32)  NOT NULL,
  phone       VARCHAR(20)  NOT NULL,
  province    VARCHAR(32)  NOT NULL,
  city        VARCHAR(32)  NOT NULL,
  district    VARCHAR(32)  NOT NULL,
  detail      VARCHAR(255) NOT NULL,
  is_default  TINYINT      NOT NULL DEFAULT 0,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted_at  DATETIME     NULL,
  PRIMARY KEY (id),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='收货地址（下单时快照到订单，不引用地址ID）';

CREATE TABLE shop_center.t_user_auth (
  id          BIGINT UNSIGNED NOT NULL,
  user_id     BIGINT UNSIGNED NOT NULL,
  auth_type   VARCHAR(20)  NOT NULL COMMENT 'password/wx_openid/alipay',
  identifier  VARCHAR(128) NOT NULL COMMENT 'openid/账号',
  credential  VARCHAR(255) DEFAULT '' COMMENT '密文',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_type_identifier (auth_type, identifier)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户认证（与用户表分离）';

-- ---------------------------------------------------------------
-- 2. 商品（MySQL 只做事务性读写，复杂搜索走 ES 异构）
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_category (
  id          BIGINT UNSIGNED NOT NULL,
  parent_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  name        VARCHAR(64)  NOT NULL,
  level       TINYINT      NOT NULL DEFAULT 1,
  sort        INT          NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted_at  DATETIME     NULL,
  PRIMARY KEY (id),
  KEY idx_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='类目（邻接表，层级不深够用）';

CREATE TABLE shop_center.t_brand (
  id          BIGINT UNSIGNED NOT NULL,
  name        VARCHAR(64)  NOT NULL,
  logo        VARCHAR(255) DEFAULT '',
  status      TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='品牌';

CREATE TABLE shop_center.t_spu (
  id          BIGINT UNSIGNED NOT NULL,
  tenant_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  category_id BIGINT UNSIGNED NOT NULL,
  brand_id    BIGINT UNSIGNED NOT NULL DEFAULT 0,
  title       VARCHAR(128) NOT NULL,
  main_image  VARCHAR(255) DEFAULT '',
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0下架 1上架',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted_at  DATETIME     NULL,
  PRIMARY KEY (id),
  KEY idx_category (category_id),
  KEY idx_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SPU（销售单元）';

CREATE TABLE shop_center.t_sku (
  id          BIGINT UNSIGNED NOT NULL,
  spu_id      BIGINT UNSIGNED NOT NULL,
  tenant_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  sku_code    VARCHAR(40)  NOT NULL,
  spec_json   JSON         NULL COMMENT '规格组合，如 {"颜色":"红","尺码":"L"}',
  sale_price  BIGINT       NOT NULL COMMENT '售价(分)，价格以SKU为准',
  status      TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sku_code (sku_code),
  KEY idx_spu (spu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SKU（最小库存/价格单元）';

CREATE TABLE shop_center.t_spu_attr (
  id          BIGINT UNSIGNED NOT NULL,
  spu_id      BIGINT UNSIGNED NOT NULL,
  attr_name   VARCHAR(32)  NOT NULL,
  attr_value  VARCHAR(255) NOT NULL,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_spu (spu_id, attr_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SPU属性（拆行，便于筛选）';

CREATE TABLE shop_center.t_sku_attr (
  id          BIGINT UNSIGNED NOT NULL,
  sku_id      BIGINT UNSIGNED NOT NULL,
  attr_name   VARCHAR(32)  NOT NULL,
  attr_value  VARCHAR(255) NOT NULL,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_sku (sku_id, attr_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='SKU销售属性';

-- ---------------------------------------------------------------
-- 3. 购物车（加购即 upsert）
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_cart_item (
  id          BIGINT UNSIGNED NOT NULL,
  user_id     BIGINT UNSIGNED NOT NULL,
  sku_id      BIGINT UNSIGNED NOT NULL,
  quantity    INT          NOT NULL DEFAULT 1,
  selected    TINYINT      NOT NULL DEFAULT 1,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_sku (user_id, sku_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='购物车';

-- ---------------------------------------------------------------
-- 4. 订单（核心；多状态字段分离，不一个 status 扛所有）
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_order (
  id                BIGINT UNSIGNED NOT NULL,
  order_no          VARCHAR(32)  NOT NULL COMMENT '订单号：前缀(2)+年月日(6)+雪花后8位；基因法内嵌user_id分片基因',
  tenant_id         BIGINT UNSIGNED NOT NULL DEFAULT 0,
  user_id           BIGINT UNSIGNED NOT NULL,
  order_status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0待支付 10已支付 20待分配 30已分配 40拣货中 50已出库 60运输中 70已签收 80已完成 90已取消',
  pay_status        TINYINT      NOT NULL DEFAULT 0 COMMENT '0未支付 10支付中 20已支付 30已退款 40部分退款',
  ship_status       TINYINT      NOT NULL DEFAULT 0 COMMENT '0未发货 10部分发货 20已发货 30已签收',
  after_sale_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0无 10售后中 20售后完成',
  total_amount      BIGINT       NOT NULL DEFAULT 0 COMMENT '商品总额(分)',
  discount_amount   BIGINT       NOT NULL DEFAULT 0 COMMENT '优惠(分)',
  freight_amount    BIGINT       NOT NULL DEFAULT 0 COMMENT '运费(分)',
  pay_amount        BIGINT       NOT NULL DEFAULT 0 COMMENT '实付(分)',
  receiver_snapshot JSON         NOT NULL COMMENT '收货人快照，不引用地址ID',
  remark            VARCHAR(255) DEFAULT '',
  pay_time          DATETIME     NULL,
  ship_time         DATETIME     NULL,
  finish_time       DATETIME     NULL,
  cancel_time       DATETIME     NULL,
  version           INT          NOT NULL DEFAULT 0 COMMENT '乐观锁',
  create_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_user_create (user_id, create_time),
  KEY idx_status_create (order_status, create_time),
  KEY idx_pay_time (pay_time),
  KEY idx_tenant_create (tenant_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单主表（与明细同分片，分片键 user_id）';

CREATE TABLE shop_center.t_order_item (
  id              BIGINT UNSIGNED NOT NULL,
  order_id        BIGINT UNSIGNED NOT NULL,
  order_no        VARCHAR(32)  NOT NULL,
  tenant_id       BIGINT UNSIGNED NOT NULL DEFAULT 0,
  spu_id          BIGINT UNSIGNED NOT NULL,
  sku_id          BIGINT UNSIGNED NOT NULL,
  sku_snapshot    JSON         NOT NULL COMMENT '商品名/规格/图片/单价快照，不实时查商品表',
  price           BIGINT       NOT NULL COMMENT '下单时单价(分)',
  quantity        INT          NOT NULL,
  item_amount     BIGINT       NOT NULL COMMENT 'price*quantity',
  discount_amount BIGINT       NOT NULL DEFAULT 0 COMMENT '分摊优惠',
  real_amount     BIGINT       NOT NULL COMMENT '分摊后实付',
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_order_no (order_no),
  KEY idx_sku (sku_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单明细（快照，跟随主表分片）';

CREATE TABLE shop_center.t_order_status_log (
  id          BIGINT UNSIGNED NOT NULL,
  order_no    VARCHAR(32)  NOT NULL,
  status_type TINYINT      NOT NULL COMMENT '1订单 2支付 3发货 4售后',
  from_status TINYINT      NOT NULL,
  to_status   TINYINT      NOT NULL,
  operator    VARCHAR(64)  NOT NULL DEFAULT 'system',
  remark      VARCHAR(255) DEFAULT '',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_order_type_time (order_no, status_type, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单状态流水（append-only，排查问题唯一依据）';

CREATE TABLE shop_center.t_order_operate_log (
  id            BIGINT UNSIGNED NOT NULL,
  order_no      VARCHAR(32)  NOT NULL,
  action        VARCHAR(40)  NOT NULL COMMENT 'modify_address/cancel/refund/...',
  operator_type TINYINT      NOT NULL COMMENT '1用户 2商户 3运营 4系统',
  operator_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  detail_json   JSON         NULL,
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_order (order_no, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单操作审计';

-- ---------------------------------------------------------------
-- 5. 支付与退款
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_payment (
  id               BIGINT UNSIGNED NOT NULL,
  payment_no       VARCHAR(40)  NOT NULL,
  order_no         VARCHAR(32)  NOT NULL,
  tenant_id        BIGINT UNSIGNED NOT NULL DEFAULT 0,
  channel          VARCHAR(20)  NOT NULL COMMENT 'wxpay/alipay/...',
  channel_trade_no VARCHAR(64)  NULL COMMENT '渠道流水号',
  amount           BIGINT       NOT NULL COMMENT '支付金额(分)',
  status           TINYINT      NOT NULL DEFAULT 0 COMMENT '0待支付 10成功 20失败 30已关闭 40已退款',
  pay_time         DATETIME     NULL,
  callback_time    DATETIME     NULL,
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_payment_no (payment_no),
  UNIQUE KEY uk_channel_trade (channel, channel_trade_no) COMMENT '回调幂等兜底',
  KEY idx_order_no (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付单';

CREATE TABLE shop_center.t_payment_callback_log (
  id               BIGINT UNSIGNED NOT NULL,
  channel          VARCHAR(20)  NOT NULL,
  channel_trade_no VARCHAR(64)  NOT NULL,
  raw_body         TEXT         NOT NULL COMMENT '原始报文落库，对账排障自证',
  process_status   TINYINT      NOT NULL DEFAULT 0 COMMENT '0未处理 10成功 20失败',
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_channel_trade (channel, channel_trade_no) COMMENT '防重复落日志'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付回调原始日志';

CREATE TABLE shop_center.t_refund (
  id               BIGINT UNSIGNED NOT NULL,
  refund_no        VARCHAR(40)  NOT NULL,
  order_no         VARCHAR(32)  NOT NULL,
  payment_no       VARCHAR(40)  NOT NULL,
  tenant_id        BIGINT UNSIGNED NOT NULL DEFAULT 0,
  amount           BIGINT       NOT NULL COMMENT '退款金额(分)',
  reason           VARCHAR(255) DEFAULT '',
  status           TINYINT      NOT NULL DEFAULT 0 COMMENT '0待处理 10退款中 20成功 30失败 40关闭',
  channel_refund_no VARCHAR(64) NULL,
  refund_time      DATETIME     NULL,
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_refund_no (refund_no),
  UNIQUE KEY uk_channel_refund (channel_refund_no) COMMENT '渠道侧幂等',
  KEY idx_order_no (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款单（独立，不覆盖支付单）';

CREATE TABLE shop_center.t_refund_item (
  id            BIGINT UNSIGNED NOT NULL,
  refund_no     VARCHAR(40)  NOT NULL,
  order_item_id BIGINT UNSIGNED NOT NULL,
  quantity      INT          NOT NULL,
  amount        BIGINT       NOT NULL COMMENT '按明细分摊退款金额(分)',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_refund (refund_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款明细（部分退款）';

-- ---------------------------------------------------------------
-- 6. 库存（inventory_center 独立库，订单服务只走接口/消息，不跨库 JOIN）
-- ---------------------------------------------------------------
CREATE TABLE inventory_center.t_inventory (
  id            BIGINT UNSIGNED NOT NULL,
  sku_id        BIGINT UNSIGNED NOT NULL,
  warehouse_id  BIGINT UNSIGNED NOT NULL,
  tenant_id     BIGINT UNSIGNED NOT NULL DEFAULT 0,
  total_qty     INT          NOT NULL DEFAULT 0 COMMENT '现货总量',
  locked_qty    INT          NOT NULL DEFAULT 0 COMMENT '锁定',
  safety_qty    INT          NOT NULL DEFAULT 0 COMMENT '安全库存',
  available_qty INT          NOT NULL DEFAULT 0 COMMENT '可售=total-locked-safety，服务层保证',
  version       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_sku_wh (sku_id, warehouse_id),
  KEY idx_warehouse (warehouse_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='库存（分片键 sku_id，热点SKU单独路由）';

CREATE TABLE inventory_center.t_inventory_lock (
  id           BIGINT UNSIGNED NOT NULL,
  lock_no      VARCHAR(40)  NOT NULL,
  order_no     VARCHAR(32)  NOT NULL,
  sku_id       BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  quantity     INT          NOT NULL,
  status       TINYINT      NOT NULL DEFAULT 0 COMMENT '0锁定 10已确认 20已释放',
  expire_time  DATETIME     NOT NULL COMMENT '超时释放依据',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_lock_no (lock_no),
  KEY idx_order (order_no),
  KEY idx_expire (status, expire_time) COMMENT '定时扫描超时锁定'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='库存预扣记录（确认/释放 CAS 抢占 WHERE status=0）';

CREATE TABLE inventory_center.t_inventory_flow (
  id           BIGINT UNSIGNED NOT NULL,
  flow_no      VARCHAR(40)  NOT NULL,
  sku_id       BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  biz_type     TINYINT      NOT NULL COMMENT '1锁定 2确认扣减 3释放 4入库 5出库 6盘点调整 7质检回补',
  biz_no       VARCHAR(40)  NOT NULL COMMENT '关联业务单号（order_no/return_no/inbound_no）',
  change_qty   INT          NOT NULL COMMENT '正负',
  before_qty   INT          NOT NULL,
  after_qty    INT          NOT NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_biz (biz_no, biz_type, sku_id, warehouse_id) COMMENT '幂等键，唯一索引兜底不靠先查再插',
  KEY idx_sku_time (sku_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='库存流水（append-only）';

CREATE TABLE inventory_center.t_inventory_stocktake (
  id           BIGINT UNSIGNED NOT NULL,
  stocktake_no VARCHAR(40)  NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  sku_id       BIGINT UNSIGNED NOT NULL,
  book_qty     INT          NOT NULL COMMENT '账面',
  actual_qty   INT          NOT NULL COMMENT '实盘',
  diff_qty     INT          NOT NULL COMMENT '差异',
  status       TINYINT      NOT NULL DEFAULT 0 COMMENT '0待处理 10已调整',
  biz_no       VARCHAR(40)  NULL COMMENT '调整流水关联 biz_no',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stocktake_no (stocktake_no),
  KEY idx_wh_sku (warehouse_id, sku_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='库存盘点';

-- ---------------------------------------------------------------
-- 7. 售后/逆向（钱和货状态分开）
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_after_sale (
  id             BIGINT UNSIGNED NOT NULL,
  after_sale_no  VARCHAR(40)  NOT NULL,
  order_no       VARCHAR(32)  NOT NULL,
  order_item_id  BIGINT UNSIGNED NOT NULL,
  tenant_id      BIGINT UNSIGNED NOT NULL DEFAULT 0,
  type           TINYINT      NOT NULL COMMENT '1仅退款 2退货退款 3换货',
  refund_status  TINYINT      NOT NULL DEFAULT 0 COMMENT '0未退款 10退款中 20已退款 30退款失败',
  return_status  TINYINT      NOT NULL DEFAULT 0 COMMENT '0无需退货 10待寄回 20运输中 30已签收 40质检中 50质检完成 60已入库',
  status         TINYINT      NOT NULL DEFAULT 0 COMMENT '0待审核 10审核通过 20处理中 30已完成 40已关闭',
  reason         VARCHAR(255) DEFAULT '',
  amount         BIGINT       NOT NULL DEFAULT 0 COMMENT '申请退款金额(分)',
  quantity       INT          NOT NULL DEFAULT 1,
  audit_time     DATETIME     NULL,
  finish_time    DATETIME     NULL,
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_after_sale_no (after_sale_no),
  KEY idx_order (order_no),
  KEY idx_status_create (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='售后单';

CREATE TABLE shop_center.t_after_sale_log (
  id           BIGINT UNSIGNED NOT NULL,
  after_sale_no VARCHAR(32) NOT NULL,
  status_type  TINYINT      NOT NULL COMMENT '1总状态 2退款 3退货',
  from_status  TINYINT      NOT NULL,
  to_status    TINYINT      NOT NULL,
  operator     VARCHAR(64)  NOT NULL DEFAULT 'system',
  remark       VARCHAR(255) DEFAULT '',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_as (after_sale_no, status_type, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='售后状态流水';

CREATE TABLE shop_center.t_return_order (
  id             BIGINT UNSIGNED NOT NULL,
  return_no      VARCHAR(40)  NOT NULL,
  after_sale_no  VARCHAR(40)  NOT NULL,
  waybill_no     VARCHAR(40)  DEFAULT '' COMMENT '退货物流单号',
  warehouse_id   BIGINT UNSIGNED NOT NULL,
  receive_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0待签收 10已签收',
  inspect_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0待质检 10质检中 20质检完成（CAS 0→10→20）',
  inspect_result TINYINT      NULL COMMENT '0全部合格 10部分合格 20全部不合格',
  qualified_qty  INT          NOT NULL DEFAULT 0 COMMENT '合格数（回补库存依据）',
  unqualified_qty INT         NOT NULL DEFAULT 0,
  receive_time   DATETIME     NULL,
  inspect_time   DATETIME     NULL,
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_return_no (return_no),
  KEY idx_after_sale (after_sale_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退货入库单（质检合格才回补可售库存）';

-- ---------------------------------------------------------------
-- 8. 营销（简表，按需）
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_coupon_template (
  id               BIGINT UNSIGNED NOT NULL,
  tenant_id        BIGINT UNSIGNED NOT NULL DEFAULT 0,
  name             VARCHAR(64)  NOT NULL,
  type             TINYINT      NOT NULL COMMENT '1满减 2折扣 3无门槛',
  discount_amount  BIGINT       NOT NULL DEFAULT 0 COMMENT '优惠金额(分)',
  threshold_amount BIGINT       NOT NULL DEFAULT 0 COMMENT '门槛(分)',
  total_qty        INT          NOT NULL DEFAULT 0,
  issued_qty       INT          NOT NULL DEFAULT 0,
  status           TINYINT      NOT NULL DEFAULT 1,
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='优惠券模板';

CREATE TABLE shop_center.t_coupon (
  id          BIGINT UNSIGNED NOT NULL,
  coupon_no   VARCHAR(40)  NOT NULL,
  tenant_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  user_id     BIGINT UNSIGNED NOT NULL,
  template_id BIGINT UNSIGNED NOT NULL,
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0未使用 10已使用 20已过期 30已冻结',
  start_time  DATETIME     NULL,
  end_time    DATETIME     NULL,
  order_no    VARCHAR(32)  DEFAULT '' COMMENT '核销订单',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_coupon_no (coupon_no),
  KEY idx_user_status (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户优惠券';

CREATE TABLE shop_center.t_order_discount (
  id           BIGINT UNSIGNED NOT NULL,
  order_no     VARCHAR(32)  NOT NULL,
  discount_type TINYINT     NOT NULL COMMENT '1优惠券 2活动 3会员价',
  discount_no  VARCHAR(40)  DEFAULT '',
  amount       BIGINT       NOT NULL COMMENT '优惠金额(分)',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订单优惠明细（对账用）';

-- ---------------------------------------------------------------
-- 9. 本地事件表（Outbox，事务内落事件，异步驱动下游）
-- ---------------------------------------------------------------
CREATE TABLE shop_center.t_event_outbox (
  id              BIGINT UNSIGNED NOT NULL,
  event_no        VARCHAR(40)  NOT NULL COMMENT '事件唯一号',
  event_type      VARCHAR(40)  NOT NULL COMMENT 'PAY_SUCCESS/ORDER_CREATED/...',
  biz_no          VARCHAR(40)  NOT NULL,
  payload_json    JSON         NOT NULL,
  status          TINYINT      NOT NULL DEFAULT 0 COMMENT '0待投递 10已投递 20投递失败 30已消费',
  retry_count     INT          NOT NULL DEFAULT 0,
  next_retry_time DATETIME     NULL,
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_event_no (event_no),
  KEY idx_status_retry (status, next_retry_time) COMMENT '投递器扫描入口'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='本地事件表（Outbox）';

CREATE TABLE shop_center.t_event_consume (
  id           BIGINT UNSIGNED NOT NULL,
  event_no     VARCHAR(40)  NOT NULL,
  consumer     VARCHAR(40)  NOT NULL COMMENT '消费者标识',
  consume_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_event_consumer (event_no, consumer) COMMENT '消费端幂等'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='事件消费记录';

-- ============================================================================
-- 二、物流域
-- ============================================================================

-- ---------------------------------------------------------------
-- 1. 履约 OMS（logistics_center；一单可拆多履约单，履约单是物流域主单）
-- ---------------------------------------------------------------
CREATE TABLE logistics_center.t_fulfillment_order (
  id                  BIGINT UNSIGNED NOT NULL,
  fulfill_no          VARCHAR(40)  NOT NULL,
  order_no            VARCHAR(32)  NOT NULL,
  tenant_id           BIGINT UNSIGNED NOT NULL DEFAULT 0,
  warehouse_id        BIGINT UNSIGNED NOT NULL,
  carrier_code        VARCHAR(20)  NULL,
  fulfill_status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0待分配 10已分配 20拣货中 30已出库 40运输中 50已签收 60已取消',
  allocate_time       DATETIME     NULL,
  outbound_time       DATETIME     NULL,
  sign_time           DATETIME     NULL,
  receiver_snapshot   JSON         NOT NULL COMMENT '收货人快照',
  version             INT          NOT NULL DEFAULT 0,
  create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_fulfill_no (fulfill_no),
  KEY idx_order_no (order_no),
  KEY idx_status_create (fulfill_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='履约单（分片键 order_no）';

CREATE TABLE logistics_center.t_fulfillment_item (
  id            BIGINT UNSIGNED NOT NULL,
  fulfill_no    VARCHAR(40)  NOT NULL,
  order_item_id BIGINT UNSIGNED NOT NULL,
  sku_id        BIGINT UNSIGNED NOT NULL,
  sku_snapshot  JSON         NOT NULL COMMENT 'SKU快照',
  quantity      INT          NOT NULL,
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_fulfill (fulfill_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='履约明细';

CREATE TABLE logistics_center.t_fulfillment_log (
  id          BIGINT UNSIGNED NOT NULL,
  fulfill_no  VARCHAR(40)  NOT NULL,
  from_status TINYINT      NOT NULL,
  to_status   TINYINT      NOT NULL,
  operator    VARCHAR(64)  NOT NULL DEFAULT 'system',
  remark      VARCHAR(255) DEFAULT '',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_fulfill (fulfill_no, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='履约状态流水（append-only）';

-- ---------------------------------------------------------------
-- 2. WMS 仓储
-- ---------------------------------------------------------------
CREATE TABLE logistics_center.t_warehouse (
  id             BIGINT UNSIGNED NOT NULL,
  warehouse_code VARCHAR(20)  NOT NULL,
  name           VARCHAR(64)  NOT NULL,
  type           TINYINT      NOT NULL DEFAULT 1 COMMENT '1自营 2云仓 3退货仓',
  province       VARCHAR(32)  NOT NULL,
  city           VARCHAR(32)  NOT NULL,
  status         TINYINT      NOT NULL DEFAULT 1,
  priority       INT          NOT NULL DEFAULT 0 COMMENT '分仓排序依据',
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_wh_code (warehouse_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='仓库';

CREATE TABLE logistics_center.t_warehouse_rule (
  id           BIGINT UNSIGNED NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  rule_type    TINYINT      NOT NULL COMMENT '1禁运品类 2覆盖区域 3优先级加成',
  rule_value   VARCHAR(255) NOT NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_wh (warehouse_id, rule_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分仓规则（排除/排序）';

CREATE TABLE logistics_center.t_location (
  id            BIGINT UNSIGNED NOT NULL,
  warehouse_id  BIGINT UNSIGNED NOT NULL,
  location_code VARCHAR(32)  NOT NULL,
  zone          VARCHAR(16)  NOT NULL DEFAULT '' COMMENT '库区',
  type          TINYINT      NOT NULL DEFAULT 1 COMMENT '1存储 2拣货 3不良品 4报废',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_wh_loc (warehouse_id, location_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='库位';

CREATE TABLE logistics_center.t_inbound_order (
  id          BIGINT UNSIGNED NOT NULL,
  inbound_no  VARCHAR(40)  NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  supplier_id BIGINT UNSIGNED NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0待收货 10部分收货 20已收货 30已上架 40已关闭',
  expect_time DATETIME     NULL,
  receive_time DATETIME    NULL,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_inbound_no (inbound_no),
  KEY idx_wh_status (warehouse_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='入库单';

CREATE TABLE logistics_center.t_inbound_item (
  id          BIGINT UNSIGNED NOT NULL,
  inbound_no  VARCHAR(40)  NOT NULL,
  sku_id      BIGINT UNSIGNED NOT NULL,
  expect_qty  INT          NOT NULL,
  actual_qty  INT          NOT NULL DEFAULT 0,
  location_id BIGINT UNSIGNED NULL COMMENT '上架库位',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_inbound (inbound_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='入库明细';

CREATE TABLE logistics_center.t_outbound_order (
  id           BIGINT UNSIGNED NOT NULL,
  outbound_no  VARCHAR(40)  NOT NULL,
  fulfill_no   VARCHAR(40)  NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  wave_no      VARCHAR(40)  DEFAULT '' COMMENT '波次号',
  status       TINYINT      NOT NULL DEFAULT 0 COMMENT '0待拣货 10拣货中 20已出库 30已取消',
  outbound_time DATETIME    NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_outbound_no (outbound_no),
  KEY idx_fulfill (fulfill_no) COMMENT '同一履约单防重复创建出库单',
  KEY idx_wh_status (warehouse_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出库单';

CREATE TABLE logistics_center.t_outbound_item (
  id          BIGINT UNSIGNED NOT NULL,
  outbound_no VARCHAR(40)  NOT NULL,
  sku_id      BIGINT UNSIGNED NOT NULL,
  quantity    INT          NOT NULL,
  location_id BIGINT UNSIGNED NULL,
  picked_qty  INT          NOT NULL DEFAULT 0,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_outbound (outbound_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出库明细';

CREATE TABLE logistics_center.t_picking_task (
  id          BIGINT UNSIGNED NOT NULL,
  task_no     VARCHAR(40)  NOT NULL,
  outbound_no VARCHAR(40)  NOT NULL,
  picker_id   BIGINT UNSIGNED NOT NULL DEFAULT 0,
  status      TINYINT      NOT NULL DEFAULT 0 COMMENT '0待分配 10拣货中 20已完成 30已取消',
  start_time  DATETIME     NULL,
  end_time    DATETIME     NULL,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_no (task_no),
  KEY idx_outbound (outbound_no),
  KEY idx_picker_status (picker_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='拣货任务';

CREATE TABLE logistics_center.t_stocktake_order (
  id           BIGINT UNSIGNED NOT NULL,
  stocktake_no VARCHAR(40)  NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  status       TINYINT      NOT NULL DEFAULT 0 COMMENT '0进行中 10已完成 20已取消',
  finish_time  DATETIME     NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_stocktake_no (stocktake_no),
  KEY idx_wh (warehouse_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='盘点单';

CREATE TABLE logistics_center.t_stocktake_item (
  id           BIGINT UNSIGNED NOT NULL,
  stocktake_no VARCHAR(40)  NOT NULL,
  sku_id       BIGINT UNSIGNED NOT NULL,
  location_id  BIGINT UNSIGNED NULL,
  book_qty     INT          NOT NULL,
  actual_qty   INT          NOT NULL,
  diff_qty     INT          NOT NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_stocktake (stocktake_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='盘点明细';

-- ---------------------------------------------------------------
-- 3. TMS 运输
-- ---------------------------------------------------------------
CREATE TABLE logistics_center.t_carrier (
  id            BIGINT UNSIGNED NOT NULL,
  carrier_code  VARCHAR(20)  NOT NULL,
  carrier_name  VARCHAR(64)  NOT NULL,
  carrier_type  TINYINT      NOT NULL DEFAULT 1 COMMENT '1快递 2快运 3自营配送',
  status        TINYINT      NOT NULL DEFAULT 1,
  api_config_json JSON       NULL COMMENT '接入配置（非密钥）',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_carrier_code (carrier_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='承运商主数据';

CREATE TABLE logistics_center.t_carrier_account (
  id            BIGINT UNSIGNED NOT NULL,
  carrier_code  VARCHAR(20)  NOT NULL,
  account_name  VARCHAR(64)  NOT NULL,
  app_key       VARCHAR(128) NOT NULL COMMENT '密钥加密存储',
  secret        VARCHAR(255) NOT NULL COMMENT '密钥加密存储',
  customer_code VARCHAR(64)  DEFAULT '',
  status        TINYINT      NOT NULL DEFAULT 1,
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_code_name (carrier_code, account_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='电子面单账号';

CREATE TABLE logistics_center.t_waybill (
  id                  BIGINT UNSIGNED NOT NULL,
  waybill_no          VARCHAR(40)  NOT NULL COMMENT '运单号，唯一',
  fulfill_no          VARCHAR(40)  NOT NULL,
  order_no            VARCHAR(32)  NOT NULL,
  carrier_code        VARCHAR(20)  NOT NULL,
  sender_snapshot     JSON         NULL,
  receiver_snapshot   JSON         NULL,
  status              TINYINT      NOT NULL DEFAULT 0 COMMENT '0已创建 10已揽收 20运输中 30派送中 40已签收 50异常 60退回；主状态只前进不回退',
  estimated_fee       BIGINT       NOT NULL DEFAULT 0,
  actual_fee          BIGINT       NOT NULL DEFAULT 0,
  create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_waybill_no (waybill_no),
  UNIQUE KEY uk_fulfill_active (fulfill_no) COMMENT '同一履约单只允许一个有效运单，唯一键兜底',
  KEY idx_carrier_status (carrier_code, status),
  KEY idx_order_no (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='运单（分片键 waybill_no）';

CREATE TABLE logistics_center.t_waybill_track (
  id           BIGINT UNSIGNED NOT NULL,
  waybill_no   VARCHAR(40)  NOT NULL,
  track_status TINYINT      NOT NULL,
  track_desc   VARCHAR(255) NOT NULL,
  location     VARCHAR(100) DEFAULT '',
  track_time   DATETIME     NOT NULL COMMENT '承运商轨迹时间',
  raw_json     JSON         NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_waybill_time (waybill_no, track_time, track_status) COMMENT '去重，append-only 只插不改',
  KEY idx_waybill_time (waybill_no, track_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='运单轨迹（append-only，分片键 waybill_no + 按月归档）';

CREATE TABLE logistics_center.t_waybill_track_offset (
  id             BIGINT UNSIGNED NOT NULL,
  waybill_no     VARCHAR(40)  NOT NULL,
  last_track_time DATETIME    NOT NULL COMMENT '增量拉取游标',
  last_sync_time DATETIME     NOT NULL,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_waybill (waybill_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='轨迹增量拉取游标（避免重复拉全量）';

-- ---------------------------------------------------------------
-- 4. BMS 计费与对账（billing_center）
-- ---------------------------------------------------------------
CREATE TABLE billing_center.t_freight_rule (
  id               BIGINT UNSIGNED NOT NULL,
  carrier_code     VARCHAR(20)  NOT NULL,
  rule_type        TINYINT      NOT NULL COMMENT '1标准 2区域特殊 3大件',
  region           VARCHAR(64)  DEFAULT '' COMMENT '省/市编码',
  weight_from      INT          NOT NULL DEFAULT 0 COMMENT '克',
  weight_to        INT          NOT NULL DEFAULT 0,
  first_weight_fee BIGINT       NOT NULL DEFAULT 0 COMMENT '首重费用(分)',
  additional_fee   BIGINT       NOT NULL DEFAULT 0 COMMENT '续重单位费用(分)',
  status           TINYINT      NOT NULL DEFAULT 1,
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_carrier (carrier_code, rule_type, region)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='运费规则';

CREATE TABLE billing_center.t_freight_bill (
  id             BIGINT UNSIGNED NOT NULL,
  bill_no        VARCHAR(40)  NOT NULL,
  waybill_no     VARCHAR(40)  NOT NULL,
  carrier_code   VARCHAR(20)  NOT NULL,
  weight         INT          NOT NULL DEFAULT 0 COMMENT '克',
  volume         INT          NOT NULL DEFAULT 0 COMMENT '立方厘米',
  fee_amount     BIGINT       NOT NULL DEFAULT 0 COMMENT '计费金额(分)',
  billing_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0待结算 10已确认 20已结算 30有差异',
  bill_date      DATE         NULL,
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bill_no (bill_no),
  UNIQUE KEY uk_waybill_bill (waybill_no) COMMENT '一运单一账单',
  KEY idx_carrier_date (carrier_code, bill_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='运费账单';

CREATE TABLE billing_center.t_warehouse_fee (
  id           BIGINT UNSIGNED NOT NULL,
  fee_no       VARCHAR(40)  NOT NULL,
  warehouse_id BIGINT UNSIGNED NOT NULL,
  fee_type     TINYINT      NOT NULL COMMENT '1仓租 2操作费 3耗材 4退货处理费',
  biz_no       VARCHAR(40)  NOT NULL COMMENT '关联业务单号',
  amount       BIGINT       NOT NULL COMMENT '金额(分)',
  billing_date DATE         NOT NULL,
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_fee_no (fee_no),
  KEY idx_wh_date (warehouse_id, billing_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='仓储费用';

CREATE TABLE billing_center.t_reconcile_task (
  id             BIGINT UNSIGNED NOT NULL,
  task_no        VARCHAR(40)  NOT NULL,
  biz_type       VARCHAR(20)  NOT NULL COMMENT 'ORDER_PAYMENT/INVENTORY/WAYBILL/FREIGHT/RETURN',
  reconcile_date DATE         NOT NULL,
  status         TINYINT      NOT NULL DEFAULT 0 COMMENT '0进行中 10完成 20失败',
  total_count    INT          NOT NULL DEFAULT 0,
  diff_count     INT          NOT NULL DEFAULT 0,
  finish_time    DATETIME     NULL,
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_task_no (task_no),
  KEY idx_date_type (reconcile_date, biz_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账任务';

CREATE TABLE billing_center.t_reconcile_diff (
  id            BIGINT UNSIGNED NOT NULL,
  task_no       VARCHAR(40)  NOT NULL,
  biz_type      VARCHAR(20)  NOT NULL COMMENT 'ORDER/INVENTORY/WAYBILL/FREIGHT/LOCK_RELEASED_BUT_PAID',
  biz_no        VARCHAR(40)  NOT NULL,
  diff_type     VARCHAR(30)  NOT NULL COMMENT 'MISSING_LOCAL/MISSING_REMOTE/AMOUNT/STATUS',
  local_value   VARCHAR(255) DEFAULT '',
  remote_value  VARCHAR(255) DEFAULT '',
  handle_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0待处理 10自动重试 20人工处理 30已闭环',
  handle_remark VARCHAR(255) DEFAULT '',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_task (task_no),
  KEY idx_biz (biz_type, biz_no) COMMENT '重复差异按 biz 去重',
  KEY idx_status (handle_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对账差异单（第一天就有，自动重试优先，人工兜底）';

-- ---------------------------------------------------------------
-- 5. 物流适配层
-- ---------------------------------------------------------------
CREATE TABLE logistics_center.t_carrier_request_log (
  id            BIGINT UNSIGNED NOT NULL,
  carrier_code  VARCHAR(20)  NOT NULL,
  api_name      VARCHAR(40)  NOT NULL COMMENT 'createWaybill/queryTrack/cancelWaybill',
  biz_no        VARCHAR(40)  NOT NULL,
  request_body  TEXT         NULL,
  response_body TEXT         NULL,
  status        TINYINT      NOT NULL DEFAULT 0 COMMENT '0成功 1失败',
  cost_ms       INT          NOT NULL DEFAULT 0,
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_carrier_biz (carrier_code, biz_no, create_time),
  KEY idx_biz (biz_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='承运商第三方调用日志（排障必备，先落日志再处理）';
