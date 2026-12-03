package com.gov.commerce.mapper;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface InventoryMapper {
    int insertInventoryLock(
            @Param("id") long id,
            @Param("lockNo") String lockNo,
            @Param("orderNo") String orderNo,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId,
            @Param("quantity") int quantity,
            @Param("expiresAt") Timestamp expiresAt);

    List<Map<String, Object>> selectPendingLocks(@Param("orderNo") String orderNo);

    int confirmLock(@Param("id") long id);

    int confirmInventory(
            @Param("quantity") int quantity,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId);

    Boolean hasReleasedLock(@Param("orderNo") String orderNo);

    Long findRestockFlow(@Param("bizNo") String bizNo, @Param("skuId") long skuId, @Param("warehouseId") long warehouseId);

    int releaseLock(@Param("id") long id);

    int releaseInventory(
            @Param("quantity") int quantity,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId);

    int restockInventory(
            @Param("quantity") int quantity,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId);

    int insertInventory(
            @Param("id") long id,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId,
            @Param("quantity") int quantity);

    int reserveInventory(
            @Param("quantity") int quantity,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId,
            @Param("version") long version);

    List<Map<String, Object>> selectPreferredWarehouse(@Param("skuId") long skuId);

    Map<String, Object> selectQuantities(@Param("skuId") long skuId, @Param("warehouseId") long warehouseId);

    int insertInventoryFlow(
            @Param("id") long id,
            @Param("flowNo") String flowNo,
            @Param("skuId") long skuId,
            @Param("warehouseId") long warehouseId,
            @Param("bizType") int bizType,
            @Param("bizNo") String bizNo,
            @Param("changeQty") int changeQty,
            @Param("beforeQty") int beforeQty,
            @Param("afterQty") int afterQty);

    List<Map<String, Object>> listInventory();

    List<Map<String, Object>> listFlows(@Param("skuId") Long skuId, @Param("limit") int limit);
}
