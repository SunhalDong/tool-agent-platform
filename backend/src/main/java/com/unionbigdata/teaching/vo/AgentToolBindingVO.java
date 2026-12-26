package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Agent 工具授权项")
public class AgentToolBindingVO {
    private Long toolId;
    private String toolCode;
    private String name;
    private String description;
    private String toolType;
    private Long mcpServerId;
    private Integer status;
    private Integer enabled;
}
