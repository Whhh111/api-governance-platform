package com.gov.commerce.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AfterSaleServiceMapper {
    Map<String, Object> selectOrderItemApply(@Param("orderItemId") long orderItemId, @Param("orderNo") String orderNo);

    int insertAfterSale(
            @Param("id") long id,
            @Param("no") String no,
            @Param("orderNo") String orderNo,
            @Param("orderItemId") long orderItemId,
            @Param("type") int type,
            @Param("returnStatus") Object returnStatus,
            @Param("reason") Object reason,
            @Param("amt") long amt,
            @Param("intValue") int intValue);

    int insertAfterSaleLog(@Param("id") long id, @Param("no") String no, @Param("remark") String remark);

    int updateAfterSaleStatus(@Param("no") String no);

    int updateAfterSaleStatus2(@Param("auditTime") Timestamp auditTime, @Param("no") String no);

    int updateAfterSaleReturnStatus(@Param("no") String no);

    int insertReturnOrder(
            @Param("id") long id,
            @Param("returnNo") String returnNo,
            @Param("no") String no,
            @Param("waybillNo") String waybillNo,
            @Param("receiveTime") Timestamp receiveTime);

    List<Map<String, Object>> selectRos(@Param("no") String no);

    Map<String, Object> selectOrderItemInspect(@Param("no") String no);

    int updateReturnOrderInspectStatus(@Param("no") String no);

    int updateReturnOrderInspectStatus2(
            @Param("result") int result,
            @Param("qualifiedQty") int qualifiedQty,
            @Param("unqualifiedQty") int unqualifiedQty,
            @Param("inspectTime") Timestamp inspectTime,
            @Param("no") String no);

    int updateAfterSaleReturnStatus2(@Param("no") String no);

    int updateAfterSaleReturnStatus3(@Param("no") String no);

    int updateAfterSaleStatus3(@Param("finishTime") Timestamp finishTime, @Param("no") String no);

    int updateAfterSaleRefundStatus(@Param("afterSaleNo") String afterSaleNo);

    Map<String, Object> selectPay(@Param("orderNo") String orderNo);

    int insertRefund(
            @Param("id") long id,
            @Param("refundNo") String refundNo,
            @Param("orderNo") String orderNo,
            @Param("paymentNo") Object paymentNo,
            @Param("amount") long amount,
            @Param("reason") Object reason,
            @Param("status") int status,
            @Param("channelRefundNo") String channelRefundNo,
            @Param("refundTime") Timestamp refundTime);

    int updateAfterSaleRefundStatus2(@Param("afterSaleNo") String afterSaleNo);

    Long selectRefunded(@Param("orderNo") String orderNo);

    int updatePaymentStatus(@Param("status") Object status, @Param("paymentNo") Object paymentNo);

    int updateOrderPayStatus(@Param("payStatus") Object payStatus, @Param("orderNo") String orderNo);

    int insertAfterSaleLog2(
            @Param("id") long id,
            @Param("no") String no,
            @Param("statusType") int statusType,
            @Param("from") int from,
            @Param("to") int to,
            @Param("operator") String operator,
            @Param("remark") String remark);

    List<Map<String, Object>> selectAfterSaleGet(@Param("no") String no);

    List<Map<String, Object>> listAfterSales(@Param("status") Integer status, @Param("limit") int limit);
}
