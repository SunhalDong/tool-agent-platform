package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建会话入参。
 */
@Data
@Schema(description = "创建会话请求")
public class ConversationCreateVO {

    @NotNull(message = "agentId 不能为空")
    @Schema(description = "所属 Agent ID", example = "1")
    private Long agentId;

    @NotNull(message = "userId 不能为空")
    @Schema(description = "发起会话的用户 ID", example = "1")
    private Long userId;

    @Size(max = 200, message = "会话标题长度不能超过 200")
    @Schema(description = "会话标题（可选，不传默认“新对话”）", example = "新对话")
    private String title;

}

