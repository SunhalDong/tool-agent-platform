package com.unionbigdata.teaching.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unionbigdata.teaching.common.BusinessException;
import com.unionbigdata.teaching.common.ErrorCode;
import com.unionbigdata.teaching.entity.AgentEntity;
import com.unionbigdata.teaching.entity.ConversationEntity;
import com.unionbigdata.teaching.entity.MessageEntity;
import com.unionbigdata.teaching.entity.SysUserEntity;
import com.unionbigdata.teaching.mapper.AgentMapper;
import com.unionbigdata.teaching.mapper.ConversationMapper;
import com.unionbigdata.teaching.mapper.MessageMapper;
import com.unionbigdata.teaching.mapper.SysUserMapper;
import com.unionbigdata.teaching.model.ResolvedModelConfig;
import com.unionbigdata.teaching.service.IConversationService;
import com.unionbigdata.teaching.service.IModelCatalogService;
import com.unionbigdata.teaching.vo.ChatRequestVO;
import com.unionbigdata.teaching.vo.ConversationCreateVO;
import com.unionbigdata.teaching.vo.ConversationDetailVO;
import com.unionbigdata.teaching.vo.ConversationTitleUpdateVO;
import com.unionbigdata.teaching.vo.ConversationVO;
import com.unionbigdata.teaching.vo.MessageFeedbackVO;
import com.unionbigdata.teaching.vo.MessageVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 对话管理服务实现。
 */
@Service
public class ConversationServiceImpl implements IConversationService {

    private static final Logger log = LoggerFactory.getLogger(ConversationServiceImpl.class);
    private static final String DEFAULT_TITLE = "新对话";
    private static final long SSE_TIMEOUT_MS = 5 * 60 * 1000L;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final AgentMapper agentMapper;
    private final SysUserMapper sysUserMapper;
    private final IModelCatalogService modelCatalogService;
    private final ObjectMapper objectMapper;

    /** 正在流式生成的会话注册表，用于 /stop 中止生成 */
    private final ConcurrentHashMap<Long, ActiveGeneration> activeGenerations = new ConcurrentHashMap<>();

