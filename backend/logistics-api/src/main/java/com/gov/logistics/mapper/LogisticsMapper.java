package com.gov.logistics.mapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LogisticsMapper {
    List<Map<String, Object>> selectCarriers();

    Long countShipment();

    Long countShipment2();

    Long countShipment3();

    Long countShipment4();

    Long countPickupNotice();

    List<Map<String, Object>> selectShipmentStats();

    List<Map<String, Object>> selectShipmentStats2();

    List<Map<String, Object>> selectCarrierShip();

    List<Map<String, Object>> selectCarrierShip2(@Param("carrierCode") String carrierCode);

    Boolean hasShipment(@Param("orderNo") String orderNo);

    int updatePickupNoticeStatus(@Param("id") Object id);

    int insertShipment(
            @Param("shipmentNo") String shipmentNo,
            @Param("orderNo") String orderNo,
            @Param("userId") Long userId,
            @Param("merchantId") Object merchantId,
            @Param("carrierCode") String carrierCode,
            @Param("carrierName") String carrierName,
            @Param("trackingNo") Object trackingNo,
            @Param("noticeId") Object noticeId,
            @Param("receiver") Object receiver,
            @Param("receiverPhone") Object receiverPhone,
            @Param("address") Object address,
            @Param("currentLocation") String currentLocation,
            @Param("estimatedDelivery") Timestamp estimatedDelivery,
            @Param("weightKg") BigDecimal weightKg,
            @Param("freight") Object freight,
            @Param("shippedAt") Timestamp shippedAt);

    Long lastInsertedId();

    List<Map<String, Object>> listMyShipments(@Param("userId") Long userId, @Param("status") String status);

    List<Map<String, Object>> selectShipment(@Param("id") Long id, @Param("userId") Long userId);

    List<Map<String, Object>> selectShipmentByOrder(@Param("orderNo") String orderNo, @Param("userId") Long userId);

    List<Map<String, Object>> selectShipmentTracking(@Param("trackingNo") String trackingNo, @Param("userId") Long userId);

    List<Map<String, Object>> selectShipmentConfirmReceipt(@Param("id") Long id, @Param("userId") Long userId);

    int updateShipmentStatus(
            @Param("who") String who,
            @Param("signedAt") Timestamp signedAt,
            @Param("id") Long id,
            @Param("userId") Long userId);

    String selectShipmentConfirmReceipt2(@Param("id") Long id, @Param("userId") Long userId);

    List<Map<String, Object>> listPickupNotices(@Param("status") String status);

    Integer countPickupNotice2(@Param("orderNo") String orderNo);

    int insertPickupNotice(
            @Param("noticeNo") String noticeNo,
            @Param("orderNo") String orderNo,
            @Param("merchantId") Long merchantId,
            @Param("carrierCode") String carrierCode,
            @Param("warehouseName") String warehouseName,
            @Param("pickupAddress") String pickupAddress,
            @Param("contactName") String contactName,
            @Param("contactPhone") String contactPhone,
            @Param("expectPickupAt") Timestamp expectPickupAt,
            @Param("remark") String remark);

    List<Map<String, Object>> selectPickupNoticeAcceptNotice(@Param("id") Long id);

    int updatePickupNoticeStatus2(@Param("acceptedAt") Timestamp acceptedAt, @Param("id") Long id);

    List<Map<String, Object>> selectPickupNoticePickup(@Param("id") Long id);

    List<Map<String, Object>> selectCarrierPickup();

    List<Map<String, Object>> selectCarrierPickup2(@Param("code") String code);

    List<Map<String, Object>> listShipments(@Param("status") String status, @Param("merchantId") Long merchantId);

    List<Map<String, Object>> selectShipmentUpdateLocation(@Param("id") Long id);

    int updateShipmentCurrentLocation(
            @Param("location") String location,
            @Param("currentNode") Object currentNode,
            @Param("id") Long id);

    List<Map<String, Object>> selectShipmentUpdateEta(@Param("id") Long id);

    int updateShipmentEstimatedDelivery(@Param("eta") Timestamp eta, @Param("id") Long id);

    List<Map<String, Object>> selectShipmentAdvance(@Param("id") Long id);

    int updateShipmentStatus2(
            @Param("nextStatus") String nextStatus,
            @Param("currentNode") Object currentNode,
            @Param("currentLocation") Object currentLocation,
            @Param("deliveredAt") Timestamp deliveredAt,
            @Param("id") Long id,
            @Param("status") String status);

    List<Map<String, Object>> selectShipmentReportException(@Param("id") Long id);

    int updateShipmentStatus3(
            @Param("reason") String reason,
            @Param("currentNode") String currentNode,
            @Param("id") Long id);

    List<Map<String, Object>> selectShipmentOpsShipment(@Param("id") Long id);

    List<Map<String, Object>> selectTrackingFullShipment(@Param("id") Object id);

    int insertTracking(
            @Param("shipmentId") Long shipmentId,
            @Param("trackingNo") String trackingNo,
            @Param("nodeTime") Timestamp nodeTime,
            @Param("location") String location,
            @Param("action") String action,
            @Param("desc") String desc,
            @Param("operator") String operator);
}
