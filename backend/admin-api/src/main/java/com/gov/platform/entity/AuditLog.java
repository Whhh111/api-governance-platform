package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("audit_log")
public class AuditLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String traceId;
    private String chain;
    private Long consumerId;
    private String consumerName;
    private String toolName;
    private String method;
    private String path;
    private Integer statusCode;
    private Integer durationMs;
    private String errorCode;
    private LocalDateTime createdAt;
}
