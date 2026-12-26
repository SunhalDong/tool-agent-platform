package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "记录最近使用 / 切换置顶请求")
public class AgentRecentRequest {
    @NotNull(message = "agentId 不能为空")
    @Schema(description = "Agent ID")
    private Long agentId;

    @Min(value = 0, message = "pinned 只能是 0 或 1")
    @Max(value = 1, message = "pinned 只能是 0 或 1")
    @Schema(description = "是否置顶：0否，1是；不传则保持原置顶状态")
    private Integer pinned;
}
