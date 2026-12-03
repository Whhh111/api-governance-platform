package com.gov.biz.api;

import com.gov.biz.api.dto.EcOrderDTO;

import java.util.List;

/**
 * 电商服务对外 RPC 契约，提供方为 test-api（电商服务）。
 * <p>
 * 物流服务、商户服务通过 Dubbo 调用本接口，不再依赖 HTTP + DiscoveryClient。
 */
public interface EcommerceRpcService {

    String VERSION = "1.0.0";

    /** 按订单号查询订单；不存在返回 null */
    EcOrderDTO findOrder(String orderNo);

    /** 订单台账（status 为空表示全部），用于商户侧同步 */
    List<EcOrderDTO> listOrders(String status);

    /** 对账台账按主键倒序分页，首次传 null，翻页传上页末条主键。 */
    List<EcOrderDTO> listOrdersBefore(Long beforeId);

    /** 回写运单号/物流单号，并把订单置为已发货 */
    boolean updateOrderLogistics(String orderNo, String shipmentNo, String trackingNo);

    /** 买家确认收货后，把订单置为已完成 */
    boolean confirmOrder(String orderNo);
}
