package com.gov.test.controller;

import com.gov.test.common.ApiResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 供物流/商户服务通过 Nacos 服务发现调用的内部接口。
 */
@RestController
@RequestMapping("/ec/internal")
public class InternalController {

    private final JdbcTemplate jdbc;

    public InternalController(@Qualifier("ecommerceJdbc") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 回写物流信息并把订单置为已发货 */
    @PostMapping("/orders/logistics")
    public Map<String, Object> logistics(@RequestBody Map<String, Object> body) {
        String orderNo = str(body.get("orderNo"));
        String shipmentNo = str(body.get("shipmentNo"));
        String trackingNo = str(body.get("trackingNo"));
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,status FROM ec_order WHERE order_no=?", orderNo);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        jdbc.update("UPDATE ec_order SET shipment_no=?, tracking_no=?, status='shipped', shipped_at=? WHERE order_no=?",
                shipmentNo, trackingNo, Timestamp.valueOf(LocalDateTime.now()), orderNo);
        return ApiResponse.ok("订单已标记发货");
    }

    /** 用户确认收货 → 订单完成 */
    @PostMapping("/orders/confirm")
    public Map<String, Object> confirm(@RequestBody Map<String, Object> body) {
        String orderNo = str(body.get("orderNo"));
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,status FROM ec_order WHERE order_no=?", orderNo);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        jdbc.update("UPDATE ec_order SET status='completed', confirmed_at=? WHERE order_no=?",
                Timestamp.valueOf(LocalDateTime.now()), orderNo);
        return ApiResponse.ok("订单已完成");
    }

    /** 商户侧同步订单台账 */
    @GetMapping("/orders")
    public Map<String, Object> orders(@RequestParam(required = false) String status) {
        String sql = "SELECT o.id,o.order_no,o.user_id,u.nickname AS buyer_name,o.total_amount,o.pay_amount,o.status," +
                "o.receiver,o.address,o.created_at,o.pay_method FROM ec_order o LEFT JOIN ec_user u ON o.user_id=u.id WHERE 1=1 ";
        if (status != null && !status.isBlank()) sql += "AND o.status=? ";
        sql += "ORDER BY o.created_at DESC LIMIT 200";
        return ApiResponse.ok(status == null || status.isBlank()
                ? jdbc.queryForList(sql) : jdbc.queryForList(sql, status));
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
}
