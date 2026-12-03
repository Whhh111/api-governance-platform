package com.gov.platform.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("rag_knowledge_article")
public class KnowledgeArticle {
    @TableId
    private Long id;
    private String title;
    @TableField(select = false)
    private String content;
    private Integer enabled;
    private Integer revision;
    private LocalDateTime indexedAt;
    private LocalDateTime updatedAt;
}
