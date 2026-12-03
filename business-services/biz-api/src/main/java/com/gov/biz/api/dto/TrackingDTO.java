package com.gov.biz.api.dto;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.io.Serializable;

/** 物流轨迹节点 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class TrackingDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long shipmentId;
    private String trackingNo;
    private String nodeTime;
    private String location;
    private String action;
    private String description;
    private String operator;
}
