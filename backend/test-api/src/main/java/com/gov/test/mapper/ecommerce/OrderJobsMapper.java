package com.gov.test.mapper.ecommerce;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface OrderJobsMapper {
    List<Map<String, Object>> selectOrderCancelExpiredOrders(@Param("payTimeoutMinutes") int payTimeoutMinutes);

    List<Map<String, Object>> selectEligible(
            @Param("orderNo") String orderNo,
            @Param("payTimeoutMinutes") int payTimeoutMinutes);

    int insertOutbox(@Param("orderNo") String orderNo, @Param("payload") String payload);
}
