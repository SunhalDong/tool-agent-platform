package com.unionbigdata.teaching.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "新建/编辑 Agent 请求")
public class AgentSaveRequest {
    @NotBlank(message = "名称不能为空")
    @Size(max = 15, message = "名称不能超过15个字符")
    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @NotBlank(message = "简介不能为空")
    @Size(max = 60, message = "简介不能超过60个字符")
    @Schema(description = "简介")
    private String description;

    @Size(max = 500, message = "头像地址不能超过500个字符")
    @Schema(description = "头像URL")
    private String avatar;

    @NotBlank(message = "系统提示词不能为空")
    @Schema(description = "系统提示词")
    private String systemPrompt;

    @Size(max = 100)
    @Schema(description = "模型厂商代码，当前支持 deepseek；不传默认 deepseek")
    private String modelProvider;

    @Size(max = 100)
    @Schema(description = "模型 ID，当前 DeepSeek 支持 deepseek-flash（v4.1 flash）；不传使用默认模型")
    private String modelName;

    @DecimalMin(value = "0.00", message = "temperature 不能小于 0")
    @DecimalMax(value = "2.00", message = "temperature 不能大于 2")
    @Schema(description = "温度，0~2，默认0.70")
    private BigDecimal temperature;

    @DecimalMin(value = "0.00", message = "topP 不能小于 0")
    @DecimalMax(value = "1.00", message = "topP 不能大于 1")
    @Schema(description = "Top P，0~1，默认1.00")
    private BigDecimal topP;

    @Min(value = 1, message = "maxTokens 必须大于0")
    @Schema(description = "最大输出Token数，默认2048")
    private Integer maxTokens;

    @Min(value = 0, message = "historyRounds 不能小于0")
    @Schema(description = "携带上下文历史轮数，默认10")
    private Integer historyRounds;

    @Pattern(regexp = "^(text|markdown|json)$", message = "outputFormat 只能是 text/markdown/json")
    @Schema(description = "输出格式：text/markdown/json，默认 markdown")
    private String outputFormat;

    @Size(max = 512, message = "开场白不能超过512个字符")
    @Schema(description = "开场白")
    private String openingMessage;

    @Size(max = 20, message = "引导问题最多20条")
    @Schema(description = "引导问题数组")
    private List<@Size(max = 500, message = "单条引导问题不能超过500个字符") String> suggestedQuestions;

    @Min(value = 0, message = "deepThinking 只能是 0 或 1")
    @Max(value = 1, message = "deepThinking 只能是 0 或 1")
    @Schema(description = "深度思考：0关闭，1开启，默认0")
    private Integer deepThinking;

    @Size(max = 30)
    @Schema(description = "Agent类型，默认 CHAT")
    private String agentType;

    @Size(max = 20)
    @Schema(description = "编辑模式，默认 SINGLE")
    private String editMode;

    @Size(max = 5, message = "最多选择 5 个标签")
    @Schema(description = "标签ID列表，最多5个")
    private List<Long> tagIds;

    @Min(value = 0, message = "isPublic 只能是 0 或 1")
    @Max(value = 1, message = "isPublic 只能是 0 或 1")
    @Schema(description = "是否公开：0私密，1公开；不传默认私密")
    private Integer isPublic;
}
