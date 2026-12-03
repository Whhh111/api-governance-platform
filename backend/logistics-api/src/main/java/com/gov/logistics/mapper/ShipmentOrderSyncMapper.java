package com.gov.logistics.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface ShipmentOrderSyncMapper {
    int insertShipmentOrderSync(@Param("orderNo") String orderNo, @Param("shipmentId") long shipmentId);

    int insertShipmentOrderSync2(@Param("orderNo") String orderNo, @Param("shipmentId") long shipmentId);

    Boolean hasShipmentOrderSync(@Param("shipmentId") long shipmentId);

    List<Long> selectPendingShipmentIds();

    int updateShipmentOrderSyncNextAttemptAt(@Param("shipmentId") long shipmentId);

    Map<String, Object> selectJob(@Param("shipmentId") long shipmentId);

    int updateShipmentOrderSyncShippedSynced(@Param("shipmentId") long shipmentId);

    int updateShipmentOrderSyncSignedSynced(@Param("shipmentId") long shipmentId);

    int updateShipmentOrderSyncAttempts(@Param("shipmentId") long shipmentId, @Param("attempt") int attempt);

    int updateShipmentOrderSyncNextAttemptAt2(
            @Param("delay") int delay,
            @Param("shipmentId") long shipmentId,
            @Param("attempt") int attempt);
}
