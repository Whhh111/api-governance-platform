package com.gov.logistics.client;

import com.gov.biz.api.EcommerceRpcService;
import com.gov.biz.api.dto.EcOrderDTO;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电商域调用门面。
 * <p>
 * 服务间调用已由 HTTP + DiscoveryClient 切换为 Dubbo RPC（{@link EcommerceRpcService}），
 * 对外仍保留原有方法签名，避免 Controller 层改动；返回值继续以数据库列名的 Map 暴露，
 * 保证前端接口契约不变。
 */
@Component
public class EcommerceClient {

    @DubboReference(version = EcommerceRpcService.VERSION, check = false)
    private EcommerceRpcService ecommerceRpcService;

    private final DiscoveryClient discoveryClient;
    private final String serviceName;

    public EcommerceClient(DiscoveryClient discoveryClient,
                           @Value("${app.ecommerce.service-name}") String serviceName) {
        this.discoveryClient = discoveryClient;
        this.serviceName = serviceName;
    }

    public List<String> discoveredServices() {
        return discoveryClient.getServices();
    }

    /** 通过 Dubbo 查询订单，返回与 ec_order 列名一致的 Map */
    public Map<String, Object> findOrder(String orderNo) {
        EcOrderDTO d = ecommerceRpcService.findOrder(orderNo);
        return d == null ? null : toMap(d);
    }

    /** 回写运单号/物流单号并置为已发货 */
    public void updateOrderLogistics(String orderNo, String shipmentNo, String trackingNo) {
        if (!ecommerceRpcService.updateOrderLogistics(orderNo, shipmentNo, trackingNo)) {
            throw new IllegalStateException("订单不存在：" + orderNo);
        }
    }

    /** 用户确认收货 → 电商订单置为已完成 */
    public void confirmOrder(String orderNo) {
        if (!ecommerceRpcService.confirmOrder(orderNo)) {
            throw new IllegalStateException("订单不存在：" + orderNo);
        }
    }

    public Map<String, Object> discoveryInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("services", discoveredServices());
        Map<String, Object> target = new LinkedHashMap<>();
        List<ServiceInstance> instances = discoveryClient.getInstances(serviceName);
        target.put("serviceName", serviceName);
        target.put("instanceCount", instances.size());
        target.put("instances", instances.stream().map(i -> i.getHost() + ":" + i.getPort()).toList());
        info.put("ecommerce", target);
        return info;
    }

    private static Map<String, Object> toMap(EcOrderDTO d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", d.getId());
        m.put("order_no", d.getOrderNo());
        m.put("user_id", d.getUserId());
        m.put("buyer_name", d.getBuyerName());
        m.put("total_amount", d.getTotalAmount());
        m.put("pay_amount", d.getPayAmount());
        m.put("status", d.getStatus());
        m.put("receiver", d.getReceiver());
        m.put("address", d.getAddress());
        m.put("pay_method", d.getPayMethod());
        m.put("shipment_no", d.getShipmentNo());
        m.put("tracking_no", d.getTrackingNo());
        m.put("created_at", d.getCreatedAt());
        m.put("shipped_at", d.getShippedAt());
        m.put("confirmed_at", d.getConfirmedAt());
        return m;
    }
}
