package com.unionbigdata.teaching.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.common.Result;
import com.unionbigdata.teaching.service.IConversationService;
import com.unionbigdata.teaching.vo.ChatRequestVO;
import com.unionbigdata.teaching.vo.ConversationCreateVO;
import com.unionbigdata.teaching.vo.ConversationDetailVO;
import com.unionbigdata.teaching.vo.ConversationTitleUpdateVO;
import com.unionbigdata.teaching.vo.ConversationVO;
import com.unionbigdata.teaching.vo.MessageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 对话管理模块：会话 CRUD、历史消息查询、流式对话与中止生成。
 */
@Tag(name = "对话管理")
@RestController
@RequestMapping("/api/v2/conversation")
public class ConversationController {

    private final IConversationService conversationService;

    public ConversationController(IConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @Operation(summary = "创建会话")
    @PostMapping
    public Result<ConversationVO> createConversation(@Valid @RequestBody ConversationCreateVO request) {
        return Result.ok(conversationService.createConversation(request));
    }

    @Operation(summary = "查询会话列表", description = "支持按 userId、agentId、status、title 关键字筛选并分页，按最近更新时间倒序")
    @GetMapping
    public Result<IPage<ConversationVO>> listConversations(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Long agentId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String keyword) {
        return Result.ok(conversationService.pageConversations(page, size, userId, agentId, status, keyword));
    }

    @Operation(summary = "获取会话详情", description = "返回会话信息及关联 Agent 的基础展示信息")
    @GetMapping("/{id}")
    public Result<ConversationDetailVO> getConversationDetail(@PathVariable Long id) {
        return Result.ok(conversationService.getConversationDetail(id));
    }

    @Operation(summary = "修改会话标题")
    @PutMapping("/{id}")
    public Result<Void> updateConversationTitle(@PathVariable Long id,
                                                @Valid @RequestBody ConversationTitleUpdateVO request) {
        conversationService.updateConversationTitle(id, request);
        return Result.ok();
    }

    @Operation(summary = "删除会话", description = "物理删除会话并级联删除该会话下所有历史消息")
    @DeleteMapping("/{id}")
    public Result<Boolean> deleteConversation(@PathVariable Long id) {
        return Result.ok(conversationService.deleteConversation(id));
    }

    @Operation(summary = "获取历史消息", description = "按 sequence 升序分页返回会话内历史消息，includeTool=false 时仅返回 TEXT 消息")
    @GetMapping("/{id}/message")
    public Result<IPage<MessageVO>> listMessages(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "50") long size,
            @RequestParam(defaultValue = "true") boolean includeTool) {
        return Result.ok(conversationService.pageMessages(id, page, size, includeTool));
    }

    @Operation(summary = "发送消息并流式返回", description = "请求体为 JSON，通过 SSE（text/event-stream）依次推送 start / delta / done（或 stopped / error）事件")
    @PostMapping(value = "/{id}/chat", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(@PathVariable Long id, @Valid @RequestBody ChatRequestVO request) {
        return conversationService.streamChat(id, request);
    }

    @Operation(summary = "中止正在生成的对话", description = "content 为 true 表示成功中止了正在进行的生成，false 表示当前无进行中的生成")
    @PostMapping("/{id}/stop")
    public Result<Boolean> stop(@PathVariable Long id) {
        return Result.ok(conversationService.stopGeneration(id));
    }

}
