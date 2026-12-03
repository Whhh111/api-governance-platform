package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("consumer")
public class Consumer {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String type;
    private String ownerTeam;
    private String description;
    @TableField("scopes")
    private String scopes;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
