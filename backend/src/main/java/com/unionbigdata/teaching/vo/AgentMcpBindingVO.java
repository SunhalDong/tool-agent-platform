package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Agent 已挂载的 MCP 服务")
public class AgentMcpBindingVO {
    private Long id;
    private String name;
    private String description;
    private Integer status;
}
