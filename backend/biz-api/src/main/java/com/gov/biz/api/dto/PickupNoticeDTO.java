package com.gov.biz.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.io.Serializable;

/** 取货通知 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class PickupNoticeDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String noticeNo;
    private String orderNo;
    private Long merchantId;
    private String carrierCode;
    private String warehouseName;
    private String pickupAddress;
    private String contactName;
    private String contactPhone;
    private String expectPickupAt;
    private String remark;
    private String status;
    private String acceptedAt;
    private String pickedUpAt;
    private String createdAt;
}
