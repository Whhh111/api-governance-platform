-- 在电商、商户库初始化及店铺字段迁移完成后执行。
-- DEMO50-* 为本批种子数据的编号。重复执行只补充缺少的记录。
USE ecommerce_demo;
SET NAMES utf8mb4;

CREATE TEMPORARY TABLE seed_catalog_categories (
  category_no INT PRIMARY KEY,
  category_name VARCHAR(64) NOT NULL
);
INSERT INTO seed_catalog_categories VALUES
  (1, '手机数码'), (2, '电脑办公'), (3, '家用电器'),
  (4, '服饰鞋包'), (5, '食品生鲜'), (6, '运动户外');

CREATE TEMPORARY TABLE seed_catalog_shops (
  shop_no INT PRIMARY KEY,
  category_no INT NOT NULL,
  brand VARCHAR(64) NOT NULL,
  shop_name VARCHAR(128) NOT NULL
);
INSERT INTO seed_catalog_shops VALUES
  (1, 1, '星屿', '星屿数码店'),
  (2, 1, '云弦', '云弦智能配件店'),
  (3, 1, '微光', '微光手机配件店'),
  (4, 1, '听澜', '听澜音频数码店'),
  (5, 1, '青络', '青络数码生活馆'),
  (6, 1, '极昼', '极昼移动科技店'),
  (7, 1, '泊声', '泊声影音配件店'),
  (8, 1, '森影', '森影智能装备店'),
  (9, 1, '简脉', '简脉数码研选'),
  (10, 2, '知格', '知格办公设备店'),
  (11, 2, '栖木', '栖木桌面办公店'),
  (12, 2, '南窗', '南窗电脑配件店'),
  (13, 2, '像素岛', '像素岛电脑外设店'),
  (14, 2, '一页', '一页办公精选店'),
  (15, 2, '朗序', '朗序办公科技店'),
  (16, 2, '方寸', '方寸桌面设备馆'),
  (17, 2, '行舟', '行舟效率工具店'),
  (18, 3, '谷风', '谷风小家电店'),
  (19, 3, '暖屿', '暖屿家居电器店'),
  (20, 3, '净川', '净川家庭电器店'),
  (21, 3, '松岚', '松岚厨房电器店'),
  (22, 3, '朝沐', '朝沐生活电器店'),
  (23, 3, '禾满', '禾满家电生活馆'),
  (24, 3, '序家', '序家品质电器店'),
  (25, 3, '一盏', '一盏居家电器店'),
  (26, 4, '南枝', '南枝日常服饰店'),
  (27, 4, '拾布', '拾布服饰鞋包店'),
  (28, 4, '未棉', '未棉衣物店'),
  (29, 4, '路拾', '路拾通勤鞋包店'),
  (30, 4, '春渡', '春渡衣橱'),
  (31, 4, '山青', '山青简约服饰店'),
  (32, 4, '折线', '折线日用鞋包店'),
  (33, 4, '棉里', '棉里生活服饰店'),
  (34, 5, '禾野', '禾野食品店'),
  (35, 5, '山谷味', '山谷味粮油铺'),
  (36, 5, '见果', '见果果蔬食品店'),
  (37, 5, '咸甜集', '咸甜集零食铺'),
  (38, 5, '麦雨', '麦雨谷物食品店'),
  (39, 5, '青穗', '青穗农产精选店'),
  (40, 5, '米仓日记', '米仓日记食品店'),
  (41, 5, '茶与日', '茶与日食品铺'),
  (42, 6, '山径', '山径户外装备店'),
  (43, 6, '野栖', '野栖露营用品店'),
  (44, 6, '拾峰', '拾峰运动户外店'),
  (45, 6, '青石步', '青石步徒步装备店'),
  (46, 6, '晨跃', '晨跃健身用品店'),
  (47, 6, '向野', '向野轻户外店'),
  (48, 6, '原野线', '原野线户外生活馆'),
  (49, 6, '松径', '松径运动装备店'),
  (50, 6, '片山', '片山露营装备店');

