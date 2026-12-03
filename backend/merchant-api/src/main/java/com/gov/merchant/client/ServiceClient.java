package com.gov.merchant.client;

import com.gov.biz.api.EcommerceRpcService;
import com.gov.biz.api.LogisticsRpcService;
import com.gov.biz.api.dto.CarrierDTO;
import com.gov.biz.api.dto.EcOrderDTO;
import com.gov.biz.api.dto.PickupNoticeCreateDTO;
import com.gov.biz.api.dto.PickupNoticeDTO;
import com.gov.biz.api.dto.ShipmentDTO;
import com.gov.biz.api.dto.TrackingDTO;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商户侧跨域调用门面。
 * <p>
 * 由 Dubbo RPC 调用电商域（{@link EcommerceRpcService}）与物流域（{@link LogisticsRpcService}），
 * 不再走 HTTP。DiscoveryClient 仅用于在后台展示注册中心里的实例情况。
 */
@Component
public class ServiceClient {

    @DubboReference(version = EcommerceRpcService.VERSION, check = false)
    private EcommerceRpcService ecommerceRpcService;

    @DubboReference(version = LogisticsRpcService.VERSION, check = false)
    private LogisticsRpcService logisticsRpcService;

    private final DiscoveryClient discoveryClient;
    private final String ecommerceService;
    private final String logisticsService;

    public ServiceClient(DiscoveryClient discoveryClient,
                         @Value("${app.ecommerce.service-name}") String ecommerceService,
                         @Value("${app.logistics.service-name}") String logisticsService) {
        this.discoveryClient = discoveryClient;
        this.ecommerceService = ecommerceService;
        this.logisticsService = logisticsService;
    }

    // ---------- 电商域 ----------

    /** 拉取电商订单台账用于本地同步 */
    public List<EcOrderDTO> ecommerceOrders() {
        return ecommerceRpcService.listOrders(null);
    }

    // ---------- 物流域 ----------

    public List<CarrierDTO> carriers() {
        return logisticsRpcService.listCarriers();
    }

    public PickupNoticeDTO createPickupNotice(PickupNoticeCreateDTO dto) {
        return logisticsRpcService.createPickupNotice(dto);
    }

    public List<PickupNoticeDTO> pickupNotices(String status) {
        return logisticsRpcService.listPickupNotices(status);
    }

    public PickupNoticeDTO acceptNotice(Long id) {
        return logisticsRpcService.acceptPickupNotice(id);
    }

    public ShipmentDTO pickupByNotice(Long noticeId) {
        return logisticsRpcService.pickupByNotice(noticeId);
    }

    public List<ShipmentDTO> shipments(String status, String orderNo, String trackingNo, String shipmentNo) {
        if (orderNo.isEmpty() && trackingNo.isEmpty() && shipmentNo.isEmpty()) {
            return logisticsRpcService.listShipments(status, null);
        }
        return logisticsRpcService.searchShipments(status, null, orderNo, trackingNo, shipmentNo);
    }

    public ShipmentDTO shipment(Long id) {
        return logisticsRpcService.findShipment(id);
    }

    public List<TrackingDTO> tracking(Long shipmentId) {
        return logisticsRpcService.listTracking(shipmentId);
    }

    public ShipmentDTO updateLocation(Long id, String location, String currentNode) {
        return logisticsRpcService.updateLocation(id, location, currentNode);
    }

    public ShipmentDTO updateEta(Long id, String estimatedDelivery) {
        return logisticsRpcService.updateEta(id, estimatedDelivery);
    }

    public ShipmentDTO advance(Long id) {
        return logisticsRpcService.advanceNode(id);
    }

    public ShipmentDTO reportException(Long id, String reason) {
        return logisticsRpcService.reportException(id, reason);
    }

    // ---------- 注册中心信息（仅展示） ----------

    public Map<String, Object> discoveryInfo() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("services", discoveryClient.getServices());

        Map<String, Object> ec = new LinkedHashMap<>();
        ec.put("serviceName", ecommerceService);
        ec.put("instances", discoveryClient.getInstances(ecommerceService).stream()
                .map(i -> i.getHost() + ":" + i.getPort()).toList());
        info.put("ecommerce", ec);

        Map<String, Object> lg = new LinkedHashMap<>();
        lg.put("serviceName", logisticsService);
        lg.put("instances", discoveryClient.getInstances(logisticsService).stream()
                .map(i -> i.getHost() + ":" + i.getPort()).toList());
        info.put("logistics", lg);
        return info;
    }

    public String ecommerceService() { return ecommerceService; }

    public String logisticsService() { return logisticsService; }
}
