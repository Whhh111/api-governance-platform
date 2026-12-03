package com.gov.biz.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.io.Serializable;

/** 创建取货通知的入参 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class PickupNoticeCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String orderNo;
    private Long merchantId;
    private String carrierCode;
    private String warehouseName;
    private String pickupAddress;
    private String contactName;
    private String contactPhone;
    /** 期望取货时间，格式 yyyy-MM-dd HH:mm(:ss) */
    private String expectPickupAt;
    private String remark;
}
