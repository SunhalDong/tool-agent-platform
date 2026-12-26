package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 发送对话消息入参。
 */
@Data
@Schema(description = "发送对话消息请求")
public class ChatRequestVO {

    @NotBlank(message = "消息内容不能为空")
    @Schema(description = "用户输入的消息内容", example = "你好，请介绍一下你自己")
    private String content;

}
