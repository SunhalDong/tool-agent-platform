package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "切换 Agent 公开/私密请求")
public class AgentVisibilityRequest {
    @NotNull(message = "isPublic 不能为空")
    @Min(value = 0, message = "isPublic 只能是 0 或 1")
    @Max(value = 1, message = "isPublic 只能是 0 或 1")
    @Schema(description = "是否公开：0私密，1公开", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer isPublic;
}
