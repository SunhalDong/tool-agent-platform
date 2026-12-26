package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "Agent 挂载 MCP 服务请求（全量替换）")
public class AgentMcpBindRequest {
    @NotNull(message = "mcpServerIds 不能为空")
    @Schema(description = "MCP 服务 ID 列表，传空数组表示全部取消挂载")
    private List<Long> mcpServerIds;
}
