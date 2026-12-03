package com.gov.commerce.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 订单域（shop_center）：状态机唯一真相源。
 * order_status:  0待支付 10已支付 20待分配 30已分配 40拣货中 50已出库 60运输中 70已签收 80已完成 90已取消
 * pay_status:    0未支付 10支付中 20已支付 30已退款 40部分退款
 * ship_status:   0未发货 10部分发货 20已发货 30已签收
 * after_sale_status: 0无 10售后中 20售后完成
 * 所有转移：合法表校验 + CAS（UPDATE ... WHERE status=旧值）+ t_order_status_log 流水。
 */
@Service
public class OrderService {

    public static final Map<Integer, Set<Integer>> ORDER_TRANSITIONS = Map.of(
            0, Set.of(10, 90),
            10, Set.of(20, 90),
            20, Set.of(30, 90),
            30, Set.of(40),
            40, Set.of(50),
            50, Set.of(60),
            60, Set.of(70),
            70, Set.of(80)
    );

    public static String statusText(int st) {
        return switch (st) {
            case 0 -> "待支付"; case 10 -> "已支付"; case 20 -> "待分配"; case 30 -> "已分配";
            case 40 -> "拣货中"; case 50 -> "已出库"; case 60 -> "运输中"; case 70 -> "已签收";
            case 80 -> "已完成"; case 90 -> "已取消"; default -> "未知";
        };
    }

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final ObjectMapper om = new ObjectMapper();
    private final InventoryService inventory;

