package com.gov.commerce.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface OrderServiceMapper {
    Map<String, Object> selectAddr(@Param("addressId") long addressId, @Param("userId") long userId);

    Map<String, Object> selectSku(@Param("skuId") long skuId);

    int insertOrder(
            @Param("id") long id,
            @Param("orderNo") String orderNo,
            @Param("userId") long userId,
            @Param("total") long total,
            @Param("receiverJson") String receiverJson);

    int insertOrderItem(
            @Param("id") long id,
            @Param("orderId") Object orderId,
            @Param("orderNo") String orderNo,
            @Param("tenantId") int tenantId,
            @Param("spuId") Object spuId,
            @Param("skuId") long skuId,
            @Param("skuSnapshot") Object skuSnapshot,
            @Param("price") long price,
            @Param("quantity") int quantity,
            @Param("realAmount") Object realAmount);

    int insertOrderOperateLog(
            @Param("id") long id,
            @Param("orderNo") String orderNo,
            @Param("action") String action,
            @Param("operatorType") int operatorType,
            @Param("userId") long userId,
            @Param("detailJson") String detailJson);

    Long selectOrderId(@Param("orderNo") String orderNo);

    Long selectSpu(@Param("skuId") long skuId);

    int updateOrderStatus(@Param("to") int to, @Param("orderNo") String orderNo, @Param("from") int from);

    int insertOrderStatusLog(
            @Param("id") long id,
            @Param("orderNo") String orderNo,
            @Param("from") int from,
            @Param("to") int to,
            @Param("operator") String operator,
            @Param("remark") Object remark);

    int updateOrderPayStatus(@Param("to") int to, @Param("orderNo") String orderNo, @Param("from") int from);

    int insertOrderStatusLog2(
            @Param("id") long id,
            @Param("orderNo") String orderNo,
            @Param("from") int from,
            @Param("to") int to,
            @Param("operator") String operator);

    int updateOrderShipStatus(
            @Param("to") int to,
            @Param("shipTime") Timestamp shipTime,
            @Param("orderNo") String orderNo,
            @Param("from") int from);

    int insertOrderStatusLog3(
            @Param("id") long id,
            @Param("orderNo") String orderNo,
            @Param("from") int from,
            @Param("to") int to,
            @Param("operator") String operator);

    List<Map<String, Object>> selectOrderGet(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectOrderGet2(
            @Param("payTimeoutMinutes") int payTimeoutMinutes,
            @Param("orderNo") String orderNo);

    Boolean hasPayment(@Param("orderNo") String orderNo);

    int updateOrderCancelTime(@Param("cancelTime") Timestamp cancelTime, @Param("orderNo") String orderNo);

    int updatePaymentStatus(@Param("orderNo") String orderNo);

    int insertOrderOperateLog2(
            @Param("id") long id,
            @Param("orderNo") String orderNo,
            @Param("action") String action,
            @Param("operatorType") int operatorType,
            @Param("operatorId") int operatorId,
            @Param("detailJson") String detailJson);

    int updateOrderFinishTime(@Param("finishTime") Timestamp finishTime, @Param("orderNo") String orderNo);

    int updateOrderAfterSaleStatus(@Param("to") int to, @Param("orderNo") String orderNo);

    List<Map<String, Object>> listOrders(
            @Param("userId") Long userId,
            @Param("orderNo") String orderNo,
            @Param("orderStatus") Integer orderStatus,
            @Param("payStatus") Integer payStatus,
            @Param("shipStatus") Integer shipStatus,
            @Param("afterSaleStatus") Integer afterSaleStatus,
            @Param("abnormal") String abnormal,
            @Param("size") int size,
            @Param("offset") long offset);

    List<Map<String, Object>> selectOrderItemDetail(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectPaymentDetail(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectPaymentCallbackLogDetail(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectRefundDetail(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectOutboundOrderDetail(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectFulfillmentItemDetail(@Param("fno") String fno);

    List<Map<String, Object>> selectOutboundOrderDetail2(@Param("fno") String fno);

    List<Map<String, Object>> selectWaybills(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectWaybillTrackDetail(@Param("wno") String wno);

    Map<String, Object> selectOffset(@Param("wno") String wno);

    List<Map<String, Object>> selectAfterSales(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectAfterSaleLogDetail(@Param("ano") String ano);

    List<Map<String, Object>> selectReturnOrderDetail(@Param("ano") String ano);

    List<Map<String, Object>> selectOrderStatusLogDetail(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectOrderOperateLogDetail(@Param("orderNo") String orderNo);
}