CREATE TEMPORARY TABLE seed_catalog_models (
  category_no INT NOT NULL,
  model_no INT NOT NULL,
  title VARCHAR(100) NOT NULL,
  variant_a VARCHAR(40) NOT NULL,
  variant_b VARCHAR(40) NOT NULL,
  base_price DECIMAL(10,2) NOT NULL,
  variant_difference DECIMAL(10,2) NOT NULL,
  PRIMARY KEY (category_no, model_no)
);
INSERT INTO seed_catalog_models VALUES
  (1, 1, '真无线蓝牙耳机', '曜石黑', '云雾白', 139.00, 0),
  (1, 2, '氮化镓快充充电器', '30W 单口', '65W 双口', 69.00, 60),
  (1, 3, 'USB-C 编织数据线', '1米', '2米', 19.90, 10),
  (1, 4, '磁吸移动电源', '5000mAh', '10000mAh', 109.00, 50),
  (1, 5, '便携蓝牙音箱', '砂岩灰', '苔原绿', 129.00, 0),
  (1, 6, '智能运动手环', '标准款', 'NFC款', 159.00, 30),
  (1, 7, '磁吸车载手机支架', '出风口款', '吸盘款', 39.90, 10),
  (1, 8, '折叠桌面手机支架', '铝合金银', '石墨灰', 29.90, 0),
  (1, 9, '无线领夹麦克风', '一拖一', '一拖二', 159.00, 90),
  (1, 10, '蓝牙找物器', '单只装', '双只装', 49.00, 35),
  (2, 1, '静音无线鼠标', '黑色', '浅灰色', 49.00, 0),
  (2, 2, '无线机械键盘', '茶轴', '红轴', 229.00, 0),
  (2, 3, 'USB-C 扩展坞', '五合一', '八合一', 119.00, 80),
  (2, 4, '移动固态硬盘', '512GB', '1TB', 259.00, 180),
  (2, 5, '可调节笔记本支架', '基础款', '升降款', 59.00, 40),
  (2, 6, '全高清网络摄像头', '1080P', '2K', 99.00, 50),
  (2, 7, '办公显示器', '24英寸', '27英寸', 499.00, 200),
  (2, 8, '墨仓式打印机', '基础款', '无线款', 549.00, 150),
  (2, 9, '桌面大号鼠标垫', '60×30cm', '80×40cm', 29.90, 15),
  (2, 10, '护眼屏幕挂灯', '触控款', '无线遥控款', 109.00, 40),
  (3, 1, '玻璃电热水壶', '1.2L', '1.7L', 89.00, 30),
  (3, 2, '可视窗空气炸锅', '4L', '6L', 239.00, 100),
  (3, 3, '智能预约电饭煲', '2L', '4L', 189.00, 90),
  (3, 4, '无雾空气加湿器', '3L', '5L', 199.00, 90),
  (3, 5, '手持无线吸尘器', '标准套装', '多刷头套装', 219.00, 70),
  (3, 6, '电动磨豆机', '便携款', '桌面款', 109.00, 60),
  (3, 7, '即热饮水机', '2L', '3L', 249.00, 80),
  (3, 8, '迷你便携榨汁杯', '300ml', '500ml', 79.00, 20),
  (3, 9, '便携蒸汽挂烫机', '折叠款', '大水箱款', 119.00, 40),
  (3, 10, '静音循环风扇', '桌面款', '落地款', 139.00, 80),
  (4, 1, '纯棉圆领短袖', '米白 M', '墨绿 L', 59.00, 0),
  (4, 2, '连帽抓绒卫衣', '浅灰 M', '藏蓝 L', 119.00, 0),
  (4, 3, '直筒休闲长裤', '卡其 M', '黑色 L', 129.00, 0),
  (4, 4, '轻量防泼水外套', '沙色 M', '炭灰 L', 189.00, 0),
  (4, 5, '透气网面休闲鞋', '浅灰 38码', '黑色 42码', 129.00, 0),
  (4, 6, '帆布托特包', '原色小号', '藏蓝大号', 49.00, 20),
  (4, 7, '通勤双肩包', '15L', '22L', 109.00, 40),
  (4, 8, '针织围巾', '燕麦色', '烟灰色', 49.00, 0),
  (4, 9, '棉质短袜', '白色 3双', '混色 6双', 19.90, 15),
  (4, 10, '轻便随身斜挎包', '砂岩色', '苔绿色', 59.00, 0),
  (5, 1, '原味即食燕麦片', '500g', '1kg', 16.90, 12),
  (5, 2, '香软粳米', '2.5kg', '5kg', 29.90, 25),
  (5, 3, '混合坚果', '200g', '400g', 29.90, 23),
  (5, 4, '冻干草莓脆', '30g', '60g', 12.90, 9),
  (5, 5, '烘焙海苔片', '10袋装', '20袋装', 17.90, 14),
  (5, 6, '挂耳咖啡', '8包', '16包', 39.90, 28),
  (5, 7, '茉莉绿茶', '50g', '100g', 26.90, 20),
  (5, 8, '杂粮面条', '400g', '800g', 12.90, 8),
  (5, 9, '小麦苏打饼干', '300g', '600g', 15.90, 11),
  (5, 10, '罐装椴树蜂蜜', '250g', '500g', 29.90, 22),
  (6, 1, '防滑瑜伽垫', '6mm', '10mm', 69.00, 25),
  (6, 2, '折叠露营椅', '标准款', '加宽款', 89.00, 40),
  (6, 3, '双人速开帐篷', '基本套装', '含防潮垫', 299.00, 60),
  (6, 4, '铝合金登山杖', '单支', '双支', 59.00, 45),
  (6, 5, '徒步双肩背包', '20L', '35L', 119.00, 60),
  (6, 6, '充电露营灯', '暖光款', '三色调光款', 55.00, 25),
  (6, 7, '不锈钢运动水壶', '500ml', '750ml', 49.00, 20),
  (6, 8, '健身弹力带', '三条套装', '五条套装', 29.90, 18),
  (6, 9, '折叠野餐垫', '150×180cm', '200×200cm', 49.90, 20),
  (6, 10, '轻量化睡袋', '夏季款', '三季款', 109.00, 70);

