package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@TableName("agent_mcp")
public class AgentMcpEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long agentId;
    private Long mcpServerId;
    private LocalDateTime createdAt;
}
