package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("api_route")
public class ApiRoute {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long apiId;
    private String gatewayRouteId;
    private String env;
    private String uri;
    private Integer weight;
    private Integer isPrimary;
    @TableField("match_config")
    private String matchConfig;
    @TableField("traffic_policy")
    private String trafficPolicy;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private String apiName;
}
