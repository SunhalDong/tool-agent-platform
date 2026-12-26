package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会话基础信息 VO。
 */
@Data
@Schema(description = "会话信息")
public class ConversationVO {

    @Schema(description = "会话 ID", example = "1")
    private Long id;

    @Schema(description = "所属 Agent ID", example = "1")
    private Long agentId;

    @Schema(description = "发起会话的用户 ID", example = "1")
    private Long userId;

    @Schema(description = "会话标题", example = "新对话")
    private String title;

    @Schema(description = "状态：0结束，1进行中", example = "1")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;

}

