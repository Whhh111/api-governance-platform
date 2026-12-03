package com.gov.commerce.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface FulfillmentServiceMapper {
    Map<String, Object> selectOrder(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectItems(@Param("orderNo") String orderNo);

    int insertFulfillmentOrder(
            @Param("id") long id,
            @Param("fulfillNo") String fulfillNo,
            @Param("orderNo") String orderNo,
            @Param("key") Object key,
            @Param("allocateTime") Timestamp allocateTime,
            @Param("receiverSnapshot") Object receiverSnapshot);

    int insertFulfillmentItem(
            @Param("id") long id,
            @Param("fulfillNo") String fulfillNo,
            @Param("orderItemId") int orderItemId,
            @Param("longValue") Long longValue,
            @Param("skuSnapshot") Object skuSnapshot,
            @Param("intValue") int intValue);

    int insertFulfillmentLog(@Param("id") long id, @Param("fulfillNo") String fulfillNo);

    Map<String, Object> selectFulfillmentOrderProcessOutbound(@Param("fulfillNo") String fulfillNo);

    Integer selectPayStatus(@Param("orderNo") Object orderNo);

    int insertOutboundOrder(
            @Param("id") Object id,
            @Param("outboundNo") String outboundNo,
            @Param("fulfillNo") String fulfillNo,
            @Param("warehouseId") Object warehouseId,
            @Param("waveNo") String waveNo,
            @Param("outboundTime") Timestamp outboundTime);

    List<Map<String, Object>> selectFitems(@Param("fulfillNo") String fulfillNo);

    List<Map<String, Object>> selectLocs(@Param("warehouseId") Object warehouseId);

    int insertOutboundItem(
            @Param("id") long id,
            @Param("outboundNo") String outboundNo,
            @Param("longValue") Long longValue,
            @Param("intValue") int intValue,
            @Param("longValue6") Long longValue6);

    int insertPickingTask(
            @Param("id") long id,
            @Param("taskNo") String taskNo,
            @Param("outboundNo") String outboundNo,
            @Param("pickerId") int pickerId,
            @Param("startTime") Timestamp startTime,
            @Param("endTime") Timestamp endTime);

    int updateFulfillmentOrderFulfillStatus(
            @Param("outboundTime") Timestamp outboundTime,
            @Param("fulfillNo") String fulfillNo);

    int insertFulfillmentLog2(@Param("id") long id, @Param("fulfillNo") String fulfillNo);

    List<Map<String, Object>> selectExist(@Param("fulfillNo") String fulfillNo);

    Map<String, Object> selectFulfillmentOrderCreateWaybill(@Param("fulfillNo") String fulfillNo);

    Map<String, Object> selectOrder2(@Param("orderNo") Object orderNo);

    int insertWaybill(
            @Param("id") long id,
            @Param("waybillNo") String waybillNo,
            @Param("fulfillNo") String fulfillNo,
            @Param("orderNo") Object orderNo,
            @Param("carrierCode") String carrierCode,
            @Param("senderSnapshot") Object senderSnapshot,
            @Param("receiverSnapshot") Object receiverSnapshot,
            @Param("estimatedFee") long estimatedFee);

    int insertWaybillTrackOffset(
            @Param("id") long id,
            @Param("waybillNo") String waybillNo,
            @Param("now") Timestamp now);

    int insertFreightBill(
            @Param("id") long id,
            @Param("billNo") String billNo,
            @Param("waybillNo") String waybillNo,
            @Param("carrierCode") String carrierCode,
            @Param("estimatedFee") long estimatedFee);

    int updateFulfillmentOrderFulfillStatus2(@Param("fulfillNo") String fulfillNo);

    int insertFulfillmentLog3(
            @Param("id") long id,
            @Param("fulfillNo") String fulfillNo,
            @Param("carrierCode") String carrierCode);

    int insertCarrierRequestLog(
            @Param("id") long id,
            @Param("carrierCode") String carrierCode,
            @Param("apiName") String apiName,
            @Param("fulfillNo") String fulfillNo,
            @Param("requestBody") String requestBody,
            @Param("responseBody") String responseBody);

    List<Map<String, Object>> selectWaybillAdvanceTrack();

    int updateWaybillStatus(@Param("no") String no);

    List<Map<String, Object>> selectWaybillAdvanceTrack2();

    int updateWaybillStatus2(@Param("no") String no);

    List<Map<String, Object>> selectWaybillAdvanceTrack3();

    int updateWaybillStatus3(@Param("no") String no);

    int updateWaybillTrackOffsetLastTrackTime(@Param("now") Timestamp now, @Param("no") String no);

    int updateFulfillmentOrderFulfillStatus3(@Param("now") Timestamp now, @Param("fulfillNo") String fulfillNo);

    int insertFulfillmentLog4(@Param("id") long id, @Param("fulfillNo") String fulfillNo);

    int updateWaybillTrackOffsetLastTrackTime2(@Param("waybillNo") Object waybillNo);

    int insertWaybillTrack(
            @Param("id") long id,
            @Param("waybillNo") String waybillNo,
            @Param("status") int status,
            @Param("desc") String desc,
            @Param("toString") Object toString,
            @Param("time") Timestamp time,
            @Param("rawJson") Object rawJson);
}
