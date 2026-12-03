package com.gov.logistics.mapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LogisticsRpcServiceMapper {
    Integer countPickupNotice(@Param("orderNo") Object orderNo);

    int insertPickupNotice(
            @Param("noticeNo") String noticeNo,
            @Param("orderNo") Object orderNo,
            @Param("merchantId") Object merchantId,
            @Param("carrierCode") Object carrierCode,
            @Param("warehouseName") Object warehouseName,
            @Param("pickupAddress") Object pickupAddress,
            @Param("contactName") Object contactName,
            @Param("contactPhone") Object contactPhone,
            @Param("expectPickupAt") Timestamp expectPickupAt,
            @Param("remark") Object remark);

    List<Map<String, Object>> listPickupNotices(@Param("status") String status);

    int updatePickupNoticeStatus(@Param("acceptedAt") Timestamp acceptedAt, @Param("id") Long id);

    List<Map<String, Object>> selectCarrierPickupByNotice();

    List<Map<String, Object>> selectCarrierPickupByNotice2(@Param("code") String code);

    List<Map<String, Object>> listShipments(
            @Param("status") String status,
            @Param("merchantId") Long merchantId,
            @Param("orderNo") String orderNo,
            @Param("trackingNo") String trackingNo,
            @Param("shipmentNo") String shipmentNo);

    List<Map<String, Object>> selectShipmentsBefore();

    List<Map<String, Object>> selectShipmentsBefore2(@Param("beforeId") Long beforeId);

    List<Map<String, Object>> selectTracking(@Param("shipmentId") Long shipmentId);

    int updateShipmentCurrentLocation(@Param("location") String location, @Param("node") String node, @Param("id") Long id);

    int updateShipmentEstimatedDelivery(@Param("eta") Timestamp eta, @Param("id") Long id);

    int updateShipmentStatus(
            @Param("next") String next,
            @Param("desc") String desc,
            @Param("loc") String loc,
            @Param("deliveredAt") Timestamp deliveredAt,
            @Param("id") Long id,
            @Param("status") String status);

    int updateShipmentStatus2(
            @Param("reason") String reason,
            @Param("currentNode") String currentNode,
            @Param("id") Long id);

    Boolean hasShipment(@Param("orderNo") String orderNo);

    int updatePickupNoticeStatus2(@Param("noticeId") Long noticeId);

    int insertShipment(
            @Param("shipmentNo") String shipmentNo,
            @Param("orderNo") String orderNo,
            @Param("userId") Long userId,
            @Param("merchantId") Long merchantId,
            @Param("carrierCode") String carrierCode,
            @Param("carrierName") String carrierName,
            @Param("trackingNo") String trackingNo,
            @Param("noticeId") Long noticeId,
            @Param("receiver") Object receiver,
            @Param("receiverPhone") Object receiverPhone,
            @Param("address") Object address,
            @Param("currentLocation") String currentLocation,
            @Param("estimatedDelivery") Timestamp estimatedDelivery,
            @Param("weightKg") BigDecimal weightKg,
            @Param("freight") Object freight,
            @Param("shippedAt") Timestamp shippedAt);

    Long lastInsertedId();

    int insertTracking(
            @Param("shipmentId") Long shipmentId,
            @Param("trackingNo") String trackingNo,
            @Param("nodeTime") Timestamp nodeTime,
            @Param("location") String location,
            @Param("action") String action,
            @Param("desc") String desc,
            @Param("operator") String operator);

    List<Map<String, Object>> selectPickupNoticeNotice(@Param("id") Long id);

    List<Map<String, Object>> selectPickupNoticeNoticeByNo(@Param("noticeNo") String noticeNo);

    List<Map<String, Object>> selectShipment(@Param("id") Long id);

    List<Map<String, Object>> selectShipmentByNo(@Param("shipmentNo") String shipmentNo);
}
