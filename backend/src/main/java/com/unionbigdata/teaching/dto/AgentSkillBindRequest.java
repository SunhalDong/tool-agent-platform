package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "Agent 挂载 Skill 请求（全量替换）")
public class AgentSkillBindRequest {
    @NotNull(message = "skills 不能为空")
    @Valid
    @Schema(description = "Skill 绑定列表，传空数组表示全部取消挂载")
    private List<SkillBindingItem> skills;

    @Data
    @Schema(description = "Skill 绑定项")
    public static class SkillBindingItem {
        @NotNull(message = "skillId 不能为空")
        @Schema(description = "Skill ID")
        private Long skillId;
        @Min(value = 0, message = "enabled 只能是 0 或 1")
        @Max(value = 1, message = "enabled 只能是 0 或 1")
        @Schema(description = "是否启用：0否，1是，默认1")
        private Integer enabled;
        @Min(value = 0, message = "sortOrder 不能小于0")
        @Schema(description = "加载顺序，不传按数组顺序")
        private Integer sortOrder;
    }
}
