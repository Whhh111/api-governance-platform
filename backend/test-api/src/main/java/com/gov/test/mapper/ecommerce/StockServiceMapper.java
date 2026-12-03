package com.gov.test.mapper.ecommerce;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface StockServiceMapper {
    int insertStockFlow(
            @Param("orderNo") String orderNo,
            @Param("productId") Long productId,
            @Param("quantity") int quantity,
            @Param("operator") String operator);

    int updateProductLockedStock(@Param("quantity") int quantity, @Param("productId") Long productId);

    int insertStockFlow2(
            @Param("orderNo") String orderNo,
            @Param("productId") long productId,
            @Param("net") int net,
            @Param("operator") String operator);

    int updateProductStock(@Param("net") int net, @Param("productId") long productId);

    int insertStockFlow3(
            @Param("orderNo") String orderNo,
            @Param("productId") long productId,
            @Param("net") int net,
            @Param("operator") String operator);

    int updateProductLockedStock2(@Param("net") int net, @Param("productId") long productId);

    int refundStock(@Param("quantity") int quantity, @Param("productId") long productId);

    List<Map<String, Object>> selectStockFlowNetQuantities(@Param("orderNo") String orderNo);
}
