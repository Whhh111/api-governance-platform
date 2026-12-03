package com.gov.commerce.service;

import com.gov.commerce.mapper.PaymentServiceMapper;
import com.gov.commerce.common.Ids;
import com.gov.commerce.common.ApiResponse.BizException;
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

    private final PaymentServiceMapper mapper;
    private final TransactionTemplate tx;
    private final Ids ids;
    private final OutboxService outbox;
    private final OrderService orderService;

    public PaymentService(PaymentServiceMapper mapper, TransactionTemplate tx, Ids ids, OutboxService outbox,
                          OrderService orderService) {
        this.mapper = mapper;
        this.tx = tx;
        this.ids = ids;
        this.outbox = outbox;
        this.orderService = orderService;
    }

    /** 模拟渠道支付回调：创建/复用支付单 → 落回调日志 → CAS 置成功 → outbox(PAY_SUCCESS)。 */
    public Map<String, Object> pay(String orderNo, String channel) {
        return tx.execute(s -> {
            Map<String, Object> order = orderService.lockForPayment(orderNo);
            int orderStatus = ((Number) order.get("order_status")).intValue();
            int payStatus = ((Number) order.get("pay_status")).intValue();
            if (orderStatus == 90) return Map.of("orderNo", orderNo, "result", "fail", "reason", "订单已取消，无法支付");
            if (orderStatus >= 10 || payStatus >= 20 || orderService.hasSuccessfulPayment(orderNo)) {
                return Map.of("orderNo", orderNo, "result", "success", "message", "订单已支付（幂等返回）");
            }
            if (orderService.paymentExpired(order)) {
                String reason = "订单已超时关闭，请重新下单";
                orderService.cancel(orderNo, reason, "pay-timeout");
                return Map.of("orderNo", orderNo, "result", "fail", "reason", reason);
            }
            String channelTradeNo = channel.toUpperCase() + ids.nextId();
            String rawBody = "{\"channel\":\"" + channel + "\",\"out_trade_no\":\"" + orderNo
                    + "\",\"trade_no\":\"" + channelTradeNo + "\",\"amount\":" + order.get("pay_amount") + "}";

            // 支付单不存在则创建（演示渠道）；存在则复用
            List<Map<String, Object>> exist = mapper.selectExist(orderNo);
            String paymentNo;
            if (exist.isEmpty()) {
                paymentNo = ids.paymentNo();
                mapper.insertPayment(ids.nextId(), paymentNo, orderNo, 0, channel, null, order.get("pay_amount"));
            } else {
                paymentNo = (String) exist.get(0).get("payment_no");
            }
            // 1) 原始报文先落库（唯一键防重复落日志）
            try {
                mapper.insertPaymentCallbackLog(ids.nextId(), channel, channelTradeNo, rawBody);
            } catch (org.springframework.dao.DuplicateKeyException e) {
                return Map.of("orderNo", orderNo, "result", "success", "message", "重复回调，幂等返回 success");
            }
            // 2) CAS 改支付单：重复回调影响行数=0 → 幂等返回
            int n = mapper.updatePaymentStatus(channelTradeNo, Timestamp.valueOf(LocalDateTime.now()), Timestamp.valueOf(LocalDateTime.now()), paymentNo);
            if (n == 0) {
                return Map.of("orderNo", orderNo, "result", "success", "message", "支付单已处理（幂等返回 success）");
            }
            // 3) 事务内写 Outbox，异步驱动下游（订单/库存/OMS）
            orderService.setPayStatus(orderNo, payStatus, 20, "payment");
            outbox.publish("PAY_SUCCESS", orderNo, rawBody);
            return Map.of("orderNo", orderNo, "paymentNo", paymentNo, "result", "success", "message", "支付成功，履约流程异步执行中");
        });
    }

    /** 模拟渠道支付失败回调：原始报文先落库 → CAS 关闭支付单（20失败）；订单保留待支付，可重试或超时取消。 */
    public Map<String, Object> payFail(String orderNo, String channel, String reason) {
        // 支付失败流水号同样用雪花 ID 保证唯一
        String channelTradeNo = channel.toUpperCase() + "F" + ids.nextId();
        String rawBody = "{\"channel\":\"" + channel + "\",\"out_trade_no\":\"" + orderNo
                + "\",\"trade_no\":\"" + channelTradeNo + "\",\"result\":\"FAIL\",\"reason\":\"" + reason + "\"}";
        return tx.execute(s -> {
            Map<String, Object> order = orderService.lockForPayment(orderNo);
            int status = ((Number) order.get("order_status")).intValue();
            int payStatus = ((Number) order.get("pay_status")).intValue();
            if (status != 0 || payStatus >= 20 || orderService.hasSuccessfulPayment(orderNo)) {
                throw new BizException("STATE", "仅待支付且尚未收款的订单可记录支付失败");
            }
            // 原始报文先落库（唯一键 (channel, channel_trade_no) 防重复）
            mapper.insertPaymentCallbackLog2(ids.nextId(), channel, channelTradeNo, rawBody);
            List<Map<String, Object>> exist = mapper.selectExist2(orderNo);
            String paymentNo;
            if (exist.isEmpty()) {
                paymentNo = ids.paymentNo();
                mapper.insertPayment2(ids.nextId(), paymentNo, orderNo, 0, channel, channelTradeNo, order.get("pay_amount"), Timestamp.valueOf(LocalDateTime.now()));
            } else {
                paymentNo = (String) exist.get(0).get("payment_no");
                mapper.updatePaymentStatus2(channelTradeNo, Timestamp.valueOf(LocalDateTime.now()), paymentNo);
            }
            return Map.of("orderNo", orderNo, "paymentNo", paymentNo, "result", "fail", "reason", reason,
                    "message", "支付失败已记录，订单仍待支付，可重试支付或等待超时取消");
        });
    }
}
