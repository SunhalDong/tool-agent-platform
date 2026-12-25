package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * tool 表：单个工具。MCP 类型工具通过 mcp_server_id 归属到某个服务。
 */
@Data
@TableName("tool")
public class ToolEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 工具全局唯一编码，本模块约定格式：MCP:{mcpServerId}:{toolName} */
    private String toolCode;

    private String name;

    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /** MCP、BUILTIN、CUSTOM */
    private String toolType;

    private Long mcpServerId;

    /** 归属用户 ID：仅 CUSTOM 工具使用；MCP / BUILTIN 工具为空 */
    private Long userId;

    /** 工具输入参数 JSON Schema（JSON 字符串） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String inputSchema;

    private Long usageCount;

    /** 0 禁用，1 启用 */
    private Integer status;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;

}
