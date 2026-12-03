package com.gov.commerce.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CommerceMapper {
    List<Map<String, Object>> selectSkuProducts();

    List<Map<String, Object>> listFulfillments(
            @Param("status") Integer status,
            @Param("abnormal") String abnormal,
            @Param("limit") int limit);

    List<Map<String, Object>> listWaybills(@Param("status") Integer status, @Param("limit") int limit);

    List<Map<String, Object>> selectWaybillDetail(@Param("waybillNo") String waybillNo);

    List<Map<String, Object>> selectWaybillTrackWaybillDetail(@Param("waybillNo") String waybillNo);

    Map<String, Object> selectWaybillTrackOffsetWaybillDetail(@Param("waybillNo") String waybillNo);

    List<Map<String, Object>> selectPaymentCallbackLogPayments(@Param("value") int value);

    List<Map<String, Object>> selectCarrierRequestLogCarrierLogs(@Param("value") int value);
}
