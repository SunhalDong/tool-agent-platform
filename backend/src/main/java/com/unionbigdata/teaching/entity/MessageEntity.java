package com.unionbigdata.teaching.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * message 对话消息及工具调用记录表。
 */
@Data
@TableName("message")
public class MessageEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long conversationId;

    private Integer sequence;

    /** system / user / assistant / tool */
    private String role;

    /** TEXT / TOOL_CALL / TOOL_RESULT */
    private String messageType;

    private String content;

    private String toolCallId;

    private Long toolId;

    private String toolName;

    /** JSON 字符串，输出 VO 时由 ObjectMapper 解析为 JsonNode */
    private String toolArguments;

    /** 工具调用状态：0执行中，1成功，2失败 */
    private Integer toolStatus;

    private String errorMessage;

    private Long durationMs;

    private Integer promptTokens;

    private Integer completionTokens;

    // token_usage 为数据库生成列（prompt_tokens + completion_tokens），按规范不在实体中映射

    /** 用户反馈：1点赞，-1点踩，null无 */
    private Integer feedback;

    @TableField(insertStrategy = FieldStrategy.NEVER, updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime createdAt;

}

