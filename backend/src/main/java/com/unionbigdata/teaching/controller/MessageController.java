package com.unionbigdata.teaching.controller;

import com.unionbigdata.teaching.common.CurrentUserSupport;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.IConversationService;
import com.unionbigdata.teaching.vo.MessageFeedbackVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
    private final CurrentUserSupport currentUserSupport;

    public MessageController(IConversationService conversationService,
                             CurrentUserSupport currentUserSupport) {
        this.conversationService = conversationService;
        this.currentUserSupport = currentUserSupport;
    }

    @Operation(summary = "对消息点赞/点踩/取消", description = "feedback：1 点赞，-1 点踩，null 取消反馈；仅允许操作本人会话内的消息")
    @PutMapping("/{messageId}/feedback")
    public Result<Void> updateFeedback(@PathVariable Long messageId,
                                       @RequestBody(required = false) MessageFeedbackVO request,
                                       HttpServletRequest httpRequest) {
        Long userId = currentUserSupport.requireUserId(httpRequest);
        conversationService.updateMessageFeedback(messageId, request, userId);
        return Result.ok();
    }

}
