package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改会话标题入参。
 */
@Data
@Schema(description = "修改会话标题请求")
public class ConversationTitleUpdateVO {

    @NotBlank(message = "会话标题不能为空")
    @Size(max = 200, message = "会话标题长度不能超过 200")
    @Schema(description = "新的会话标题", example = "MySQL 外键与约束排查")
    private String title;

}

