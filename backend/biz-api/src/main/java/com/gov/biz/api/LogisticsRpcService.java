package com.gov.biz.api;

import com.gov.biz.api.dto.CarrierDTO;
import com.gov.biz.api.dto.PickupNoticeCreateDTO;
import com.gov.biz.api.dto.PickupNoticeDTO;
import com.gov.biz.api.dto.ShipmentDTO;
import com.gov.biz.api.dto.TrackingDTO;

import java.util.List;

/**
 * 物流服务对外 RPC 契约，提供方为 logistics-api。
 * <p>
 * 覆盖「发货 / 取货通知 / 运单履约 / 轨迹」全链路，供商户侧与电商侧调用。
 */
public interface LogisticsRpcService {

    String VERSION = "1.0.0";

    /** 启用中的承运商列表 */
    List<CarrierDTO> listCarriers();

    /** 商户通知物流上门取货 */
    PickupNoticeDTO createPickupNotice(PickupNoticeCreateDTO dto);

    /** 取货通知列表，status 为空表示全部 */
    List<PickupNoticeDTO> listPickupNotices(String status);

    /** 物流侧受理取货通知 */
    PickupNoticeDTO acceptPickupNotice(Long id);

    /** 物流侧上门取货并生成运单 */
    ShipmentDTO pickupByNotice(Long noticeId);

    /** 运单列表，status/merchantId 均可为空 */
    List<ShipmentDTO> listShipments(String status, Long merchantId);

    /** 按完整单号查询运单，可叠加状态和商户条件。 */
    List<ShipmentDTO> searchShipments(String status, Long merchantId, String orderNo, String trackingNo, String shipmentNo);

    /** 对账台账按主键倒序分页，首次传 null，翻页传上页末条主键。 */
    List<ShipmentDTO> listShipmentsBefore(Long beforeId);

    /** 运单详情 */
    ShipmentDTO findShipment(Long id);

    /** 运单轨迹，按时间倒序 */
    List<TrackingDTO> listTracking(Long shipmentId);

    /** 更新快件当前位置 */
    ShipmentDTO updateLocation(Long id, String location, String currentNode);

    /** 更新预计送达时间，格式 yyyy-MM-dd HH:mm(:ss) */
    ShipmentDTO updateEta(Long id, String estimatedDelivery);

    /** 推进物流节点：picked_up -> in_transit -> out_for_delivery -> delivered */
    ShipmentDTO advanceNode(Long id);

    /** 异常上报 */
    ShipmentDTO reportException(Long id, String reason);
}
