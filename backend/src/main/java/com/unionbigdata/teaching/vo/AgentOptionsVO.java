package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
@Schema(description = "Agent 编辑器可选项")
public class AgentOptionsVO {
    @Schema(description = "可选 MCP 服务及其工具")
    private List<McpOptionVO> mcpServers = new ArrayList<>();
    @Schema(description = "可直接授权的 BUILTIN/CUSTOM 工具")
    private List<ToolOptionVO> standaloneTools = new ArrayList<>();
    @Schema(description = "可选 Skill")
    private List<SkillOptionVO> skills = new ArrayList<>();
    @Schema(description = "全部标签")
    private List<TagVO> tags = new ArrayList<>();
    @Schema(description = "模型厂商及各自的可选模型（当前内置 DeepSeek）")
    private List<ModelProviderVO> modelProviders = new ArrayList<>();
    @Schema(description = "默认模型厂商代码")
    private String defaultModelProvider;
    @Schema(description = "默认模型 ID")
    private String defaultModelName;
}
