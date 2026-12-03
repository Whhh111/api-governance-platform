package com.gov.test.mapper.ecommerce;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface EcommerceRpcServiceMapper {
    List<Map<String, Object>> selectOrder(@Param("orderNo") String orderNo);

    List<Map<String, Object>> listOrders(@Param("status") String status);

    List<Map<String, Object>> selectOrdersBefore();

    List<Map<String, Object>> selectOrdersBefore2(@Param("beforeId") Long beforeId);

    List<Map<String, Object>> selectCur(@Param("orderNo") String orderNo);

    int updateOrderShipmentNo(
            @Param("shipmentNo") String shipmentNo,
            @Param("trackingNo") String trackingNo,
            @Param("shippedAt") Timestamp shippedAt,
            @Param("orderNo") String orderNo);

    List<Map<String, Object>> selectCur2(@Param("orderNo") String orderNo);

    int updateOrderStatus(@Param("confirmedAt") Timestamp confirmedAt, @Param("orderNo") String orderNo);

    int insertOrderStateLog(
            @Param("orderNo") String orderNo,
            @Param("from") String from,
            @Param("to") String to,
            @Param("operator") String operator,
            @Param("remark") String remark);
}
