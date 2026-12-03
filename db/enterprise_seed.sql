-- 目标态种子数据（幂等：先清后插）
USE logistics_center;
DELETE FROM t_warehouse_rule; DELETE FROM t_location; DELETE FROM t_picking_task;
DELETE FROM t_stocktake_item; DELETE FROM t_stocktake_order;
DELETE FROM t_outbound_item; DELETE FROM t_outbound_order;
DELETE FROM t_inbound_item; DELETE FROM t_inbound_order;
DELETE FROM t_fulfillment_item; DELETE FROM t_fulfillment_log; DELETE FROM t_fulfillment_order;
DELETE FROM t_waybill_track_offset; DELETE FROM t_waybill_track; DELETE FROM t_waybill;
DELETE FROM t_carrier_request_log; DELETE FROM t_carrier_account; DELETE FROM t_carrier;

INSERT INTO t_warehouse (id, warehouse_code, name, type, province, city, status, priority) VALUES
 (7101,'WH-EAST','华东仓',1,'上海市','上海市',1,100),
 (7102,'WH-NORTH','华北仓',1,'北京市','北京市',1,80),
 (7103,'WH-RETURN','退货中心仓',3,'上海市','上海市',1,0);
INSERT INTO t_location (id, warehouse_id, location_code, zone, type) VALUES
 (7201,7101,'A-01-01','A',1),(7202,7101,'A-01-02','A',1),(7203,7102,'B-02-01','B',1),(7204,7103,'R-01-01','R',4);
INSERT INTO t_carrier (id, carrier_code, carrier_name, carrier_type, status) VALUES
 (7501,'SF','顺丰速运',1,1),(7502,'YTO','圆通速递',1,1),(7503,'ZTO','中通快递',1,1),
 (7504,'JD','京东物流',1,1),(7505,'EMS','邮政EMS',1,1);
INSERT INTO billing_center.t_freight_rule (id, carrier_code, rule_type, region, weight_from, weight_to, first_weight_fee, additional_fee, status) VALUES
 (7601,'SF',1,'',0,0,1200,200,1),(7602,'YTO',1,'',0,0,600,100,1),(7603,'ZTO',1,'',0,0,600,100,1);

USE shop_center;
DELETE FROM t_order_discount; DELETE FROM t_coupon; DELETE FROM t_coupon_template;
DELETE FROM t_refund_item; DELETE FROM t_refund; DELETE FROM t_payment_callback_log; DELETE FROM t_payment;
DELETE FROM t_after_sale_log; DELETE FROM t_return_order; DELETE FROM t_after_sale;
DELETE FROM t_order_status_log; DELETE FROM t_order_operate_log; DELETE FROM t_order_item; DELETE FROM t_order;
DELETE FROM t_event_consume; DELETE FROM t_event_outbox;
DELETE FROM t_cart_item; DELETE FROM t_sku_attr; DELETE FROM t_spu_attr; DELETE FROM t_sku; DELETE FROM t_spu; DELETE FROM t_brand; DELETE FROM t_category;
DELETE FROM t_user_auth; DELETE FROM t_user_address; DELETE FROM t_user;

INSERT INTO t_user (id, tenant_id, phone, email, nickname, status) VALUES
 (10001,0,'13800000001','u1@demo.com','演示用户A',1),(10002,0,'13800000002','u2@demo.com','演示用户B',1);
INSERT INTO t_user_address (id, user_id, receiver, phone, province, city, district, detail, is_default) VALUES
 (10011,10001,'张三','13800000001','上海市','上海市','浦东新区','张江高科技园区博云路2号',1),
 (10012,10002,'李四','13800000002','北京市','北京市','海淀区','中关村大街1号',1);

INSERT INTO t_category (id, parent_id, name, level, sort, status) VALUES (8001,0,'数码',1,1,1);
INSERT INTO t_brand (id, name, status) VALUES (8101,'DemoBrand',1);
INSERT INTO t_spu (id, tenant_id, category_id, brand_id, title, status) VALUES (8201,0,8001,8101,'无线蓝牙耳机',1),(8202,0,8001,8101,'智能手表',1);
INSERT INTO t_sku (id, spu_id, tenant_id, sku_code, spec_json, sale_price, status) VALUES
 (8301,8201,0,'SKU-EP-BLK','{"颜色":"黑"}',19900,1),
 (8302,8201,0,'SKU-EP-WHT','{"颜色":"白"}',18900,1),
 (8303,8202,0,'SKU-WATCH-42','{"表盘":"42mm"}',89900,1);

USE inventory_center;
DELETE FROM t_inventory_flow; DELETE FROM t_inventory_lock; DELETE FROM t_inventory_stocktake; DELETE FROM t_inventory;
INSERT INTO t_inventory (id, sku_id, warehouse_id, tenant_id, total_qty, locked_qty, safety_qty, available_qty, version) VALUES
 (8401,8301,7101,0,100,0,5,95,0),
 (8402,8302,7101,0,80,0,5,75,0),
 (8403,8303,7102,0,30,0,2,28,0);
