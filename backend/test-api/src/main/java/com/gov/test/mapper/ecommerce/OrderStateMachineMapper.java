package com.gov.test.mapper.ecommerce;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface OrderStateMachineMapper {
    List<Map<String, Object>> selectOrderTransition(@Param("orderNo") String orderNo);

    int updateOrderStatus(@Param("to") String to, @Param("orderNo") String orderNo, @Param("from") String from);

    int insertOrderStateLog(
            @Param("orderNo") String orderNo,
            @Param("from") String from,
            @Param("to") String to,
            @Param("operator") String operator,
            @Param("remark") String remark);

    List<Map<String, Object>> selectOrderCurrentStatus(@Param("orderNo") String orderNo);
}
