package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "Agent 详情（含完整配置与绑定）")
public class AgentDetailVO extends AgentListVO {
    @Schema(description = "系统提示词")
    private String systemPrompt;
    @Schema(description = "模型供应商")
    private String modelProvider;
    @Schema(description = "模型温度")
    private BigDecimal temperature;
    @Schema(description = "Top P")
    private BigDecimal topP;
    @Schema(description = "最大输出Token数")
    private Integer maxTokens;
    @Schema(description = "携带上下文的历史轮数")
    private Integer historyRounds;
    @Schema(description = "输出格式：text/markdown/json")
    private String outputFormat;
    @Schema(description = "开场白")
    private String openingMessage;
    @Schema(description = "引导问题")
    private List<String> suggestedQuestions = new ArrayList<>();
    @Schema(description = "深度思考：0关闭，1开启")
    private Integer deepThinking;
    @Schema(description = "已挂载的 MCP 服务")
    private List<AgentMcpBindingVO> mcpServers = new ArrayList<>();
    @Schema(description = "工具授权白名单")
    private List<AgentToolBindingVO> tools = new ArrayList<>();
    @Schema(description = "已绑定 Skill")
    private List<AgentSkillBindingVO> skills = new ArrayList<>();
}
