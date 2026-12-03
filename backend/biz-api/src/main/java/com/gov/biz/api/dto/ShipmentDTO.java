package com.gov.biz.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 运单 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class ShipmentDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String shipmentNo;
    private String orderNo;
    private Long userId;
    private Long merchantId;
    private String carrierCode;
    private String carrierName;
    private String trackingNo;
    private Long pickupNoticeId;
    private String receiver;
    private String receiverPhone;
    private String address;
    private String status;
    private String currentNode;
    private String currentLocation;
    private String estimatedDelivery;
    private BigDecimal weightKg;
    private BigDecimal freight;
    private String signer;
    private String exceptionReason;
    private String shippedAt;
    private String deliveredAt;
    private String signedAt;
    private String createdAt;
}
