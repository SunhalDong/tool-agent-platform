package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Agent 已挂载的 Skill")
public class AgentSkillBindingVO {
    private Long skillId;
    private String name;
    private String description;
    private String version;
    private Integer enabled;
    private Integer sortOrder;
}
