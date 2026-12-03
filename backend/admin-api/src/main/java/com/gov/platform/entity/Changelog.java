package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("changelog")
public class Changelog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String entityType;
    private Long entityId;
    private String action;
    private String field;
    private String oldValue;
    private String newValue;
    private Integer isBreaking;
    private Long actorId;
    private String actorName;
    private LocalDateTime createdAt;
}
