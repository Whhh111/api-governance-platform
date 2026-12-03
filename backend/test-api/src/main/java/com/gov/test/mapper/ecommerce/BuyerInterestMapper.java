package com.gov.test.mapper.ecommerce;

import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BuyerInterestMapper {
    List<Long> listCategories(@Param("userId") long userId);

    Long lockBuyer(@Param("userId") long userId);

    int countCategories(@Param("categoryIds") List<Long> categoryIds);

    void deleteCategories(@Param("userId") long userId);

    void insertCategories(@Param("userId") long userId, @Param("categoryIds") List<Long> categoryIds);
}
