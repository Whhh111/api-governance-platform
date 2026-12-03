package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("service")
public class GovService {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String displayName;
    private String description;
    private String ownerTeam;
    private String source;
    private String lifecycle;
    private String status;
    private Long registrySourceId;
    private String registryType;
    private String registryNamespace;
    private String registryRef;
    @TableField("registry_snapshot")
    private String registrySnapshot;
    private Integer registryMissing;
    private Integer missingRounds;
    private Long claimedBy;
    private LocalDateTime claimedAt;
    @TableField("tags")
    private String tags;
    private LocalDateTime deletedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private Integer apiCount;
    @TableField(exist = false)
    private Integer toolCount;
}