    public OrderService(JdbcTemplate jdbc, TransactionTemplate tx, Ids ids, InventoryService inventory) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.ids = ids;
        this.inventory = inventory;
    }

    /** 下单（链路一）：本地事务 = 订单落库 + 明细快照 + 同步预扣库存，任一失败整体回滚。 */
    public Map<String, Object> checkout(long userId, long addressId, List<Map<String, Object>> items) {
        if (items == null || items.isEmpty()) throw new BizException("PARAM", "商品清单不能为空");
        String orderNo = ids.orderNo();
        return tx.execute(st -> {
            Map<String, Object> addr = jdbc.queryForMap(
                    "SELECT receiver, phone, province, city, district, detail FROM shop_center.t_user_address WHERE id=? AND user_id=?",
                    addressId, userId);
            String receiverJson = json(addr);
            long total = 0;
            List<Map<String, Object>> enriched = new ArrayList<>();
            for (Map<String, Object> it : items) {
                long skuId = ((Number) it.get("skuId")).longValue();
                int qty = ((Number) it.get("quantity")).intValue();
                if (qty <= 0) throw new BizException("PARAM", "购买数量必须大于 0");
                Map<String, Object> sku = jdbc.queryForMap(
                        "SELECT s.id, s.sku_code, s.spec_json, s.sale_price, sp.title FROM shop_center.t_sku s " +
                        "LEFT JOIN shop_center.t_spu sp ON sp.id=s.spu_id WHERE s.id=? AND s.status=1", skuId);
                if (sku.get("title") == null) throw new BizException("SKU_OFF_SHELF", "SKU " + skuId + " 已下架");
                long price = ((Number) sku.get("sale_price")).longValue();
                total += price * qty;
                Map<String, Object> snap = new HashMap<>(sku);
                snap.put("quantity", qty);
                enriched.add(snap);
            }
            jdbc.update("INSERT INTO shop_center.t_order (id, order_no, tenant_id, user_id, order_status, pay_status, ship_status, after_sale_status, " +
                            "total_amount, discount_amount, freight_amount, pay_amount, receiver_snapshot, remark, version) " +
                            "VALUES (?,?,0,?,0,0,0,0,?,0,0,?,?, '', 0)",
                    ids.nextId(), orderNo, userId, total, total, receiverJson);
            for (Map<String, Object> snap : enriched) {
                long skuId = ((Number) snap.get("id")).longValue();
                long price = ((Number) snap.get("sale_price")).longValue();
                int qty = ((Number) snap.get("quantity")).intValue();
                Map<String, Object> snapOnly = new HashMap<>(snap);
                snapOnly.remove("quantity");
                jdbc.update("INSERT INTO shop_center.t_order_item (id, order_id, order_no, tenant_id, spu_id, sku_id, sku_snapshot, price, quantity, item_amount, discount_amount, real_amount) " +
                                "VALUES (?,?,?,?,?,?,?,?,?,?,0,?)", ids.nextId(), orderId(orderNo), orderNo, 0, spuIdOf(skuId), skuId,
                        json(snapOnly), price, qty, price * qty, price * qty);
            }
            jdbc.update("INSERT INTO shop_center.t_order_operate_log (id, order_no, action, operator_type, operator_id, detail_json) VALUES (?,?,?,?,?,?)",
                    ids.nextId(), orderNo, "CREATE_ORDER", 1, userId, "{\"channel\":\"web\"}");
            // 同步边界：下单只做订单落库 + 库存锁定（任一失败整体回滚）
            List<Map<String, Object>> lockItems = items.stream()
                    .map(i -> Map.<String, Object>of("skuId", ((Number) i.get("skuId")).longValue(),
                            "quantity", ((Number) i.get("quantity")).intValue()))
                    .toList();
            inventory.lock(orderNo, lockItems);
            Map<String, Object> result = new HashMap<>();
            result.put("orderNo", orderNo);
            result.put("totalAmount", total);
            result.put("orderStatus", 0);
            result.put("orderStatusText", "待支付");
            return result;
        });
    }

    private String json(Object o) {
        try {
            return om.writeValueAsString(o);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private Long orderId(String orderNo) {
        return jdbc.queryForObject("SELECT id FROM shop_center.t_order WHERE order_no=?", Long.class, orderNo);
    }

    private Long spuIdOf(long skuId) {
        Long spu = jdbc.queryForObject("SELECT spu_id FROM shop_center.t_sku WHERE id=?", Long.class, skuId);
        return spu == null ? 0 : spu;
    }

    /** 状态机 CAS 转移 + 流水。返回 false 表示重复或非法转移（调用方按幂等处理）。 */
    public boolean transition(String orderNo, int from, int to, String operator, String remark) {
        Set<Integer> allowed = ORDER_TRANSITIONS.get(from);
        if (allowed == null || !allowed.contains(to)) return false;
        int n = jdbc.update("UPDATE shop_center.t_order SET order_status=? WHERE order_no=? AND order_status=?", to, orderNo, from);
        if (n == 0) return false;
        jdbc.update("INSERT INTO shop_center.t_order_status_log (id, order_no, status_type, from_status, to_status, operator, remark) VALUES (?,?,1,?,?,?,?)",
                ids.nextId(), orderNo, from, to, operator, remark == null ? "" : remark);
        return true;
    }

    public void setPayStatus(String orderNo, int from, int to, String operator) {
        int n = jdbc.update("UPDATE shop_center.t_order SET pay_status=? WHERE order_no=? AND pay_status=?", to, orderNo, from);
        if (n == 1) {
            jdbc.update("INSERT INTO shop_center.t_order_status_log (id, order_no, status_type, from_status, to_status, operator, remark) VALUES (?,?,2,?,?,?,'')",
                    ids.nextId(), orderNo, from, to, operator);
        }
    }

    public void setShipStatus(String orderNo, int from, int to, String operator) {
        int n = jdbc.update("UPDATE shop_center.t_order SET ship_status=?, ship_time=? WHERE order_no=? AND ship_status=?",
                to, Timestamp.valueOf(LocalDateTime.now()), orderNo, from);
        if (n == 1) {
            jdbc.update("INSERT INTO shop_center.t_order_status_log (id, order_no, status_type, from_status, to_status, operator, remark) VALUES (?,?,3,?,?,?,'')",
                    ids.nextId(), orderNo, from, to, operator);
        }
    }

    public Map<String, Object> get(String orderNo) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM shop_center.t_order WHERE order_no=?", orderNo);
        if (rows.isEmpty()) throw new BizException("NOT_FOUND", "订单不存在：" + orderNo);
        Map<String, Object> o = rows.get(0);
        o.put("orderStatusText", statusText(((Number) o.get("order_status")).intValue()));
        return o;
    }

    /** 取消（仅待支付/已支付未发货前 0/10/20 允许，演示取 0）：CAS + 释放库存 + 关闭支付单。 */
    public Map<String, Object> cancel(String orderNo, String reason, String operator) {
        Map<String, Object> order = get(orderNo);
        int st = ((Number) order.get("order_status")).intValue();
        if (st != 0) throw new BizException("STATE", "订单当前为「" + statusText(st) + "」，仅待支付订单可取消");
        return tx.execute(s -> {
            if (!transition(orderNo, 0, 90, operator, reason)) {
                throw new BizException("STATE", "取消失败：订单状态已变化（重复取消或竞争），请刷新后查看");
            }
            jdbc.update("UPDATE shop_center.t_order SET cancel_time=? WHERE order_no=?",
                    Timestamp.valueOf(LocalDateTime.now()), orderNo);
            inventory.release(orderNo);
            jdbc.update("UPDATE shop_center.t_payment SET status=30 WHERE order_no=? AND status=0", orderNo);
            jdbc.update("INSERT INTO shop_center.t_order_operate_log (id, order_no, action, operator_type, operator_id, detail_json) VALUES (?,?,?,?,?,?)",
                    ids.nextId(), orderNo, "CANCEL", 1, 0, "{\"reason\":\"" + reason + "\"}");
            return Map.of("orderNo", orderNo, "orderStatus", 90, "orderStatusText", "已取消", "stockReleased", true);
        });
    }

    /** 确认收货：70 已签收 → 80 已完成。 */
    public Map<String, Object> confirmReceipt(String orderNo) {
        if (!transition(orderNo, 70, 80, "user", "确认收货")) {
            throw new BizException("STATE", "仅已签收（70）订单可确认收货");
        }
        jdbc.update("UPDATE shop_center.t_order SET finish_time=? WHERE order_no=?", Timestamp.valueOf(LocalDateTime.now()), orderNo);
        return Map.of("orderNo", orderNo, "orderStatus", 80, "orderStatusText", "已完成");
    }

    /** 标记售后中/完成 */
    public void setAfterSaleStatus(String orderNo, int to) {
        jdbc.update("UPDATE shop_center.t_order SET after_sale_status=? WHERE order_no=?", to, orderNo);
    }

    public List<Map<String, Object>> list(Long userId, String orderNo, Integer orderStatus, Integer payStatus, Integer shipStatus,
                                          Integer afterSaleStatus, String abnormal, int page, int size) {
        StringBuilder sql = new StringBuilder(
                "SELECT o.order_no, o.user_id, o.order_status, o.pay_status, o.ship_status, o.after_sale_status, " +
                "o.total_amount, o.pay_amount, o.create_time, o.pay_time, o.ship_time, o.cancel_time, " +
                "(SELECT COUNT(*) FROM logistics_center.t_fulfillment_order f WHERE f.order_no=o.order_no) AS fulfill_count, " +
                "(SELECT COUNT(*) FROM logistics_center.t_waybill wb WHERE wb.order_no=o.order_no) AS waybill_count " +
                "FROM shop_center.t_order o WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (userId != null) { sql.append(" AND o.user_id=?"); args.add(userId); }
        if (orderNo != null && !orderNo.isBlank()) { sql.append(" AND o.order_no LIKE ?"); args.add("%" + orderNo.trim() + "%"); }
        if (orderStatus != null) { sql.append(" AND o.order_status=?"); args.add(orderStatus); }
        if (payStatus != null) { sql.append(" AND o.pay_status=?"); args.add(payStatus); }
        if (shipStatus != null) { sql.append(" AND o.ship_status=?"); args.add(shipStatus); }
        if (afterSaleStatus != null) { sql.append(" AND o.after_sale_status=?"); args.add(afterSaleStatus); }
        if (abnormal != null && !abnormal.isEmpty()) {
            // 异常：支付成功未分配(10停留)/出库超时(30已分配但超24h未出库)/有售后
            sql.append(" AND ( (o.order_status=10 AND o.pay_time < DATE_SUB(NOW(), INTERVAL 1 HOUR)) " +
                    "OR (EXISTS(SELECT 1 FROM logistics_center.t_fulfillment_order f2 WHERE f2.order_no=o.order_no AND f2.fulfill_status=10 AND f2.allocate_time < DATE_SUB(NOW(), INTERVAL 24 HOUR))) " +
                    "OR o.after_sale_status=10 )");
        }
        sql.append(" ORDER BY o.id DESC LIMIT ? OFFSET ?");
        int safeSize = Math.max(1, Math.min(size, 100));
        args.add(safeSize);
        args.add((Math.max(page, 1) - 1) * safeSize);
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    /** 订单详情（下钻式）：概览/支付/履约/物流/售后/日志 六个 Tab 的全部数据。 */
    public Map<String, Object> detail(String orderNo) {
        Map<String, Object> order = get(orderNo);
        Map<String, Object> result = new HashMap<>();
        result.put("order", order);
        result.put("items", jdbc.queryForList("SELECT * FROM shop_center.t_order_item WHERE order_no=? ORDER BY id", orderNo));
        result.put("payments", jdbc.queryForList("SELECT * FROM shop_center.t_payment WHERE order_no=? ORDER BY id", orderNo));
        result.put("callbackLogs", jdbc.queryForList(
                "SELECT l.channel, l.channel_trade_no, l.process_status, l.create_time, LEFT(l.raw_body, 200) AS raw_body " +
                "FROM shop_center.t_payment_callback_log l " +
                "WHERE l.channel_trade_no IN (SELECT channel_trade_no FROM shop_center.t_payment WHERE order_no=? AND channel_trade_no IS NOT NULL) " +
                "ORDER BY l.id DESC LIMIT 20", orderNo));
        result.put("refunds", jdbc.queryForList("SELECT * FROM shop_center.t_refund WHERE order_no=? ORDER BY id", orderNo));
        result.put("fulfillments", jdbc.queryForList(
                "SELECT f.*, (SELECT COUNT(*) FROM logistics_center.t_outbound_order ob WHERE ob.fulfill_no=f.fulfill_no) AS outbound_count " +
                "FROM logistics_center.t_fulfillment_order f WHERE f.order_no=? ORDER BY f.id", orderNo));
        List<Map<String, Object>> fulfils = (List<Map<String, Object>>) result.get("fulfillments");
        for (Map<String, Object> f : fulfils) {
            String fno = (String) f.get("fulfill_no");
            f.put("items", jdbc.queryForList("SELECT fi.*, s.sku_code FROM logistics_center.t_fulfillment_item fi " +
                    "LEFT JOIN shop_center.t_sku s ON s.id=fi.sku_id WHERE fi.fulfill_no=?", fno));
            f.put("outbounds", jdbc.queryForList("SELECT * FROM logistics_center.t_outbound_order WHERE fulfill_no=?", fno));
        }
        List<Map<String, Object>> waybills = jdbc.queryForList(
                "SELECT * FROM logistics_center.t_waybill WHERE order_no=? ORDER BY id", orderNo);
        for (Map<String, Object> wb : waybills) {
            String wno = (String) wb.get("waybill_no");
            wb.put("tracks", jdbc.queryForList(
                    "SELECT track_time, track_status, track_desc, location FROM logistics_center.t_waybill_track " +
                    "WHERE waybill_no=? ORDER BY track_time DESC", wno));
            Map<String, Object> offset = null;
            try { offset = jdbc.queryForMap("SELECT last_track_time, last_sync_time FROM logistics_center.t_waybill_track_offset WHERE waybill_no=?", wno); }
            catch (Exception ignored) { }
            wb.put("trackOffset", offset); // 区分"承运商未回传"（显示最后同步时间）
        }
        result.put("waybills", waybills);
        List<Map<String, Object>> afterSales = jdbc.queryForList(
                "SELECT * FROM shop_center.t_after_sale WHERE order_no=? ORDER BY id", orderNo);
        for (Map<String, Object> as : afterSales) {
            String ano = (String) as.get("after_sale_no");
            as.put("logs", jdbc.queryForList("SELECT * FROM shop_center.t_after_sale_log WHERE after_sale_no=? ORDER BY id", ano));
            as.put("returnOrder", jdbc.queryForList("SELECT * FROM shop_center.t_return_order WHERE after_sale_no=?", ano));
        }
        result.put("afterSales", afterSales);
        result.put("stateLogs", jdbc.queryForList(
                "SELECT status_type, from_status, to_status, operator, remark, create_time FROM shop_center.t_order_status_log WHERE order_no=? ORDER BY id", orderNo));
        result.put("operateLogs", jdbc.queryForList(
                "SELECT action, operator_type, operator_id, detail_json, create_time FROM shop_center.t_order_operate_log WHERE order_no=? ORDER BY id", orderNo));
        return result;
    }
}
