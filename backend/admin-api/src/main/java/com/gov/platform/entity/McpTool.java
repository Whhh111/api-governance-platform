package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("mcp_tool")
public class McpTool {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long apiId;
    private String toolName;
    @TableField("tool_description")
    private String toolDescription;
    @TableField("input_schema_override")
    private String inputSchemaOverride;
    private String mode;
    private Long serverId;
    private String version;
    private Integer enabled;
    private Integer descriptionQuality;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @TableField(exist = false)
    private String apiName;
}
