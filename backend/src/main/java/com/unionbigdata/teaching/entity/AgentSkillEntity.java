package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@TableName("agent_skill")
public class AgentSkillEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long agentId;
    private Long skillId;
    private Integer enabled;
    private Integer sortOrder;
    private LocalDateTime createdAt;
}
