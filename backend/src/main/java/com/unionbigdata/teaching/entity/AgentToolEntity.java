package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** agent_tool 表：Agent 对单个工具的启停设置（没有记录默认启用）。 */
@Data
@TableName("agent_tool")
public class AgentToolEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long agentId;

    private Long toolId;

    /** 0 禁用，1 启用 */
    private Integer enabled;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;

}
