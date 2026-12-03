-- Run against the API governance database.
CREATE TABLE IF NOT EXISTS rag_knowledge_article (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  seed_key VARCHAR(64) DEFAULT NULL,
  title VARCHAR(160) NOT NULL,
  content TEXT NOT NULL,
  enabled TINYINT NOT NULL DEFAULT 1,
  revision INT NOT NULL DEFAULT 1,
  embedding_model VARCHAR(100) DEFAULT NULL,
  indexed_at DATETIME DEFAULT NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rag_seed_key (seed_key),
  KEY idx_rag_enabled (enabled, id),
  FULLTEXT KEY ft_rag_title_content (title, content) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO rag_knowledge_article (seed_key, title, content) VALUES
 ('checkout', '购物车结算和支付',
  '登录云商城后，在商品列表或商品详情选择加入购物车。打开购物车，可以核对商品、调整数量或移除商品，再进入结算。确认订单前填写收货信息，并选择支付方式。提交成功后，可在我的订单找到该笔订单并继续支付。'),
 ('payment-timeout', '待支付订单的 15 分钟保留规则',
  '下单后，待支付订单的库存会预留 15 分钟。请在我的订单或订单详情点击去支付，在限时内完成支付。待支付订单超时后由系统自动取消，并释放预留库存。若还想购买，需要重新下单并以当时的库存为准。'),
 ('order', '查看订单与取消操作',
  '登录后打开我的订单，可以查看自己的订单并按状态筛选。点击订单进入详情，查看商品明细、支付和物流信息。是否可以取消，以该订单页面当前提供的操作为准。订单相关的实时状态应查询当前订单。'),
 ('tracking', '跟踪物流和确认收货',
  '发货后，可在订单详情查看物流状态。点击查看完整轨迹，或在物流跟踪页面按订单号查询，可以查看物流节点及预计送达信息。实际收货后，请在订单页面按当前物流状态使用确认收货。'),
 ('human-support', '联系电商商家和物流客服',
  '在订单详情的商品明细里选择联系商家，咨询会发给对应商品的电商商户。已分配商户的运单可以选择联系物流客服，咨询会进入物流商户的客服队列。重新连接后可以继续查看聊天记录。'),
 ('ranking', '查看商城销量排行榜',
  '商城首页的销量排行榜按累计销售件数展示排名靠前的商品。桌面端在商品列表右侧查看。点击榜单商品可进入详情。商品列表里的销量排序还能结合当前分类或关键词筛选。')
ON DUPLICATE KEY UPDATE id = rag_knowledge_article.id;
