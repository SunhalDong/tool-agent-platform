package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tool")
public class ToolEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String toolCode;
    private String name;
    private String description;
    private String toolType;
    private Long mcpServerId;
    private Long userId;
    private String inputSchema;
    private Long usageCount;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
