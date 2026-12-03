package com.gov.commerce.service;

import com.gov.commerce.common.Ids;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 支付域（链路二同步部分）：
 * 回调接口只做「落原始报文日志 + CAS 改支付单 + 写 Outbox」，不做履约/短信/WMS。
 * 幂等：callback_log 唯一键 (channel, channel_trade_no)；payment CAS WHERE status=0。
 */
@Service
public class PaymentService {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final OutboxService outbox;

    public PaymentService(JdbcTemplate jdbc, TransactionTemplate tx, Ids ids, OutboxService outbox) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.ids = ids;
        this.outbox = outbox;
    }

    /** 模拟渠道支付回调：创建/复用支付单 → 落回调日志 → CAS 置成功 → outbox(PAY_SUCCESS)。 */
    public Map<String, Object> pay(String orderNo, String channel) {
        List<Map<String, Object>> orders = jdbc.queryForList(
                "SELECT order_no, pay_status, order_status, pay_amount FROM shop_center.t_order WHERE order_no=?", orderNo);
        if (orders.isEmpty()) throw new com.gov.commerce.common.ApiResponse.BizException("NOT_FOUND", "订单不存在：" + orderNo);
        Map<String, Object> order = orders.get(0);
        int orderSt = ((Number) order.get("order_status")).intValue();
        if (orderSt == 90) return Map.of("orderNo", orderNo, "result", "fail", "reason", "订单已取消，无法支付");
        if (orderSt >= 10) return Map.of("orderNo", orderNo, "result", "success", "message", "订单已支付（幂等返回）");

        // 全局唯一雪花 ID，避免同毫秒多订单支付撞 channel_trade_no 唯一键
        String channelTradeNo = channel.toUpperCase() + ids.nextId();
        String rawBody = "{\"channel\":\"" + channel + "\",\"out_trade_no\":\"" + orderNo
                + "\",\"trade_no\":\"" + channelTradeNo + "\",\"amount\":" + order.get("pay_amount") + "}";

        return tx.execute(s -> {
            // 支付单不存在则创建（演示渠道）；存在则复用
            List<Map<String, Object>> exist = jdbc.queryForList(
                    "SELECT payment_no, status FROM shop_center.t_payment WHERE order_no=? AND status IN (0,10) LIMIT 1", orderNo);
            String paymentNo;
            if (exist.isEmpty()) {
                paymentNo = ids.paymentNo();
                jdbc.update("INSERT INTO shop_center.t_payment (id, payment_no, order_no, tenant_id, channel, channel_trade_no, amount, status) " +
                        "VALUES (?,?,?,?,?,?,?,0)", ids.nextId(), paymentNo, orderNo, 0, channel, null, order.get("pay_amount"));
            } else {
                paymentNo = (String) exist.get(0).get("payment_no");
            }
            // 1) 原始报文先落库（唯一键防重复落日志）
            try {
                jdbc.update("INSERT INTO shop_center.t_payment_callback_log (id, channel, channel_trade_no, raw_body, process_status) VALUES (?,?,?,?,0)",
                        ids.nextId(), channel, channelTradeNo, rawBody);
            } catch (org.springframework.dao.DuplicateKeyException e) {
                return Map.of("orderNo", orderNo, "result", "success", "message", "重复回调，幂等返回 success");
            }
            // 2) CAS 改支付单：重复回调影响行数=0 → 幂等返回
            int n = jdbc.update(
                    "UPDATE shop_center.t_payment SET status=10, channel_trade_no=?, pay_time=?, callback_time=? WHERE payment_no=? AND status=0",
                    channelTradeNo, Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()), paymentNo);
            if (n == 0) {
                return Map.of("orderNo", orderNo, "result", "success", "message", "支付单已处理（幂等返回 success）");
            }
            // 3) 事务内写 Outbox，异步驱动下游（订单/库存/OMS）
            outbox.publish("PAY_SUCCESS", orderNo, rawBody);
            return Map.of("orderNo", orderNo, "paymentNo", paymentNo, "result", "success", "message", "支付成功，履约流程异步执行中");
        });
    }

    /** 模拟渠道支付失败回调：原始报文先落库 → CAS 关闭支付单（20失败）；订单保留待支付，可重试或超时取消。 */
    public Map<String, Object> payFail(String orderNo, String channel, String reason) {
        List<Map<String, Object>> orders = jdbc.queryForList(
                "SELECT order_no, order_status, pay_status FROM shop_center.t_order WHERE order_no=?", orderNo);
        if (orders.isEmpty()) throw new com.gov.commerce.common.ApiResponse.BizException("NOT_FOUND", "订单不存在：" + orderNo);
        Map<String, Object> order = orders.get(0);
        int st = ((Number) order.get("order_status")).intValue();
        if (st >= 10 || st == 90) throw new com.gov.commerce.common.ApiResponse.BizException("STATE", "仅待支付订单可记录支付失败");
        // 支付失败流水号同样用雪花 ID 保证唯一
        String channelTradeNo = channel.toUpperCase() + "F" + ids.nextId();
        String rawBody = "{\"channel\":\"" + channel + "\",\"out_trade_no\":\"" + orderNo
                + "\",\"trade_no\":\"" + channelTradeNo + "\",\"result\":\"FAIL\",\"reason\":\"" + reason + "\"}";
        return tx.execute(s -> {
            // 原始报文先落库（唯一键 (channel, channel_trade_no) 防重复）
            jdbc.update("INSERT INTO shop_center.t_payment_callback_log (id, channel, channel_trade_no, raw_body, process_status) VALUES (?,?,?,?,10)",
                    ids.nextId(), channel, channelTradeNo, rawBody);
            List<Map<String, Object>> exist = jdbc.queryForList(
                    "SELECT payment_no FROM shop_center.t_payment WHERE order_no=? AND status=0", orderNo);
            String paymentNo;
            if (exist.isEmpty()) {
                paymentNo = ids.paymentNo();
                jdbc.update("INSERT INTO shop_center.t_payment (id, payment_no, order_no, tenant_id, channel, channel_trade_no, amount, status, callback_time) " +
                                "VALUES (?,?,?,?,?,?,?,20,?)",
                        ids.nextId(), paymentNo, orderNo, 0, channel, channelTradeNo,
                        jdbc.queryForObject("SELECT pay_amount FROM shop_center.t_order WHERE order_no=?", Long.class, orderNo),
                        Timestamp.valueOf(LocalDateTime.now()));
            } else {
                paymentNo = (String) exist.get(0).get("payment_no");
                jdbc.update("UPDATE shop_center.t_payment SET status=20, channel_trade_no=?, callback_time=? WHERE payment_no=? AND status=0",
                        channelTradeNo, Timestamp.valueOf(LocalDateTime.now()), paymentNo);
            }
            return Map.of("orderNo", orderNo, "paymentNo", paymentNo, "result", "fail", "reason", reason,
                    "message", "支付失败已记录，订单仍待支付，可重试支付或等待超时取消");
        });
    }
}
