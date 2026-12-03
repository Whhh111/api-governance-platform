package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("api")
public class Api {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long serviceId;
    private String method;
    private String path;
    private String name;
    private String description;
    private String version;
    private String status;
    private String source;
    private String owner;
    @TableField("tags")
    private String tags;
    @TableField("sla")
    private String sla;
    @TableField("params_schema")
    private String paramsSchema;
    @TableField("request_schema")
    private String requestSchema;
    @TableField("response_schema")
    private String responseSchema;
    @TableField("error_codes")
    private String errorCodes;
    @TableField("audit_fields")
    private String auditFields;
    private LocalDateTime deprecatedAt;
    private LocalDateTime deletedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private String serviceName;
}
