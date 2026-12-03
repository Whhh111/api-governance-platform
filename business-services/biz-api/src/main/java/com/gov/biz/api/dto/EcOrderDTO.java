package com.gov.biz.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/** 电商订单传输对象 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class EcOrderDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String orderNo;
    private Long userId;
    private String buyerName;
    private BigDecimal totalAmount;
    private BigDecimal payAmount;
    private String status;
    private String receiver;
    private String address;
    private String payMethod;
    private String shipmentNo;
    private String trackingNo;
    private String createdAt;
    private String shippedAt;
    private String confirmedAt;
}
