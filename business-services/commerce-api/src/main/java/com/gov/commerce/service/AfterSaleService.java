package com.gov.commerce.service;

import com.gov.commerce.common.ApiResponse.BizException;
import com.gov.commerce.common.Ids;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 售后域（链路三）：钱和货状态分开。
 * refund_status: 0未退款 10退款中 20已退款 30退款失败
 * return_status: 0无需退货 10待寄回 20运输中 30已签收 40质检中 50质检完成 60已入库
 * status:        0待审核 10审核通过 20处理中 30已完成 40已关闭
 * 关键原则：退货签收 ≠ 可售回补，质检合格（inspect CAS 0→10→20）才 restock。
 */
@Service
public class AfterSaleService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final InventoryService inventory;
    private final OrderService orderService;

    public AfterSaleService(JdbcTemplate jdbc, TransactionTemplate tx, Ids ids,
                            InventoryService inventory, OrderService orderService) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.ids = ids;
        this.inventory = inventory;
        this.orderService = orderService;
    }

    public Map<String, Object> apply(String orderNo, long orderItemId, int type, String reason, Long amount) {
        Map<String, Object> order = orderService.get(orderNo);
        int st = ((Number) order.get("order_status")).intValue();
        if (st < 10 || st == 90) throw new BizException("STATE", "订单「" + OrderService.statusText(st) + "」不支持申请售后");
        Map<String, Object> item = jdbc.queryForMap(
                "SELECT id, sku_id, real_amount, quantity FROM shop_center.t_order_item WHERE id=? AND order_no=?", orderItemId, orderNo);
        long realAmount = ((Number) item.get("real_amount")).longValue();
        long amt = amount == null ? realAmount : amount;
        if (amt <= 0 || amt > realAmount) throw new BizException("PARAM", "退款金额需在 0 ~ " + realAmount + " 分之间");
        String no = ids.afterSaleNo();
        tx.executeWithoutResult(s -> {
            jdbc.update("INSERT INTO shop_center.t_after_sale (id, after_sale_no, order_no, order_item_id, tenant_id, type, refund_status, return_status, status, reason, amount, quantity) " +
                            "VALUES (?,?,?,?,0,?,0,?,0,?,?,?)",
                    ids.nextId(), no, orderNo, orderItemId, type,
                    type == 2 ? 10 : 0,  // 退货退款：待寄回；仅退款：无需退货
                    reason, amt, ((Number) item.get("quantity")).intValue());
            jdbc.update("INSERT INTO shop_center.t_after_sale_log (id, after_sale_no, status_type, from_status, to_status, operator, remark) VALUES (?,?,1,0,0,'user',?)",
                    ids.nextId(), no, "申请售后：" + reason);
            orderService.setAfterSaleStatus(orderNo, 10);
        });
        return Map.of("afterSaleNo", no, "status", "待审核", "amount", amt);
    }

    /** 审核：通过 → 仅退款直接退款；退货退款 → 待寄回。 */
    public Map<String, Object> audit(String no, boolean pass) {
        Map<String, Object> as = get(no);
        int st = ((Number) as.get("status")).intValue();
        if (st != 0) throw new BizException("STATE", "售后单已审核（当前状态码 " + st + "）");
        if (!pass) {
            jdbc.update("UPDATE shop_center.t_after_sale SET status=40 WHERE after_sale_no=? AND status=0", no);
            asLog(no, 1, 0, 40, "auditor", "审核不通过：" + (as.get("reason") == null ? "" : as.get("reason")));
            // 售后关闭 → 订单售后状态复位 0（可重新申请），而非 20 售后完成
            orderService.setAfterSaleStatus((String) as.get("order_no"), 0);
            return Map.of("afterSaleNo", no, "status", "已关闭");
        }
        tx.executeWithoutResult(s -> {
            int n = jdbc.update("UPDATE shop_center.t_after_sale SET status=10, audit_time=? WHERE after_sale_no=? AND status=0",
                    Timestamp.valueOf(LocalDateTime.now()), no);
            if (n == 0) throw new BizException("STATE", "审核竞争失败，请重试");
            asLog(no, 1, 0, 10, "auditor", "审核通过");
            int type = ((Number) as.get("type")).intValue();
            if (type == 1) {
                // 仅退款：直接退款
                doRefund(no);
            }
            // type=2 退货退款：等用户寄回（return_status=10 待寄回）
        });
        return Map.of("afterSaleNo", no, "status", "审核通过", "next", ((Number) as.get("type")).intValue() == 1 ? "退款已执行" : "等待用户寄回");
    }

    /** 退货签收：建退货入库单（质检前不回补库存）。 */
    public Map<String, Object> receiveReturn(String no, String waybillNo) {
        Map<String, Object> as = get(no);
        int rs = ((Number) as.get("return_status")).intValue();
        if (rs != 10) throw new BizException("STATE", "当前退货状态不支持签收（return_status=" + rs + "）");
        String returnNo = ids.returnNo();
        tx.executeWithoutResult(s -> {
            int n = jdbc.update("UPDATE shop_center.t_after_sale SET return_status=30 WHERE after_sale_no=? AND return_status=10", no);
            if (n == 0) throw new BizException("STATE", "签收竞争失败，请重试");
            asLog(no, 3, 10, 30, "wms", "退货已签收，运单 " + waybillNo);
            jdbc.update("INSERT INTO shop_center.t_return_order (id, return_no, after_sale_no, waybill_no, warehouse_id, receive_status, inspect_status, qualified_qty, unqualified_qty, receive_time) " +
                            "VALUES (?,?,?,?,7103,10,0,0,0,?)",
                    ids.nextId(), returnNo, no, waybillNo, Timestamp.valueOf(LocalDateTime.now()));
        });
        return Map.of("afterSaleNo", no, "returnNo", returnNo, "returnStatus", "已签收，待质检");
    }

    /** 质检（CAS 0→10→20 防重复）：合格才回补可售库存，不合格入不良品。 */
    public Map<String, Object> inspect(String no, int qualifiedQty, int unqualifiedQty) {
        Map<String, Object> as = get(no);
        List<Map<String, Object>> ros = jdbc.queryForList(
                "SELECT return_no FROM shop_center.t_return_order WHERE after_sale_no=?", no);
        if (ros.isEmpty()) throw new BizException("STATE", "退货单不存在（先签收）");
        Map<String, Object> ro = ros.get(0);
        String returnNo = (String) ro.get("return_no");
        // t_return_order 不存 sku（明细级在售后单.order_item_id），从订单明细取 SKU 与质检数量
        Map<String, Object> item = jdbc.queryForMap(
                "SELECT oi.sku_id, oi.quantity FROM shop_center.t_order_item oi " +
                "JOIN shop_center.t_after_sale a ON a.order_item_id=oi.id WHERE a.after_sale_no=?", no);
        long skuId = ((Number) item.get("sku_id")).longValue();
        return tx.execute(s -> {
            // t_return_order.inspect_status CAS 0→10
            int n1 = jdbc.update("UPDATE shop_center.t_return_order SET inspect_status=10 WHERE after_sale_no=? AND inspect_status=0", no);
            if (n1 == 0) return Map.of("afterSaleNo", no, "result", "success", "message", "质检已处理（幂等返回）");
            asLog(no, 3, 30, 40, "qc", "质检中");
            int result = qualifiedQty > 0 && unqualifiedQty > 0 ? 10 : (unqualifiedQty > 0 ? 20 : 0);
            // CAS 10→20 完成质检
            jdbc.update("UPDATE shop_center.t_return_order SET inspect_status=20, inspect_result=?, qualified_qty=?, unqualified_qty=?, inspect_time=? " +
                    "WHERE after_sale_no=? AND inspect_status=10", result, qualifiedQty, unqualifiedQty,
                    Timestamp.valueOf(LocalDateTime.now()), no);
            asLog(no, 3, 40, 50, "qc", "质检完成：合格 " + qualifiedQty + " / 不合格 " + unqualifiedQty);
            // 合格品回补可售库存（退货中心仓 7103），不合格不回补
            if (qualifiedQty > 0) {
                inventory.restock(returnNo, skuId, 7103L, qualifiedQty);
                jdbc.update("UPDATE shop_center.t_after_sale SET return_status=60 WHERE after_sale_no=?", no);
                asLog(no, 3, 50, 60, "wms", "合格品入库回补库存（biz_no=" + returnNo + "）");
            } else {
                jdbc.update("UPDATE shop_center.t_after_sale SET return_status=50 WHERE after_sale_no=?", no);
            }
            // 退款（退货退款类型）
            int type = ((Number) as.get("type")).intValue();
            String refundMsg = "未退款";
            if (qualifiedQty > 0 && type == 2) {
                doRefund(no);
                refundMsg = "已退款";
            }
            jdbc.update("UPDATE shop_center.t_after_sale SET status=30, finish_time=? WHERE after_sale_no=?",
                    Timestamp.valueOf(LocalDateTime.now()), no);
            orderService.setAfterSaleStatus((String) as.get("order_no"), 20);
            return Map.of("afterSaleNo", no, "returnNo", returnNo, "restockedQty", qualifiedQty, "refund", refundMsg, "status", "已完成");
        });
    }

    /** 退款：t_refund 以 refund_no 幂等；渠道退款单号唯一。 */
    private void doRefund(String afterSaleNo) {
        Map<String, Object> as = get(afterSaleNo);
        String orderNo = (String) as.get("order_no");
        jdbc.update("UPDATE shop_center.t_after_sale SET refund_status=10 WHERE after_sale_no=?", afterSaleNo);
        String refundNo = ids.refundNo();
        try {
            // 支付单可多次退款：成功(10)与已部分退款(40)均可继续退
            Map<String, Object> pay = jdbc.queryForMap(
                    "SELECT payment_no, amount FROM shop_center.t_payment WHERE order_no=? AND status IN (10, 40) LIMIT 1", orderNo);
            long amount = ((Number) as.get("amount")).longValue();
            String channelRefundNo = "CR" + System.currentTimeMillis();
            jdbc.update("INSERT INTO shop_center.t_refund (id, refund_no, order_no, payment_no, tenant_id, amount, reason, status, channel_refund_no, refund_time) " +
                            "VALUES (?,?,?,?,0,?,?,?,?,?)",
                    ids.nextId(), refundNo, orderNo, pay.get("payment_no"), amount,
                    as.get("reason") == null ? "" : as.get("reason"), 20, channelRefundNo,
                    Timestamp.valueOf(LocalDateTime.now()));
            jdbc.update("UPDATE shop_center.t_after_sale SET refund_status=20 WHERE after_sale_no=?", afterSaleNo);
            // 支付单状态：累计退款额 >= 支付额 → 30 已退款；否则 → 40 部分退款
            long payAmount = ((Number) pay.get("amount")).longValue();
            long refunded = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(amount),0) FROM shop_center.t_refund WHERE order_no=? AND status=20", Long.class, orderNo);
            jdbc.update("UPDATE shop_center.t_payment SET status=? WHERE payment_no=? AND status IN (10, 40)",
                    refunded >= payAmount ? 30 : 40, pay.get("payment_no"));
            // 订单支付状态
            jdbc.update("UPDATE shop_center.t_order SET pay_status=? WHERE order_no=? AND pay_status=20", amount >= payAmount ? 30 : 40, orderNo);
            asLog(afterSaleNo, 2, 10, 20, "finance", "退款成功 refundNo=" + refundNo);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            // refund_no / channel_refund_no 唯一键兜底：重复退款幂等
            jdbc.update("UPDATE shop_center.t_after_sale SET refund_status=20 WHERE after_sale_no=?", afterSaleNo);
        }
    }

    private void asLog(String no, int statusType, int from, int to, String operator, String remark) {
        jdbc.update("INSERT INTO shop_center.t_after_sale_log (id, after_sale_no, status_type, from_status, to_status, operator, remark) VALUES (?,?,?,?,?,?,?)",
                ids.nextId(), no, statusType, from, to, operator, remark);
    }

    private Map<String, Object> get(String no) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM shop_center.t_after_sale WHERE after_sale_no=?", no);
        if (rows.isEmpty()) throw new BizException("NOT_FOUND", "售后单不存在：" + no);
        return rows.get(0);
    }

    public List<Map<String, Object>> list(Integer status, int limit) {
        return jdbc.queryForList("SELECT a.*, o.pay_status FROM shop_center.t_after_sale a " +
                "LEFT JOIN shop_center.t_order o ON o.order_no=a.order_no " +
                (status != null ? "WHERE a.status=" + status + " " : "") +
                "ORDER BY a.id DESC LIMIT " + Math.max(1, Math.min(limit, 100)));
    }
}
