package com.gov.commerce.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface OutboxServiceMapper {
    int insertEventOutbox(
            @Param("id") long id,
            @Param("eventNo") String eventNo,
            @Param("eventType") String eventType,
            @Param("bizNo") String bizNo,
            @Param("payloadJson") Object payloadJson);

    int updateEventOutboxStatus(@Param("id") long id);

    int updateEventOutboxStatus2(@Param("id") long id);

    int updateEventOutboxStatus3(@Param("retryCount") int retryCount, @Param("id") long id);

    int updateEventOutboxStatus4(@Param("value") Object value, @Param("id") long id);

    List<Map<String, Object>> listEvents(@Param("status") Integer status, @Param("limit") int limit);

    int updateEventOutboxStatus5(@Param("id") long id);

    int updateEventOutboxStatus6(@Param("id") long id);
}
