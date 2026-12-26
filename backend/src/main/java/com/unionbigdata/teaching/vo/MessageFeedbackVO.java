package com.unionbigdata.teaching.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 消息点赞/点踩/取消反馈入参。
 */
@Data
@Schema(description = "消息反馈请求")
public class MessageFeedbackVO {

    @Schema(description = "用户反馈：1点赞，-1点踩，null取消反馈", example = "1")
    private Integer feedback;

}
