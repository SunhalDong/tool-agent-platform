package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 会话详情 VO：在会话基础字段上附带所属 Agent 的展示信息（名称、头像、开场白、引导问题）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "会话详情")
public class ConversationDetailVO extends ConversationVO {

    @Schema(description = "所属 Agent 名称", example = "代码助手")
    private String agentName;

    @Schema(description = "所属 Agent 头像")
    private String agentAvatar;

    @Schema(description = "Agent 开场白")
    private String openingMessage;

    @Schema(description = "Agent 引导问题列表")
    private List<String> suggestedQuestions;

    @Schema(description = "当前实际生效的 Skill 列表（需同时满足 Agent 绑定启用、Skill 已发布且全局状态为启用）")
    private List<AgentSkillBindingVO> activeSkills;

    @Schema(description = "当前实际生效的 MCP 工具列表（需同时满足挂载 MCP 服务启用、工具白名单启用且工具全局启用）")
    private List<AgentToolBindingVO> activeTools;

}

