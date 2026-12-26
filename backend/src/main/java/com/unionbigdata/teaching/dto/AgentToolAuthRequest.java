package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "Agent 工具授权白名单请求（全量替换）")
public class AgentToolAuthRequest {
    @NotNull(message = "toolIds 不能为空")
    @Schema(description = "允许该 Agent 使用的工具 ID 列表，传空数组表示全部取消授权")
    private List<Long> toolIds;
}
