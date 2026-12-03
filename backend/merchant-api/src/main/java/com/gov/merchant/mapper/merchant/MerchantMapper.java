package com.gov.merchant.mapper.merchant;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface MerchantMapper {
    List<Map<String, Object>> selectAccountLogin(@Param("username") String username);

    Map<String, Object> selectPlatformAccount(@Param("accountId") long accountId);

    Long countProduct(@Param("merchantId") Long merchantId);

    Long countProduct2(@Param("merchantId") Long merchantId);

    Long countOrder(@Param("merchantId") Long merchantId);

    Long countOrder2(@Param("merchantId") Long merchantId);

    Long countDeliveryNotice(@Param("merchantId") Long merchantId);

    Long countDeliveryNotice2(@Param("merchantId") Long merchantId);

    java.math.BigDecimal selectOrderOverview(@Param("merchantId") Long merchantId);

    List<Map<String, Object>> listProducts(
            @Param("merchantId") Long merchantId,
            @Param("keyword") String keyword,
            @Param("status") String status);

    String findCatalogCategoryName(@Param("categoryId") Long categoryId);

    int insertCatalogProduct(Map<String, Object> product);

    Integer lockOwnedCatalogProduct(@Param("productId") Object productId, @Param("merchantId") Long merchantId);

    int updateOwnedCatalogProduct(@Param("fields") Map<String, Object> fields,
                                  @Param("productId") Object productId, @Param("merchantId") Long merchantId);

    int insertProduct(
            @Param("merchantId") Long merchantId,
            @Param("id") Object id,
            @Param("sku") Object sku,
            @Param("name") Object name,
            @Param("categoryName") Object categoryName,
            @Param("brand") Object brand,
            @Param("price") Object price,
            @Param("stock") Object stock,
            @Param("sales") Object sales,
            @Param("status") Object status);

    List<Map<String, Object>> selectProductUpdateProduct(@Param("id") Long id, @Param("merchantId") Long merchantId);

    int updateProductFields(
            @Param("fields") Map<String, Object> fields,
            @Param("id") Long id,
            @Param("merchantId") Long merchantId);

    List<Map<String, Object>> listOrders(@Param("merchantId") Long merchantId, @Param("status") String status,
                                        @Param("orderNo") String orderNo);

    List<Map<String, Object>> listOrderNotifications(@Param("merchantId") Long merchantId);

    long countOrderNotifications(@Param("merchantId") Long merchantId);

    String lockPickupOrder(@Param("merchantId") Long merchantId, @Param("orderNo") String orderNo);

    String findPickupState(@Param("merchantId") Long merchantId, @Param("orderNo") String orderNo);

    int insertDeliveryNotice(
            @Param("noticeNo") String noticeNo,
            @Param("merchantId") Long merchantId,
            @Param("orderNo") String orderNo,
            @Param("carrierCode") String carrierCode,
            @Param("cn") String cn,
            @Param("warehouse") String warehouse,
            @Param("address") String address,
            @Param("contactName") String contactName,
            @Param("contactPhone") String contactPhone,
            @Param("expectPickupAt") Timestamp expectPickupAt,
            @Param("remark") String remark,
            @Param("logisticsNoticeNo") String logisticsNoticeNo,
            @Param("operator") Object operator);

    List<Map<String, Object>> listNotices(@Param("merchantId") Long merchantId, @Param("status") String status);

    List<Map<String, Object>> selectOperationLogLogs(@Param("merchantId") Long merchantId);

    List<Map<String, Object>> selectMerchantInfo(@Param("id") Long id);

    int insertOperationLog(
            @Param("merchantId") Object merchantId,
            @Param("username") Object username,
            @Param("module") String module,
            @Param("action") String action,
            @Param("targetNo") String targetNo,
            @Param("detail") String detail);
}
