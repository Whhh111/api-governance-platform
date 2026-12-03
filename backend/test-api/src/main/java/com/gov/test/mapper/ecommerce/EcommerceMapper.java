package com.gov.test.mapper.ecommerce;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface EcommerceMapper {
    List<Map<String, Object>> listUsers(
            @Param("level") String level,
            @Param("city") String city,
            @Param("limit") int limit);

    List<Map<String, Object>> selectUser(@Param("id") Long id);

    List<Map<String, Object>> selectUserSummary(@Param("id") Long id);

    List<Map<String, Object>> countOrder(@Param("id") Long id);

    List<Map<String, Object>> selectOrderUserSummary(@Param("id") Long id);

    List<Map<String, Object>> selectCategoryCategories();

    List<Map<String, Object>> listShops();

    Map<String, Object> selectShop(@Param("id") Long id);

    List<Map<String, Object>> listProducts(
            @Param("categoryId") Long categoryId,
            @Param("shopId") Long shopId,
            @Param("keyword") String keyword,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("sortBy") String sortBy,
            @Param("descending") boolean descending,
            @Param("limit") int limit,
            @Param("offset") int offset,
            @Param("interestUserId") Long interestUserId);

    List<Map<String, Object>> selectProductSearchResults(
            @Param("ids") List<Long> ids,
            @Param("categoryId") Long categoryId,
            @Param("shopId") Long shopId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("onSale") boolean onSale);

    List<Map<String, Object>> selectProduct(@Param("id") Long id);

    List<ProductSales> selectSalesRankingScores(@Param("limit") int limit);

    List<Map<String, Object>> selectSalesRankingProducts(@Param("ids") List<Long> ids);

    List<Map<String, Object>> selectSalesRankingFallback(@Param("limit") int limit);

    List<Map<String, Object>> selectHomeCarousel();

    List<Map<String, Object>> selectHomeCarouselFallback(@Param("limit") int limit);

    record ProductSales(Long id, Integer sales) {}

    List<Map<String, Object>> listOrders(
            @Param("userId") Long userId,
            @Param("status") String status,
            @Param("startDate") String startDate,
            @Param("endDate") String endDate,
            @Param("limit") int limit);

    List<Map<String, Object>> selectOrder(@Param("id") Long id);

    List<Map<String, Object>> selectOrderItemOrder(@Param("id") Long id);

    List<Map<String, Object>> selectPaymentOrder(@Param("orderNo") String orderNo);

    List<Map<String, Object>> selectOrderByNo(@Param("orderNo") String orderNo);

    List<Map<String, Object>> listPayments(@Param("method") String method, @Param("limit") int limit);

    Map<String, Object> countOrder2();

    Long countUser();

    Long countProduct();

    Long countCategory();

    Long countPayment();

    List<Map<String, Object>> selectOrderStats();

    List<Map<String, Object>> selectPaymentStats();

    List<Map<String, Object>> selectProductTopProducts(@Param("limit") int limit);

    List<Map<String, Object>> selectCategorySales();

    List<Map<String, Object>> selectOrderDailyTrend();
}
