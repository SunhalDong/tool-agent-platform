package com.unionbigdata.teaching.controller;

import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.IConversationService;
import com.unionbigdata.teaching.vo.MessageFeedbackVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 消息反馈接口（归属对话管理模块）。
 */
@Tag(name = "对话管理")
@RestController
@RequestMapping("/api/v2/message")
public class MessageController {

    private final IConversationService conversationService;

    public MessageController(IConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @Operation(summary = "对消息点赞/点踩/取消", description = "feedback：1 点赞，-1 点踩，null 取消反馈")
    @PutMapping("/{messageId}/feedback")
    public Result<Void> updateFeedback(@PathVariable Long messageId,
                                       @RequestBody(required = false) MessageFeedbackVO request) {
        conversationService.updateMessageFeedback(messageId, request);
        return Result.ok();
    }

}
