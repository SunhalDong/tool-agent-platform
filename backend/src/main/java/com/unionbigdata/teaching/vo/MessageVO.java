package com.unionbigdata.teaching.vo;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对话历史消息 VO。
 */
@Data
@Schema(description = "对话消息")
public class MessageVO {

    @Schema(description = "消息 ID", example = "1")
    private Long id;

    @Schema(description = "所属会话 ID", example = "1")
    private Long conversationId;

    @Schema(description = "会话内消息顺序", example = "1")
    private Integer sequence;

    @Schema(description = "消息角色：system、user、assistant、tool", example = "user")
    private String role;

    @Schema(description = "消息类型：TEXT、TOOL_CALL、TOOL_RESULT", example = "TEXT")
    private String messageType;

    @Schema(description = "文本消息内容或工具返回内容")
    private String content;

    @Schema(description = "模型返回的工具调用 ID")
    private String toolCallId;

    @Schema(description = "关联 Tool ID")
    private Long toolId;

    @Schema(description = "工具名称快照")
    private String toolName;

    @Schema(description = "工具调用参数（JSON）")
    private JsonNode toolArguments;

    @Schema(description = "工具调用状态：0执行中，1成功，2失败")
    private Integer toolStatus;

    @Schema(description = "工具执行错误信息")
    private String errorMessage;

    @Schema(description = "工具执行耗时（毫秒）")
    private Long durationMs;

    @Schema(description = "输入 Token")
    private Integer promptTokens;

    @Schema(description = "输出 Token")
    private Integer completionTokens;

    @Schema(description = "总 Token 消耗")
    private Integer tokenUsage;

    @Schema(description = "用户反馈：1点赞，-1点踩，空为无")
    private Integer feedback;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

}

