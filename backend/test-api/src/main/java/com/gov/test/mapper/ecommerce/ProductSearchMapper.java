package com.gov.test.mapper.ecommerce;

import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

public interface ProductSearchMapper {
    void queueExistingProducts();

    List<Change> pending(@Param("limit") int limit);

    void acknowledge(@Param("changes") List<Change> changes);

    record Change(long id, String revision, String name, String status, Long categoryId,
                  Long shopId, BigDecimal price, Integer sales, BigDecimal rating) {}
}
