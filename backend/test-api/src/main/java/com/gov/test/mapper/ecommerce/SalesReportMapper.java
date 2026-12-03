package com.gov.test.mapper.ecommerce;

import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface SalesReportMapper {
    Totals totals(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<Product> bestSellers(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    String state(@Param("date") LocalDate date);

    void ensureDelivery(@Param("date") LocalDate date, @Param("now") LocalDateTime now);

    int claim(@Param("date") LocalDate date, @Param("now") LocalDateTime now,
              @Param("until") LocalDateTime until, @Param("token") String token);

    int beginSend(@Param("date") LocalDate date, @Param("now") LocalDateTime now,
                  @Param("until") LocalDateTime until, @Param("token") String token);

    int retry(@Param("date") LocalDate date, @Param("token") String token,
              @Param("retryAt") LocalDateTime retryAt, @Param("result") String result);

    int finish(@Param("date") LocalDate date, @Param("token") String token,
               @Param("state") String state, @Param("sentAt") LocalDateTime sentAt, @Param("result") String result);

    int expire(@Param("date") LocalDate date, @Param("now") LocalDateTime now);

    record Totals(long orders, long buyers, BigDecimal gross, long refundedOrders) {}

    record Product(String name, long quantity) {}
}
