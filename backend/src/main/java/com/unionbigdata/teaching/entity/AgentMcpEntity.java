package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** agent_mcp 表：Agent 挂载 MCP 服务（一个 Agent 可挂载多个服务，挂载即获得其全部工具）。 */
@Data
@TableName("agent_mcp")
public class AgentMcpEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long agentId;

    private Long mcpServerId;

    /** 0 否，1 是 */
    private Integer enabled;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

}
