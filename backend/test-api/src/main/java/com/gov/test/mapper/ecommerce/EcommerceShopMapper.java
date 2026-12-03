package com.gov.test.mapper.ecommerce;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface EcommerceShopMapper {
    Integer countUser(@Param("username") String username);

    int insertUser(
            @Param("username") String username,
            @Param("nickname") Object nickname,
            @Param("phone") String phone,
            @Param("password") String password,
            @Param("city") String city);

    Long lastInsertedId();

    Map<String, Object> selectUser(@Param("id") Long id);

    List<Map<String, Object>> selectUserLogin(@Param("username") String username, @Param("password") String password);

    List<Map<String, Object>> selectUserMe(@Param("userId") Long userId);

    List<Map<String, Object>> selectCart(@Param("userId") Long userId);

    Map<String, Object> selectProductAddCart(@Param("productId") Long productId);

    List<Map<String, Object>> selectExists(@Param("userId") Long userId, @Param("productId") Long productId);

    int updateCartQuantity(@Param("next") int next, @Param("userId") Long userId, @Param("productId") Long productId);

    int insertCart(@Param("userId") Long userId, @Param("productId") Long productId, @Param("quantity") int quantity);

    Map<String, Object> selectCartUpdateCart(@Param("id") Long id);

    int deleteCart(@Param("id") Long id);

    int updateCartQuantity2(@Param("quantity") int quantity, @Param("id") Long id);

    int deleteCart2(@Param("userId") Long userId);

    List<Map<String, Object>> selectItems(@Param("userId") Long userId);

    int insertOrder(
            @Param("orderNo") String orderNo,
            @Param("userId") Long userId,
            @Param("finalTotal") BigDecimal finalTotal,
            @Param("method") String method,
            @Param("receiver") String receiver,
            @Param("receiverPhone") String receiverPhone,
            @Param("address") String address,
            @Param("createdAt") Timestamp createdAt);

    int insertOrderItem(
            @Param("orderNo") String orderNo,
            @Param("productId") Object productId,
            @Param("name") Object name,
            @Param("sku") Object sku,
            @Param("price") BigDecimal price,
            @Param("quantity") int quantity,
            @Param("subtotal") Object subtotal);

    List<Map<String, Object>> selectOrderPay(@Param("orderNo") String orderNo, @Param("userId") Long userId);

    Boolean hasOrder(@Param("orderNo") String orderNo, @Param("payTimeoutMinutes") int payTimeoutMinutes);

    Boolean hasPayment(@Param("orderNo") String orderNo);

    int insertPayment(
            @Param("orderNo") String orderNo,
            @Param("userId") Long userId,
            @Param("payAmount") BigDecimal payAmount,
            @Param("payMethod") String payMethod,
            @Param("transactionNo") String transactionNo,
            @Param("paidAt") Timestamp paidAt);

    int insertOutbox(@Param("orderNo") String orderNo, @Param("payload") String payload);

    List<Map<String, Object>> listMyOrders(@Param("userId") Long userId, @Param("status") String status);

    List<Map<String, Object>> selectOrderMyOrder(@Param("id") Long id, @Param("userId") Long userId);

    List<Map<String, Object>> selectOrderItemMyOrder(@Param("id") Long id);

    List<Map<String, Object>> selectPaymentMyOrder(@Param("orderNo") Object orderNo);

    List<Map<String, Object>> selectOrderCancelOrder(@Param("id") Long id, @Param("userId") Long userId);

    List<Map<String, Object>> selectItems2(@Param("id") Long id);

    int updatePaymentStatus(@Param("orderNo") String orderNo);

    Boolean hasRefundedPayment(@Param("orderNo") String orderNo);

    int insertOutbox2(@Param("orderNo") String orderNo, @Param("payload") String payload);
}
