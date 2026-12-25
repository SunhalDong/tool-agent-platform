package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * agent_mcp 表：Agent 挂载 MCP 服务（仅挂载关系）。
 * v3.1 起本表不再有 enabled 字段：挂载只决定工具池来源，能否使用某个工具统一看 agent_tool 白名单。
 */
@Data
@TableName("agent_mcp")
public class AgentMcpEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long agentId;

    private Long mcpServerId;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

}
