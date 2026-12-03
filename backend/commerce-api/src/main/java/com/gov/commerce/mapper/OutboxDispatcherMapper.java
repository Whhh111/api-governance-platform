package com.gov.commerce.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface OutboxDispatcherMapper {
    List<Map<String, Object>> selectLocalEvents(@Param("paymentKafkaEnabled") boolean paymentKafkaEnabled);

    Integer selectRetryCount(@Param("id") long id);

    Integer countDone(@Param("eventNo") String eventNo);

    int insertEventConsume(@Param("id") long id, @Param("eventNo") String eventNo, @Param("consumer") String consumer);

    Map<String, Object> selectOutboundOrderOnOutboundDone(@Param("outboundNo") String outboundNo);

    List<Map<String, Object>> selectOrders(@Param("payTimeoutMinutes") int payTimeoutMinutes);

    List<Map<String, Object>> selectExpiredInventoryLocks(@Param("payTimeoutMinutes") int payTimeoutMinutes);
}
