package com.gov.commerce.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface PaymentKafkaMapper {

    record PaymentEvent(long id, String eventNo, String orderNo, int retryCount, int status) {
        public boolean published() {
            return status == 10;
        }
    }

    List<Long> listPublishableIds();

    PaymentEvent lockPublishable(@Param("id") long id);

    PaymentEvent lockPaymentEvent(@Param("eventNo") String eventNo);

    void deferPublication(@Param("id") long id);
}