    public ConversationServiceImpl(ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            AgentMapper agentMapper,
            SysUserMapper sysUserMapper,
            IModelCatalogService modelCatalogService,
            ObjectMapper objectMapper) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.agentMapper = agentMapper;
        this.sysUserMapper = sysUserMapper;
        this.modelCatalogService = modelCatalogService;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ConversationVO createConversation(ConversationCreateVO request) {
        SysUserEntity user = sysUserMapper.selectById(request.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "用户不存在，userId=" + request.getUserId());
        }
        if (Integer.valueOf(0).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "用户已被禁用，userId=" + request.getUserId());
        }

        AgentEntity agent = agentMapper.selectById(request.getAgentId());
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, "Agent 不存在，agentId=" + request.getAgentId());
        }
        // 可见性校验：本人创建的 Agent 或已发布（status=1）的 Agent 允许发起会话
        boolean visible = Objects.equals(agent.getUserId(), request.getUserId())
                || Integer.valueOf(1).equals(agent.getStatus());
        if (!visible) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该智能体，agentId=" + request.getAgentId());
        }

        ConversationEntity entity = new ConversationEntity();
        entity.setAgentId(request.getAgentId());
        entity.setUserId(request.getUserId());
        String title = request.getTitle();
        entity.setTitle(title != null && !title.isBlank() ? title.trim() : DEFAULT_TITLE);
        entity.setStatus(1);
        conversationMapper.insert(entity);

        // 回查以填充数据库生成的 created_at / updated_at
        return toVO(conversationMapper.selectById(entity.getId()));
    }

    @Override
    public IPage<ConversationVO> pageConversations(long page, long size,
            Long userId, Long agentId, Integer status, String keyword) {
        LambdaQueryWrapper<ConversationEntity> wrapper = new LambdaQueryWrapper<ConversationEntity>()
                .eq(userId != null, ConversationEntity::getUserId, userId)
                .eq(agentId != null, ConversationEntity::getAgentId, agentId)
                .eq(status != null, ConversationEntity::getStatus, status)
                .like(keyword != null && !keyword.isBlank(), ConversationEntity::getTitle, keyword)
                .orderByDesc(ConversationEntity::getUpdatedAt)
                .orderByDesc(ConversationEntity::getId);
        Page<ConversationEntity> result = conversationMapper.selectPage(new Page<>(page, size), wrapper);
        return result.convert(this::toVO);
    }

    @Override
    public ConversationDetailVO getConversationDetail(Long id) {
        ConversationEntity entity = requireExist(id);
        AgentEntity agent = agentMapper.selectById(entity.getAgentId());

        ConversationDetailVO detail = new ConversationDetailVO();
        copyBaseFields(entity, detail);
        if (agent != null) {
            detail.setAgentName(agent.getName());
            detail.setAgentAvatar(agent.getAvatar());
            detail.setOpeningMessage(agent.getOpeningMessage());
            detail.setSuggestedQuestions(parseStringList(agent.getSuggestedQuestions()));
        }
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConversationTitle(Long id, ConversationTitleUpdateVO request) {
        requireExist(id);
        LambdaUpdateWrapper<ConversationEntity> wrapper = new LambdaUpdateWrapper<ConversationEntity>()
                .eq(ConversationEntity::getId, id)
                .set(ConversationEntity::getTitle, request.getTitle().trim());
        conversationMapper.update(null, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteConversation(Long id) {
        // 如果该会话正在流式生成，先中止
        stopGenerationIfActive(id);
        // message 表外键已配置 ON DELETE CASCADE，删除会话自动级联删除历史消息
        return conversationMapper.deleteById(id) > 0;
    }

    @Override
    public IPage<MessageVO> pageMessages(Long conversationId, long page, long size, boolean includeTool) {
        requireExist(conversationId);
        LambdaQueryWrapper<MessageEntity> wrapper = new LambdaQueryWrapper<MessageEntity>()
                .eq(MessageEntity::getConversationId, conversationId)
                .eq(!includeTool, MessageEntity::getMessageType, "TEXT")
                .orderByAsc(MessageEntity::getSequence);
        Page<MessageEntity> result = messageMapper.selectPage(new Page<>(page, size), wrapper);
        return result.convert(this::toMessageVO);
    }

    @Override
    public SseEmitter streamChat(Long conversationId, ChatRequestVO request) {
        ConversationEntity conversation = requireExist(conversationId);
        if (Integer.valueOf(0).equals(conversation.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该会话已结束，无法继续发送消息，id=" + conversationId);
        }

        AgentEntity agent = agentMapper.selectById(conversation.getAgentId());
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, "Agent 不存在，agentId=" + conversation.getAgentId());
        }

        // 解析模型调用配置（未配置时在建立 SSE 前直接抛业务异常）
        String baseUrl;
        String apiKey;
        String modelName;
        String provider = agent.getModelProvider() != null ? agent.getModelProvider().trim() : "";
        if ("deepseek".equalsIgnoreCase(provider)) {
            String targetModel = (agent.getModelName() != null && !agent.getModelName().isBlank())
                    ? agent.getModelName().trim()
                    : modelCatalogService.defaultModelId("deepseek");
            ResolvedModelConfig resolved = modelCatalogService.resolveForCall("deepseek", targetModel);
            baseUrl = resolved.baseUrl();
            apiKey = resolved.apiKey();
            modelName = resolved.modelId();
        } else {
            baseUrl = readEnvOrProp("MODEL_BASE_URL");
            apiKey = readEnvOrProp("MODEL_API_KEY");
            modelName = (agent.getModelName() != null && !agent.getModelName().isBlank())
                    ? agent.getModelName().trim()
                    : readEnvOrProp("MODEL_ID");
            if (baseUrl == null || apiKey == null) {
                throw new BusinessException(ErrorCode.MODEL_NOT_CONFIGURED,
                        "未配置大模型环境变量 MODEL_BASE_URL 或 MODEL_API_KEY");
            }
            if (modelName == null) {
                throw new BusinessException(ErrorCode.MODEL_NOT_CONFIGURED,
                        "未配置模型标识 MODEL_ID，且智能体未指定 model_name");
            }
        }

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        ActiveGeneration generation = new ActiveGeneration(conversationId, emitter);
        if (activeGenerations.putIfAbsent(conversationId, generation) != null) {
            throw new BusinessException(ErrorCode.CONFLICT, "当前会话正在生成中，请先中止或等待完成");
        }

        try {
            // 1. 持久化用户消息
            int userSeq = nextSequence(conversationId);
            MessageEntity userMsg = new MessageEntity();
            userMsg.setConversationId(conversationId);
            userMsg.setSequence(userSeq);
            userMsg.setRole("user");
            userMsg.setMessageType("TEXT");
            userMsg.setContent(request.getContent());
            userMsg.setPromptTokens(0);
            userMsg.setCompletionTokens(0);
            messageMapper.insert(userMsg);
            generation.assistantSequence = userSeq + 1;

            // 2. 组装上下文 Prompt（系统提示词 + 最近 N 轮历史消息 + 当前用户消息）
            List<Message> promptMessages = buildPromptMessages(conversationId, agent, userSeq);
            OpenAiChatOptions options = buildChatOptions(agent, modelName);
            String normalizedBaseUrl = baseUrl.replaceAll("/+$", "");
            OpenAiApi.Builder apiBuilder = OpenAiApi.builder()
                    .baseUrl(normalizedBaseUrl)
                    .apiKey(apiKey);
            // 兼容用户将 MODEL_BASE_URL 配成带版本号（如 .../v1）或 .../v1beta/openai 的地址，避免拼出重复的 /v1/chat/completions
            if (normalizedBaseUrl.matches(".*/v\\d+[a-zA-Z0-9_-]*(/openai)?$")
                    || normalizedBaseUrl.endsWith("/openai")) {
                apiBuilder.completionsPath("/chat/completions");
            }
            OpenAiApi openAiApi = apiBuilder.build();
            OpenAiChatModel chatModel = OpenAiChatModel.builder()
                    .openAiApi(openAiApi)
                    .defaultOptions(options)
                    .build();

            // 3. 推送 start 事件
            Map<String, Object> startPayload = new LinkedHashMap<>();
            startPayload.put("conversationId", conversationId);
            startPayload.put("userMessageId", userMsg.getId());
            sendSseEvent(emitter, "start", startPayload);

            // 4. 订阅流式响应
            Disposable disposable = chatModel.stream(new Prompt(promptMessages, options))
                    .subscribe(
                            chunk -> handleStreamChunk(generation, chunk),
                            error -> handleStreamError(generation, error),
                            () -> handleStreamComplete(generation)
                    );
            generation.disposable = disposable;

            // 客户端断开或超时时回收流
            emitter.onCompletion(() -> cleanupGeneration(generation, false));
            emitter.onTimeout(() -> cleanupGeneration(generation, true));
            emitter.onError(ex -> cleanupGeneration(generation, true));

            return emitter;
        } catch (RuntimeException e) {
            activeGenerations.remove(conversationId, generation);
            throw e;
        }
    }

    @Override
    public boolean stopGeneration(Long conversationId) {
        requireExist(conversationId);
        return stopGenerationIfActive(conversationId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMessageFeedback(Long messageId, MessageFeedbackVO request) {
        Integer feedback = request != null ? request.getFeedback() : null;
        if (feedback != null && feedback != 1 && feedback != -1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "feedback 仅支持 1（点赞）、-1（点踩）或 null（取消）");
        }
        MessageEntity message = messageMapper.selectById(messageId);
        if (message == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "消息不存在，messageId=" + messageId);
        }
        LambdaUpdateWrapper<MessageEntity> wrapper = new LambdaUpdateWrapper<MessageEntity>()
                .eq(MessageEntity::getId, messageId)
                .set(MessageEntity::getFeedback, feedback);
        messageMapper.update(null, wrapper);
    }

    private boolean stopGenerationIfActive(Long conversationId) {
        ActiveGeneration generation = activeGenerations.remove(conversationId);
        if (generation == null) {
            return false;
        }
        generation.stopped.set(true);
        if (generation.disposable != null && !generation.disposable.isDisposed()) {
            generation.disposable.dispose();
        }
        Long assistantMsgId = saveAssistantMessageIfNeeded(generation);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("conversationId", conversationId);
        payload.put("messageId", assistantMsgId);
        payload.put("content", generation.getFullContent());
        payload.put("stopped", true);
        sendSseEvent(generation.emitter, "stopped", payload);
        completeEmitterSafely(generation.emitter);
        return true;
    }

    private void handleStreamChunk(ActiveGeneration generation, ChatResponse chunk) {
        if (generation.stopped.get() || chunk == null) {
            return;
        }
        if (chunk.getMetadata() != null && chunk.getMetadata().getUsage() != null) {
            Usage usage = chunk.getMetadata().getUsage();
            if (usage.getPromptTokens() != null && usage.getPromptTokens() > 0) {
                generation.promptTokens.set(usage.getPromptTokens());
            }
            if (usage.getCompletionTokens() != null && usage.getCompletionTokens() > 0) {
                generation.completionTokens.set(usage.getCompletionTokens());
            }
        }
        if (chunk.getResult() != null && chunk.getResult().getOutput() != null) {
            String delta = chunk.getResult().getOutput().getText();
            if (delta != null && !delta.isEmpty()) {
                generation.appendContent(delta);
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("content", delta);
                sendSseEvent(generation.emitter, "delta", payload);
            }
        }
    }

    private void handleStreamComplete(ActiveGeneration generation) {
        if (generation.stopped.get()) {
            return;
        }
        activeGenerations.remove(generation.conversationId, generation);
        Long assistantMsgId = saveAssistantMessageIfNeeded(generation);
        int promptTokens = generation.promptTokens.get();
        int completionTokens = generation.completionTokens.get();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("conversationId", generation.conversationId);
        payload.put("messageId", assistantMsgId);
        payload.put("content", generation.getFullContent());
        payload.put("promptTokens", promptTokens);
        payload.put("completionTokens", completionTokens);
        payload.put("tokenUsage", promptTokens + completionTokens);
        sendSseEvent(generation.emitter, "done", payload);
        completeEmitterSafely(generation.emitter);
    }

    private void handleStreamError(ActiveGeneration generation, Throwable error) {
        if (generation.stopped.get()) {
            return;
        }
        log.error("流式对话异常, conversationId={}", generation.conversationId, error);
        activeGenerations.remove(generation.conversationId, generation);
        saveAssistantMessageIfNeeded(generation);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("conversationId", generation.conversationId);
        payload.put("message", error.getMessage() != null ? error.getMessage() : "模型调用失败");
        sendSseEvent(generation.emitter, "error", payload);
        completeEmitterSafely(generation.emitter);
    }

    private void cleanupGeneration(ActiveGeneration generation, boolean cancelStream) {
        activeGenerations.remove(generation.conversationId, generation);
        if (cancelStream) {
            generation.stopped.set(true);
            if (generation.disposable != null && !generation.disposable.isDisposed()) {
                generation.disposable.dispose();
            }
            saveAssistantMessageIfNeeded(generation);
        }
    }

    /** 确保每轮生成最多落库一次助手消息 */
    private Long saveAssistantMessageIfNeeded(ActiveGeneration generation) {
        if (!generation.saved.compareAndSet(false, true)) {
            return generation.savedMessageId;
        }
        String content = generation.getFullContent();
        if (content.isEmpty()) {
            return null;
        }
        MessageEntity assistantMsg = new MessageEntity();
        assistantMsg.setConversationId(generation.conversationId);
        assistantMsg.setSequence(generation.assistantSequence);
        assistantMsg.setRole("assistant");
        assistantMsg.setMessageType("TEXT");
        assistantMsg.setContent(content);
        assistantMsg.setPromptTokens(Math.max(0, generation.promptTokens.get()));
        assistantMsg.setCompletionTokens(Math.max(0, generation.completionTokens.get()));
        messageMapper.insert(assistantMsg);
        generation.savedMessageId = assistantMsg.getId();
        return assistantMsg.getId();
    }

    private int nextSequence(Long conversationId) {
        MessageEntity last = messageMapper.selectOne(new LambdaQueryWrapper<MessageEntity>()
                .eq(MessageEntity::getConversationId, conversationId)
                .orderByDesc(MessageEntity::getSequence)
                .last("LIMIT 1"));
        return last == null ? 1 : last.getSequence() + 1;
    }

    private List<Message> buildPromptMessages(Long conversationId, AgentEntity agent, int maxSequenceInclusive) {
        List<Message> messages = new ArrayList<>();
        if (agent.getSystemPrompt() != null && !agent.getSystemPrompt().isBlank()) {
            messages.add(new SystemMessage(agent.getSystemPrompt()));
        }
        int rounds = agent.getHistoryRounds() != null ? agent.getHistoryRounds() : 10;
        // 历史轮数 * 2 + 当前刚写入的 1 条用户消息
        int limit = Math.max(1, rounds * 2 + 1);
        List<MessageEntity> recent = messageMapper.selectList(new LambdaQueryWrapper<MessageEntity>()
                .eq(MessageEntity::getConversationId, conversationId)
                .eq(MessageEntity::getMessageType, "TEXT")
                .le(MessageEntity::getSequence, maxSequenceInclusive)
                .orderByDesc(MessageEntity::getSequence)
                .last("LIMIT " + limit));
        Collections.reverse(recent);
        for (MessageEntity msg : recent) {
            if (msg.getContent() == null) {
                continue;
            }
            switch (msg.getRole()) {
                case "system" -> messages.add(new SystemMessage(msg.getContent()));
                case "assistant" -> messages.add(new AssistantMessage(msg.getContent()));
                case "user" -> messages.add(new UserMessage(msg.getContent()));
                default -> {
                    // tool 消息暂不拼入纯文本上下文
                }
            }
        }
        return messages;
    }

    private OpenAiChatOptions buildChatOptions(AgentEntity agent, String modelName) {
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(modelName)
                .streamUsage(true);
        if (agent.getTemperature() != null) {
            builder.temperature(agent.getTemperature().doubleValue());
        }
        if (agent.getTopP() != null) {
            builder.topP(agent.getTopP().doubleValue());
        }
        if (agent.getMaxTokens() != null && agent.getMaxTokens() > 0) {
            builder.maxTokens(agent.getMaxTokens());
        }
        return builder.build();
    }

    private void sendSseEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(eventName)
                    .data(data, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException e) {
            log.debug("SSE 推送失败（客户端可能已断开）: event={}, err={}", eventName, e.getMessage());
        }
    }

    private void completeEmitterSafely(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (IllegalStateException ignored) {
            // 已关闭时忽略
        }
    }

    private String readEnvOrProp(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            value = System.getProperty(key);
        }
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private ConversationEntity requireExist(Long id) {
        ConversationEntity entity = conversationMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在，id=" + id);
        }
        return entity;
    }

    private ConversationVO toVO(ConversationEntity entity) {
        ConversationVO vo = new ConversationVO();
        copyBaseFields(entity, vo);
        return vo;
    }

    private void copyBaseFields(ConversationEntity entity, ConversationVO vo) {
        vo.setId(entity.getId());
        vo.setAgentId(entity.getAgentId());
        vo.setUserId(entity.getUserId());
        vo.setTitle(entity.getTitle());
        vo.setStatus(entity.getStatus());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
    }

    private MessageVO toMessageVO(MessageEntity entity) {
        MessageVO vo = new MessageVO();
        vo.setId(entity.getId());
        vo.setConversationId(entity.getConversationId());
        vo.setSequence(entity.getSequence());
        vo.setRole(entity.getRole());
        vo.setMessageType(entity.getMessageType());
        vo.setContent(entity.getContent());
        vo.setToolCallId(entity.getToolCallId());
        vo.setToolId(entity.getToolId());
        vo.setToolName(entity.getToolName());
        vo.setToolArguments(parseJsonNode(entity.getToolArguments()));
        vo.setToolStatus(entity.getToolStatus());
        vo.setErrorMessage(entity.getErrorMessage());
        vo.setDurationMs(entity.getDurationMs());
        int promptTokens = entity.getPromptTokens() != null ? entity.getPromptTokens() : 0;
        int completionTokens = entity.getCompletionTokens() != null ? entity.getCompletionTokens() : 0;
        vo.setPromptTokens(promptTokens);
        vo.setCompletionTokens(completionTokens);
        vo.setTokenUsage(promptTokens + completionTokens);
        vo.setFeedback(entity.getFeedback());
        vo.setCreatedAt(entity.getCreatedAt());
        return vo;
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private JsonNode parseJsonNode(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            return null;
        }
    }

    private static final class ActiveGeneration {
        private final Long conversationId;
        private final SseEmitter emitter;
        private final StringBuilder contentBuffer = new StringBuilder();
        private final AtomicBoolean stopped = new AtomicBoolean(false);
        private final AtomicBoolean saved = new AtomicBoolean(false);
        private final AtomicInteger promptTokens = new AtomicInteger(0);
        private final AtomicInteger completionTokens = new AtomicInteger(0);
        private volatile Disposable disposable;
        private volatile int assistantSequence;
        private volatile Long savedMessageId;

        private ActiveGeneration(Long conversationId, SseEmitter emitter) {
            this.conversationId = conversationId;
            this.emitter = emitter;
        }

        private void appendContent(String delta) {
            synchronized (contentBuffer) {
                contentBuffer.append(delta);
            }
        }

        private String getFullContent() {
            synchronized (contentBuffer) {
                return contentBuffer.toString();
            }
        }
    }

}
