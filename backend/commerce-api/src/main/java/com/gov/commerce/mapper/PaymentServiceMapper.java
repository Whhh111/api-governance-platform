package com.gov.commerce.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PaymentServiceMapper {
    List<Map<String, Object>> selectExist(@Param("orderNo") String orderNo);

    int insertPayment(
            @Param("id") long id,
            @Param("paymentNo") String paymentNo,
            @Param("orderNo") String orderNo,
            @Param("tenantId") int tenantId,
            @Param("channel") String channel,
            @Param("channelTradeNo") Object channelTradeNo,
            @Param("payAmount") Object payAmount);

    int insertPaymentCallbackLog(
            @Param("id") long id,
            @Param("channel") String channel,
            @Param("channelTradeNo") String channelTradeNo,
            @Param("rawBody") String rawBody);

    int updatePaymentStatus(
            @Param("channelTradeNo") String channelTradeNo,
            @Param("payTime") Timestamp payTime,
            @Param("callbackTime") Timestamp callbackTime,
            @Param("paymentNo") String paymentNo);

    int insertPaymentCallbackLog2(
            @Param("id") long id,
            @Param("channel") String channel,
            @Param("channelTradeNo") String channelTradeNo,
            @Param("rawBody") String rawBody);

    List<Map<String, Object>> selectExist2(@Param("orderNo") String orderNo);

    int insertPayment2(
            @Param("id") long id,
            @Param("paymentNo") String paymentNo,
            @Param("orderNo") String orderNo,
            @Param("tenantId") int tenantId,
            @Param("channel") String channel,
            @Param("channelTradeNo") String channelTradeNo,
            @Param("payAmount") Object payAmount,
            @Param("callbackTime") Timestamp callbackTime);

    int updatePaymentStatus2(
            @Param("channelTradeNo") String channelTradeNo,
            @Param("callbackTime") Timestamp callbackTime,
            @Param("paymentNo") String paymentNo);
}
