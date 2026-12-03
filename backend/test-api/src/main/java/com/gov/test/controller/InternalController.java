package com.gov.test.controller;

import com.gov.test.mapper.ecommerce.InternalMapper;
import com.gov.test.common.ApiResponse;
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

    private final InternalMapper mapper;

    public InternalController(InternalMapper mapper) {
        this.mapper = mapper;
    }

    /** 回写物流信息并把订单置为已发货 */
    @PostMapping("/orders/logistics")
    public Map<String, Object> logistics(@RequestBody Map<String, Object> body) {
        String orderNo = str(body.get("orderNo"));
        String shipmentNo = str(body.get("shipmentNo"));
        String trackingNo = str(body.get("trackingNo"));
        List<Map<String, Object>> rows = mapper.selectOrderLogistics(orderNo);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        mapper.updateOrderShipmentNo(shipmentNo, trackingNo, Timestamp.valueOf(LocalDateTime.now()), orderNo);
        return ApiResponse.ok("订单已标记发货");
    }

    /** 用户确认收货 → 订单完成 */
    @PostMapping("/orders/confirm")
    public Map<String, Object> confirm(@RequestBody Map<String, Object> body) {
        String orderNo = str(body.get("orderNo"));
        List<Map<String, Object>> rows = mapper.selectOrderConfirm(orderNo);
        if (rows.isEmpty()) return ApiResponse.fail("订单不存在");
        mapper.updateOrderStatus(Timestamp.valueOf(LocalDateTime.now()), orderNo);
        return ApiResponse.ok("订单已完成");
    }

    /** 商户侧同步订单台账 */
    @GetMapping("/orders")
    public Map<String, Object> orders(@RequestParam(required = false) String status) {
        return ApiResponse.ok(mapper.listOrders(status));
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
}
