package com.gov.test.order;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 订单状态机：唯一真相源。
 * <p>
 * 所有订单状态变更必须经由 {@link #transition} 校验前置状态后原子更新，
 * 延迟到达的回调不能把已推进的订单拉回（WHERE 条件带当前状态做乐观锁），
 * 每次成功转移写入 ec_order_state_log。
 */
@Component
public class OrderStateMachine {

    /** 合法状态转移表 */
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "pending_payment", Set.of("paid", "cancelled"),          // 待支付 -> 已支付/取消
            "pending", Set.of("paid", "cancelled"),                  // 兼容历史数据
            "paid", Set.of("shipped", "cancelled", "refunding"),     // 已支付 -> 发货/取消/退款中
            "refunding", Set.of("cancelled", "paid"),                // 退款中 -> 取消/退回已支付
            "shipped", Set.of("completed", "refunding"),             // 已发货 -> 完成/退款中
            "completed", Set.of(),
            "cancelled", Set.of()
    );

    private final JdbcTemplate jdbc;

    public OrderStateMachine(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 校验并原子转移状态，非法转移或并发冲突返回 false */
    public boolean transition(String orderNo, String to, String operator, String remark) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT status FROM ec_order WHERE order_no=?", orderNo);
        if (rows.isEmpty()) return false;
        String from = String.valueOf(rows.get(0).get("status"));
        if (!canTransition(from, to)) return false;
        // 乐观锁：只允许从 from 转移到 to，并发下状态已被他人变更则失败
        int n = jdbc.update("UPDATE ec_order SET status=? WHERE order_no=? AND status=?", to, orderNo, from);
        if (n == 0) return false;
        jdbc.update("INSERT INTO ec_order_state_log(order_no,from_status,to_status,operator,remark) VALUES(?,?,?,?,?)",
                orderNo, from, to, operator, remark);
        return true;
    }

    public boolean canTransition(String from, String to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    /** 当前状态（订单不存在返回 null） */
    public String currentStatus(String orderNo) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT status FROM ec_order WHERE order_no=?", orderNo);
        return rows.isEmpty() ? null : String.valueOf(rows.get(0).get("status"));
    }
}