CREATE TEMPORARY TABLE seed_catalog_variants (variant_no INT PRIMARY KEY);
INSERT INTO seed_catalog_variants VALUES (1), (2);

START TRANSACTION;

INSERT INTO ec_category (name, parent_id, sort_order)
SELECT source.category_name, 0, source.category_no - 1
FROM seed_catalog_categories source
LEFT JOIN ec_category current_category ON current_category.name=source.category_name
WHERE current_category.id IS NULL
ON DUPLICATE KEY UPDATE id=ec_category.id;

INSERT INTO merchant_demo.mc_merchant (merchant_no, shop_name, shop_description, warehouse_name, status)
SELECT CONCAT('DEMO50-', LPAD(s.shop_no, 3, '0')), s.shop_name,
       CONCAT('主营', category.category_name, '，提供常用商品和多种规格。'),
       CONCAT(s.brand, '演示仓'), 'active'
FROM seed_catalog_shops s
JOIN seed_catalog_categories category ON category.category_no=s.category_no
LEFT JOIN merchant_demo.mc_merchant current_shop ON current_shop.merchant_no=CONCAT('DEMO50-', LPAD(s.shop_no, 3, '0'))
WHERE current_shop.id IS NULL
ORDER BY s.shop_no
ON DUPLICATE KEY UPDATE id=mc_merchant.id;

INSERT INTO ec_product (sku, name, category_id, merchant_id, brand, price, stock, status)
SELECT CONCAT('DEMO50-', LPAD(s.shop_no, 3, '0'), '-', LPAD((model.model_no - 1) * 2 + variant.variant_no, 2, '0')),
       CONCAT(s.brand, ' ', model.title, ' ', IF(variant.variant_no=1, model.variant_a, model.variant_b)),
       category.id, shop.id, s.brand,
       ROUND((model.base_price + IF(variant.variant_no=1, 0, model.variant_difference))
           * (1 + (MOD(s.shop_no, 7) - 3) * 0.015), 2),
       35 + MOD(s.shop_no * 79 + model.model_no * 41 + variant.variant_no * 17, 230),
       'on_sale'
FROM seed_catalog_shops s
JOIN seed_catalog_models model ON model.category_no=s.category_no
CROSS JOIN seed_catalog_variants variant
JOIN seed_catalog_categories source_category ON source_category.category_no=s.category_no
JOIN ec_category category ON category.name=source_category.category_name
JOIN merchant_demo.mc_merchant shop ON shop.merchant_no=CONCAT('DEMO50-', LPAD(s.shop_no, 3, '0'))
LEFT JOIN ec_product current_product ON current_product.sku=CONCAT('DEMO50-', LPAD(s.shop_no, 3, '0'), '-',
    LPAD((model.model_no - 1) * 2 + variant.variant_no, 2, '0'))
WHERE current_product.id IS NULL
ORDER BY s.shop_no, model.model_no, variant.variant_no
ON DUPLICATE KEY UPDATE id=ec_product.id;

INSERT INTO merchant_demo.mc_product
  (merchant_id, product_id, sku, name, category_name, brand, price, stock, sales, status)
SELECT p.merchant_id, p.id, p.sku, p.name, category.name, p.brand, p.price, p.stock, p.sales, p.status
FROM seed_catalog_shops s
JOIN merchant_demo.mc_merchant shop ON shop.merchant_no=CONCAT('DEMO50-', LPAD(s.shop_no, 3, '0'))
JOIN ec_product p ON p.merchant_id=shop.id AND p.sku LIKE CONCAT(shop.merchant_no, '-%')
JOIN ec_category category ON category.id=p.category_id
LEFT JOIN merchant_demo.mc_product current_product ON current_product.merchant_id=shop.id AND current_product.product_id=p.id
WHERE current_product.id IS NULL
ON DUPLICATE KEY UPDATE id=mc_product.id;

COMMIT;

DROP TEMPORARY TABLE seed_catalog_variants, seed_catalog_models, seed_catalog_shops, seed_catalog_categories;
