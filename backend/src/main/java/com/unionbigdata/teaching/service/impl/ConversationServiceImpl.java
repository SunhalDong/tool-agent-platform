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
import com.unionbigdata.teaching.entity.AgentMcpEntity;
import com.unionbigdata.teaching.entity.AgentSkillEntity;
import com.unionbigdata.teaching.entity.AgentToolEntity;
import com.unionbigdata.teaching.entity.ConversationEntity;
import com.unionbigdata.teaching.entity.McpServerEntity;
import com.unionbigdata.teaching.entity.MessageEntity;
import com.unionbigdata.teaching.entity.SkillEntity;
import com.unionbigdata.teaching.entity.SysUserEntity;
import com.unionbigdata.teaching.entity.ToolEntity;
import com.unionbigdata.teaching.mapper.AgentMapper;
import com.unionbigdata.teaching.mapper.AgentMcpMapper;
import com.unionbigdata.teaching.mapper.AgentSkillMapper;
import com.unionbigdata.teaching.mapper.AgentToolMapper;
import com.unionbigdata.teaching.mapper.ConversationMapper;
import com.unionbigdata.teaching.mapper.McpServerMapper;
import com.unionbigdata.teaching.mapper.MessageMapper;
import com.unionbigdata.teaching.mapper.SkillMapper;
import com.unionbigdata.teaching.mapper.SysUserMapper;
import com.unionbigdata.teaching.mapper.ToolMapper;
import com.unionbigdata.teaching.mcp.IMcpClientService;
import com.unionbigdata.teaching.model.ResolvedModelConfig;
import com.unionbigdata.teaching.service.IConversationService;
import com.unionbigdata.teaching.service.IModelCatalogService;
import com.unionbigdata.teaching.vo.AgentSkillBindingVO;
import com.unionbigdata.teaching.vo.AgentToolBindingVO;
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
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 对话管理服务实现。
 */
@Service
public class ConversationServiceImpl implements IConversationService {

    private static final Logger log = LoggerFactory.getLogger(ConversationServiceImpl.class);
    private static final String DEFAULT_TITLE = "新对话";
    private static final long SSE_TIMEOUT_MS = 5 * 60 * 1000L;
    private static final int MAX_TOOL_CALLS_PER_TURN = 8;
    /** 回传给模型的单次工具结果最大字符数（避免 12306 等大 JSON 直接把上下文撑爆到上万 Token） */
    private static final int MAX_TOOL_RESULT_CHARS_FOR_MODEL = 8000;
    /** 历史消息上下文最大总字符预算（防止多轮超长回答堆叠诱发模型复读退化） */
    private static final int MAX_HISTORY_CHARS = 12000;
    /** 流式复读熔断阈值：同一子句在尾部连续/高频重复达到该次数时自动止损 */
    private static final int REPETITION_BREAKER_THRESHOLD = 4;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final AgentMapper agentMapper;
    private final AgentSkillMapper agentSkillMapper;
    private final SkillMapper skillMapper;
    private final AgentMcpMapper agentMcpMapper;
    private final AgentToolMapper agentToolMapper;
    private final McpServerMapper mcpServerMapper;
    private final ToolMapper toolMapper;
    private final IMcpClientService mcpClientService;
    private final SysUserMapper sysUserMapper;
    private final IModelCatalogService modelCatalogService;
    private final ObjectMapper objectMapper;

    /** 正在流式生成的会话注册表，用于 /stop 中止生成 */
    private final ConcurrentHashMap<Long, ActiveGeneration> activeGenerations = new ConcurrentHashMap<>();

    public ConversationServiceImpl(ConversationMapper conversationMapper,
            MessageMapper messageMapper,
            AgentMapper agentMapper,
            AgentSkillMapper agentSkillMapper,
            SkillMapper skillMapper,
            AgentMcpMapper agentMcpMapper,
            AgentToolMapper agentToolMapper,
            McpServerMapper mcpServerMapper,
            ToolMapper toolMapper,
            IMcpClientService mcpClientService,
            SysUserMapper sysUserMapper,
            IModelCatalogService modelCatalogService,
            ObjectMapper objectMapper) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.agentMapper = agentMapper;
        this.agentSkillMapper = agentSkillMapper;
        this.skillMapper = skillMapper;
        this.agentMcpMapper = agentMcpMapper;
        this.agentToolMapper = agentToolMapper;
        this.mcpServerMapper = mcpServerMapper;
        this.toolMapper = toolMapper;
        this.mcpClientService = mcpClientService;
        this.sysUserMapper = sysUserMapper;
        this.modelCatalogService = modelCatalogService;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ConversationVO createConversation(ConversationCreateVO request, Long currentUserId) {
        SysUserEntity user = sysUserMapper.selectById(currentUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "未登录或身份认证失败");
        }
        if (Integer.valueOf(0).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "用户已被禁用，userId=" + currentUserId);
        }

        AgentEntity agent = agentMapper.selectById(request.getAgentId());
        if (agent == null) {
            throw new BusinessException(ErrorCode.AGENT_NOT_FOUND, "Agent 不存在，agentId=" + request.getAgentId());
        }
        // 可见性校验：本人创建的 Agent，或已发布（status=1）且公开（is_public=1）的 Agent
        boolean visible = Objects.equals(agent.getUserId(), currentUserId)
                || (Integer.valueOf(1).equals(agent.getStatus())
                    && Integer.valueOf(1).equals(agent.getIsPublic()));
        if (!visible) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该智能体，agentId=" + request.getAgentId());
        }

        ConversationEntity entity = new ConversationEntity();
        entity.setAgentId(request.getAgentId());
        entity.setUserId(currentUserId);
        String title = request.getTitle();
        entity.setTitle(title != null && !title.isBlank() ? title.trim() : DEFAULT_TITLE);
        entity.setStatus(1);
        conversationMapper.insert(entity);

        // 回查以填充数据库生成的 created_at / updated_at
        return toVO(conversationMapper.selectById(entity.getId()));
    }

    @Override
    public IPage<ConversationVO> pageConversations(long page, long size,
            Long agentId, Integer status, String keyword, Long currentUserId) {
        LambdaQueryWrapper<ConversationEntity> wrapper = new LambdaQueryWrapper<ConversationEntity>()
                .eq(ConversationEntity::getUserId, currentUserId)
                .eq(agentId != null, ConversationEntity::getAgentId, agentId)
                .eq(status != null, ConversationEntity::getStatus, status)
                .like(keyword != null && !keyword.isBlank(), ConversationEntity::getTitle, keyword)
                .orderByDesc(ConversationEntity::getUpdatedAt)
                .orderByDesc(ConversationEntity::getId);
        Page<ConversationEntity> result = conversationMapper.selectPage(new Page<>(page, size), wrapper);
        return result.convert(this::toVO);
    }

    @Override
    public ConversationDetailVO getConversationDetail(Long id, Long currentUserId) {
        ConversationEntity entity = requireOwnedConversation(id, currentUserId);
        AgentEntity agent = agentMapper.selectById(entity.getAgentId());

        ConversationDetailVO detail = new ConversationDetailVO();
        copyBaseFields(entity, detail);
        if (agent != null) {
            detail.setAgentName(agent.getName());
            detail.setAgentAvatar(agent.getAvatar());
            detail.setOpeningMessage(agent.getOpeningMessage());
            detail.setSuggestedQuestions(parseStringList(agent.getSuggestedQuestions()));
            detail.setActiveSkills(toActiveSkillVOs(loadActiveAgentSkills(agent.getId())));
            detail.setActiveTools(toActiveToolVOs(loadActiveMcpTools(agent)));
        } else {
            detail.setActiveSkills(Collections.emptyList());
            detail.setActiveTools(Collections.emptyList());
        }
        return detail;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConversationTitle(Long id, ConversationTitleUpdateVO request, Long currentUserId) {
        requireOwnedConversation(id, currentUserId);
        LambdaUpdateWrapper<ConversationEntity> wrapper = new LambdaUpdateWrapper<ConversationEntity>()
                .eq(ConversationEntity::getId, id)
                .set(ConversationEntity::getTitle, request.getTitle().trim());
        conversationMapper.update(null, wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteConversation(Long id, Long currentUserId) {
        requireOwnedConversation(id, currentUserId);
        stopGenerationIfActive(id);
        // message 表外键已配置 ON DELETE CASCADE，删除会话自动级联删除历史消息
        return conversationMapper.deleteById(id) > 0;
    }

    @Override
    public IPage<MessageVO> pageMessages(Long conversationId, long page, long size, boolean includeTool,
                                         Long currentUserId) {
        requireOwnedConversation(conversationId, currentUserId);
        LambdaQueryWrapper<MessageEntity> wrapper = new LambdaQueryWrapper<MessageEntity>()
                .eq(MessageEntity::getConversationId, conversationId)
                .eq(!includeTool, MessageEntity::getMessageType, "TEXT")
                .orderByAsc(MessageEntity::getSequence);
        Page<MessageEntity> result = messageMapper.selectPage(new Page<>(page, size), wrapper);
        return result.convert(this::toMessageVO);
    }

    @Override
    public SseEmitter streamChat(Long conversationId, ChatRequestVO request, Long currentUserId) {
        ConversationEntity conversation = requireOwnedConversation(conversationId, currentUserId);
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
        ResolvedModelConfig resolvedModel = null;
        String provider = agent.getModelProvider() != null ? agent.getModelProvider().trim() : "";
        if (modelCatalogService.isKnownProvider(provider)) {
            String targetModel = (agent.getModelName() != null && !agent.getModelName().isBlank())
                    ? agent.getModelName().trim()
                    : modelCatalogService.defaultModelId(provider);
            resolvedModel = modelCatalogService.resolveForCall(provider, targetModel);
            baseUrl = resolvedModel.baseUrl();
            apiKey = resolvedModel.apiKey();
            modelName = resolvedModel.modelId();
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
            generation.nextSequence.set(userSeq + 1);

            // 2. 加载当前生效的 Skill 与 MCP 工具并组装上下文 Prompt
            List<SkillEntity> activeSkills = loadActiveAgentSkills(agent.getId());
            List<BoundMcpTool> activeMcpTools = loadActiveMcpTools(agent);
            List<ToolCallback> toolCallbacks = buildMcpToolCallbacks(activeMcpTools, generation);
            if (!activeMcpTools.isEmpty()) {
                log.info("对话加载已授权 MCP 工具: conversationId={}, agentId={}, toolCount={}, tools={}",
                        conversationId, agent.getId(), activeMcpTools.size(),
                        activeMcpTools.stream().map(bt -> bt.tool().getName()).toList());
            }

            List<Message> promptMessages = buildPromptMessages(
                    conversationId, agent, activeSkills, !activeMcpTools.isEmpty(), userSeq);
            OpenAiChatOptions options = buildChatOptions(agent, modelName, toolCallbacks, resolvedModel);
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

            // 3. 推送 start 事件（附带本轮实际生效的 Skill 与 MCP 工具列表）
            Map<String, Object> startPayload = new LinkedHashMap<>();
            startPayload.put("conversationId", conversationId);
            startPayload.put("userMessageId", userMsg.getId());
            startPayload.put("activeSkills", toActiveSkillVOs(activeSkills));
            startPayload.put("activeTools", toActiveToolVOs(activeMcpTools));
            sendSseEvent(emitter, "start", startPayload);

            // 3.5 首轮默认标题会话（含普通“新对话”与调试默认标题“调试：Agent名”）：异步提炼摘要标题并实时推送 title 事件
            String existingTitle = conversation.getTitle() == null ? "" : conversation.getTitle().trim();
            String defaultDebugTitle = "调试：" + (agent.getName() != null && !agent.getName().isBlank()
                    ? agent.getName().trim() : "Agent");
            boolean isDefaultTitle = existingTitle.isEmpty() || DEFAULT_TITLE.equals(existingTitle);
            boolean isDefaultDebugTitle = defaultDebugTitle.equals(existingTitle) || "调试：Agent".equals(existingTitle);
            if (userSeq == 1 && (isDefaultTitle || isDefaultDebugTitle)) {
                boolean isDeepSeekProvider = "deepseek".equalsIgnoreCase(provider);
                String firstUserText = request.getContent();
                String titlePrefix = isDefaultDebugTitle ? "调试：" : "";
                String expectedOldTitle = isDefaultDebugTitle ? existingTitle : null;
                CompletableFuture.runAsync(() -> autoGenerateConversationTitle(
                        generation, conversationId, firstUserText, openAiApi, modelName,
                        isDeepSeekProvider, titlePrefix, expectedOldTitle));
            }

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
    public boolean stopGeneration(Long conversationId, Long currentUserId) {
        requireOwnedConversation(conversationId, currentUserId);
        return stopGenerationIfActive(conversationId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMessageFeedback(Long messageId, MessageFeedbackVO request, Long currentUserId) {
        Integer feedback = request != null ? request.getFeedback() : null;
        if (feedback != null && feedback != 1 && feedback != -1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "feedback 仅支持 1（点赞）、-1（点踩）或 null（取消）");
        }
        MessageEntity message = messageMapper.selectById(messageId);
        if (message == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "消息不存在，messageId=" + messageId);
        }
        requireOwnedConversation(message.getConversationId(), currentUserId);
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
                String currentFull = generation.getFullContent();
                String trimmedOnLoop = detectAndTrimRepetitionLoop(currentFull);
                if (trimmedOnLoop != null) {
                    abortOnRepetitionLoop(generation, trimmedOnLoop);
                    return;
                }
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("content", delta);
                sendSseEvent(generation.emitter, "delta", payload);
            }
        }
    }

    /**
     * 检测模型流式输出是否陷入死循环复读（如反复重复同一句话）。
     * 若命中，返回裁剪掉重复尾巴后的干净内容；未命中返回 null。
     */
    private String detectAndTrimRepetitionLoop(String text) {
        if (text == null || text.length() < 120) {
            return null;
        }
        // 1. 精确连续尾部重复检测：相同 12~120 字片段在末尾连续出现 4 次
        int maxUnit = Math.min(120, text.length() / REPETITION_BREAKER_THRESHOLD);
        for (int unitLen = 12; unitLen <= maxUnit; unitLen++) {
            String unit = text.substring(text.length() - unitLen);
            if (unit.isBlank()) {
                continue;
            }
            int repeats = 1;
            int pos = text.length() - unitLen;
            while (pos - unitLen >= 0 && text.regionMatches(pos - unitLen, unit, 0, unitLen)) {
                repeats++;
                pos -= unitLen;
            }
            if (repeats >= REPETITION_BREAKER_THRESHOLD) {
                return text.substring(0, pos + unitLen).trim();
            }
        }

        // 2. 近似句式高频复读检测（兼容括号注释微调的交替复读）
        int windowStart = Math.max(0, text.length() - 900);
        String tail = text.substring(windowStart);
        String[] rawClauses = tail.split("[。！？!?\\n]+");
        Map<String, Integer> freq = new LinkedHashMap<>();
        List<String> recentNormalized = new ArrayList<>();
        for (String clause : rawClauses) {
            // 去除括号附注与空白，提取主干句
            String normalized = clause.replaceAll("[（(][^）)]{0,40}[）)]", "")
                    .replaceAll("[\\s,，、；;：:\"'`]+", "")
                    .trim();
            if (normalized.length() >= 10) {
                recentNormalized.add(normalized);
            }
        }
        int checkCount = Math.min(12, recentNormalized.size());
        String loopingCore = null;
        for (int i = recentNormalized.size() - checkCount; i < recentNormalized.size(); i++) {
            String key = recentNormalized.get(i);
            int count = freq.merge(key, 1, Integer::sum);
            if (count >= REPETITION_BREAKER_THRESHOLD) {
                loopingCore = key;
                break;
            }
        }
        if (loopingCore == null) {
            return null;
        }
        // 回退到该重复主干首次出现之后的位置截断
        String anchor = loopingCore.substring(0, Math.min(10, loopingCore.length()));
        int firstIdx = text.indexOf(anchor);
        if (firstIdx < 0) {
            return text.substring(0, Math.min(text.length(), 200)).trim();
        }
        int endOfFirstSentence = text.indexOf('。', firstIdx);
        int cutPos = endOfFirstSentence > firstIdx ? endOfFirstSentence + 1 : firstIdx + anchor.length();
        return text.substring(0, Math.min(cutPos, text.length())).trim();
    }

    private void abortOnRepetitionLoop(ActiveGeneration generation, String cleanPrefix) {
        if (!generation.stopped.compareAndSet(false, true)) {
            return;
        }
        log.warn("检测到模型输出陷入复读死循环，已自动熔断: conversationId={}, originalLen={}, trimmedLen={}",
                generation.conversationId, generation.getFullContent().length(), cleanPrefix.length());
        activeGenerations.remove(generation.conversationId, generation);
        if (generation.disposable != null && !generation.disposable.isDisposed()) {
            generation.disposable.dispose();
        }
        String finalContent = (cleanPrefix.isBlank() ? "" : cleanPrefix + "\n\n")
                + "（检测到模型输出出现重复循环，已自动中止；请补充更具体的指令或开启新对话继续。）";
        generation.setContent(finalContent);
        Long assistantMsgId = saveAssistantMessageIfNeeded(generation);
        int promptTokens = generation.promptTokens.get();
        int completionTokens = generation.completionTokens.get();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("conversationId", generation.conversationId);
        payload.put("messageId", assistantMsgId);
        payload.put("content", finalContent);
        payload.put("promptTokens", promptTokens);
        payload.put("completionTokens", completionTokens);
        payload.put("tokenUsage", promptTokens + completionTokens);
        sendSseEvent(generation.emitter, "done", payload);
        completeEmitterSafely(generation.emitter);
    }

    private void handleStreamComplete(ActiveGeneration generation) {
        if (generation.stopped.get()) {
            return;
        }
        activeGenerations.remove(generation.conversationId, generation);
        int promptTokens = generation.promptTokens.get();
        int completionTokens = generation.completionTokens.get();
        String fullContent = generation.getFullContent();

        // 若模型消耗了大量 completionTokens 却未输出正文（常见于思考链触发 max_tokens 截断），明确告知前端而非静默返回空内容
        if (fullContent.isEmpty() && completionTokens > 0) {
            log.warn("流式对话正文为空但消耗了 completionTokens={}, conversationId={}，疑似思考阶段触达 max_tokens 上限",
                    completionTokens, generation.conversationId);
            Map<String, Object> errPayload = new LinkedHashMap<>();
            errPayload.put("conversationId", generation.conversationId);
            errPayload.put("message", "模型思考过程已达到最大输出 Token 上限（未输出正文），请在 Agent 配置中调大 max_tokens 或关闭深度思考后重试");
            sendSseEvent(generation.emitter, "error", errPayload);
            completeEmitterSafely(generation.emitter);
            return;
        }

        Long assistantMsgId = saveAssistantMessageIfNeeded(generation);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("conversationId", generation.conversationId);
        payload.put("messageId", assistantMsgId);
        payload.put("content", fullContent);
        payload.put("promptTokens", promptTokens);
        payload.put("completionTokens", completionTokens);
        payload.put("tokenUsage", promptTokens + completionTokens);
        generation.completed.set(true);
        sendSseEvent(generation.emitter, "done", payload);
        completeEmitterSafely(generation.emitter);
    }

    private void handleStreamError(ActiveGeneration generation, Throwable error) {
        if (generation.stopped.get()) {
            return;
        }
        generation.completed.set(true);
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
        assistantMsg.setSequence(generation.nextSequence.getAndIncrement());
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

    private List<Message> buildPromptMessages(Long conversationId, AgentEntity agent,
                                              List<SkillEntity> activeSkills, boolean hasMcpTools,
                                              int maxSequenceInclusive) {
        List<Message> messages = new ArrayList<>();
        String systemPrompt = buildSystemPromptWithSkills(conversationId, agent, activeSkills, hasMcpTools);
        if (!systemPrompt.isBlank()) {
            messages.add(new SystemMessage(systemPrompt));
        }
        int rounds = agent.getHistoryRounds() != null ? agent.getHistoryRounds() : 10;
        // 历史轮数 * 2 + 当前刚写入的 1 条用户消息
        int limit = Math.max(1, rounds * 2 + 1);
        List<MessageEntity> recentDesc = messageMapper.selectList(new LambdaQueryWrapper<MessageEntity>()
                .eq(MessageEntity::getConversationId, conversationId)
                .eq(MessageEntity::getMessageType, "TEXT")
                .le(MessageEntity::getSequence, maxSequenceInclusive)
                .orderByDesc(MessageEntity::getSequence)
                .last("LIMIT " + limit));

        // 按总字符预算从最新往前保留上下文（至少保留当前最新用户消息，避免超长历史撑爆上下文诱发复读）
        List<MessageEntity> kept = new ArrayList<>();
        int totalChars = 0;
        for (MessageEntity msg : recentDesc) {
            if (msg.getContent() == null) {
                continue;
            }
            int len = msg.getContent().length();
            if (!kept.isEmpty() && totalChars + len > MAX_HISTORY_CHARS) {
                break;
            }
            kept.add(msg);
            totalChars += len;
        }
        Collections.reverse(kept);
        for (MessageEntity msg : kept) {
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

    private String buildSystemPromptWithSkills(Long conversationId, AgentEntity agent,
                                               List<SkillEntity> activeSkills, boolean hasMcpTools) {
        StringBuilder sb = new StringBuilder();
        if (agent.getSystemPrompt() != null && !agent.getSystemPrompt().isBlank()) {
            sb.append(agent.getSystemPrompt().trim());
        }

        if (!activeSkills.isEmpty()) {
            log.info("对话加载已挂载技能: conversationId={}, agentId={}, skillCount={}, skills={}",
                    conversationId, agent.getId(), activeSkills.size(),
                    activeSkills.stream().map(SkillEntity::getName).toList());
            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            sb.append("## 已挂载技能（Skills）\n");
            sb.append("当用户请求符合下列技能的适用场景时，请优先严格遵循对应技能指令执行：\n");
            for (int i = 0; i < activeSkills.size(); i++) {
                SkillEntity skill = activeSkills.get(i);
                sb.append("\n### ").append(i + 1).append(". ").append(skill.getName());
                if (skill.getVersion() != null && !skill.getVersion().isBlank()) {
                    sb.append(" (v").append(skill.getVersion().trim()).append(")");
                }
                sb.append('\n');
                if (skill.getDescription() != null && !skill.getDescription().isBlank()) {
                    sb.append("- 适用说明：").append(skill.getDescription().trim()).append('\n');
                }
                if (skill.getCompatibility() != null && !skill.getCompatibility().isBlank()) {
                    sb.append("- 环境要求：").append(skill.getCompatibility().trim()).append('\n');
                }
                if (skill.getExample() != null && !skill.getExample().isBlank()) {
                    sb.append("- 使用示例：").append(skill.getExample().trim()).append('\n');
                }
                if (skill.getContent() != null && !skill.getContent().isBlank()) {
                    sb.append("- 技能指令：\n").append(skill.getContent().trim()).append('\n');
                }
            }
        }

        if (hasMcpTools) {
            if (!sb.isEmpty()) {
                sb.append("\n\n");
            }
            sb.append("## 工具调用规范\n")
                    .append("1. 需要外部数据时请直接发起工具调用，不要在正文中反复声明“现在查询/重新查询”。\n")
                    .append("2. 拿到工具结果后直接汇总结论答复用户，严禁重复相同语句。");
        }
        return sb.toString();
    }

    private List<SkillEntity> loadActiveAgentSkills(Long agentId) {
        List<AgentSkillEntity> bindings = agentSkillMapper.selectList(new LambdaQueryWrapper<AgentSkillEntity>()
                .eq(AgentSkillEntity::getAgentId, agentId)
                .eq(AgentSkillEntity::getEnabled, 1)
                .orderByAsc(AgentSkillEntity::getSortOrder)
                .orderByAsc(AgentSkillEntity::getId));
        if (bindings.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> skillIds = bindings.stream()
                .map(AgentSkillEntity::getSkillId)
                .filter(Objects::nonNull)
                .toList();
        if (skillIds.isEmpty()) {
            return Collections.emptyList();
        }
        // 同时满足：Agent 绑定启用（agent_skill.enabled=1）+ Skill 全局启用（skill.status=1）+ 已发布
        Map<Long, SkillEntity> skillMap = skillMapper.selectByIds(skillIds).stream()
                .filter(s -> Integer.valueOf(1).equals(s.getStatus()))
                .filter(s -> s.getPublishedVersion() != null && !s.getPublishedVersion().isBlank())
                .collect(Collectors.toMap(SkillEntity::getId, Function.identity(), (a, b) -> a));

        List<SkillEntity> ordered = new ArrayList<>();
        for (AgentSkillEntity binding : bindings) {
            SkillEntity skill = skillMap.get(binding.getSkillId());
            if (skill != null) {
                ordered.add(skill);
            }
        }
        return ordered;
    }

    private List<AgentSkillBindingVO> toActiveSkillVOs(List<SkillEntity> skills) {
        if (skills == null || skills.isEmpty()) {
            return Collections.emptyList();
        }
        List<AgentSkillBindingVO> list = new ArrayList<>(skills.size());
        for (int i = 0; i < skills.size(); i++) {
            SkillEntity s = skills.get(i);
            AgentSkillBindingVO vo = new AgentSkillBindingVO();
            vo.setSkillId(s.getId());
            vo.setName(s.getName());
            vo.setDescription(s.getDescription());
            vo.setVersion(s.getVersion());
            vo.setEnabled(1);
            vo.setSortOrder(i);
            list.add(vo);
        }
        return list;
    }

    private List<BoundMcpTool> loadActiveMcpTools(AgentEntity agent) {
        if (agent == null || agent.getId() == null) {
            return Collections.emptyList();
        }
        Long agentId = agent.getId();
        // 1. 挂载关系看 agent_mcp，且服务必须启用（status = 1）并对该 Agent 拥有者可见（公开或本人创建）
        List<AgentMcpEntity> mcpLinks = agentMcpMapper.selectList(new LambdaQueryWrapper<AgentMcpEntity>()
                .eq(AgentMcpEntity::getAgentId, agentId));
        if (mcpLinks.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> serverIds = mcpLinks.stream()
                .map(AgentMcpEntity::getMcpServerId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (serverIds.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Long, McpServerEntity> activeServers = mcpServerMapper.selectByIds(serverIds).stream()
                .filter(s -> Integer.valueOf(1).equals(s.getStatus()))
                .filter(s -> Integer.valueOf(1).equals(s.getIsPublic())
                        || Objects.equals(s.getUserId(), agent.getUserId()))
                .collect(Collectors.toMap(McpServerEntity::getId, Function.identity(), (a, b) -> a));
        if (activeServers.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. 授权看 agent_tool 白名单（enabled = 1）
        List<AgentToolEntity> authLinks = agentToolMapper.selectList(new LambdaQueryWrapper<AgentToolEntity>()
                .eq(AgentToolEntity::getAgentId, agentId)
                .eq(AgentToolEntity::getEnabled, 1)
                .orderByAsc(AgentToolEntity::getId));
        if (authLinks.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> toolIds = authLinks.stream()
                .map(AgentToolEntity::getToolId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (toolIds.isEmpty()) {
            return Collections.emptyList();
        }

        // 3. 工具必须全局启用（tool.status = 1）且归属于已挂载的启用 MCP 服务
        Map<Long, ToolEntity> activeTools = toolMapper.selectByIds(toolIds).stream()
                .filter(t -> Integer.valueOf(1).equals(t.getStatus()))
                .filter(t -> "MCP".equalsIgnoreCase(t.getToolType()))
                .filter(t -> t.getMcpServerId() != null && activeServers.containsKey(t.getMcpServerId()))
                .collect(Collectors.toMap(ToolEntity::getId, Function.identity(), (a, b) -> a));

        List<BoundMcpTool> result = new ArrayList<>();
        for (AgentToolEntity link : authLinks) {
            ToolEntity tool = activeTools.get(link.getToolId());
            if (tool != null) {
                McpServerEntity server = activeServers.get(tool.getMcpServerId());
                if (server != null) {
                    result.add(new BoundMcpTool(tool, server));
                }
            }
        }
        return result;
    }

    private List<AgentToolBindingVO> toActiveToolVOs(List<BoundMcpTool> boundTools) {
        if (boundTools == null || boundTools.isEmpty()) {
            return Collections.emptyList();
        }
        List<AgentToolBindingVO> list = new ArrayList<>(boundTools.size());
        for (BoundMcpTool bt : boundTools) {
            ToolEntity t = bt.tool();
            AgentToolBindingVO vo = new AgentToolBindingVO();
            vo.setToolId(t.getId());
            vo.setToolCode(t.getToolCode());
            vo.setName(t.getName());
            vo.setDescription(t.getDescription());
            vo.setToolType(t.getToolType());
            vo.setMcpServerId(t.getMcpServerId());
            vo.setStatus(t.getStatus());
            vo.setEnabled(1);
            list.add(vo);
        }
        return list;
    }

    private List<ToolCallback> buildMcpToolCallbacks(List<BoundMcpTool> boundTools, ActiveGeneration generation) {
        if (boundTools == null || boundTools.isEmpty()) {
            return Collections.emptyList();
        }
        List<ToolCallback> callbacks = new ArrayList<>(boundTools.size());
        Set<String> usedNames = new HashSet<>();
        for (BoundMcpTool bt : boundTools) {
            ToolEntity tool = bt.tool();
            McpServerEntity server = bt.server();
            String mcpToolName = resolveMcpProtocolToolName(tool);
            String llmToolName = buildUniqueLlmToolName(mcpToolName, tool.getId(), usedNames);
            String description = (tool.getDescription() != null && !tool.getDescription().isBlank())
                    ? tool.getDescription().trim()
                    : mcpToolName;
            String inputSchema = normalizeInputSchema(tool.getInputSchema());

            ToolDefinition definition = ToolDefinition.builder()
                    .name(llmToolName)
                    .description(description)
                    .inputSchema(inputSchema)
                    .build();

            callbacks.add(new ToolCallback() {
                @Override
                public ToolDefinition getToolDefinition() {
                    return definition;
                }

                @Override
                public String call(String toolInput) {
                    return executeMcpToolCall(generation, server, tool, mcpToolName, toolInput);
                }
            });
        }
        return callbacks;
    }

    private String executeMcpToolCall(ActiveGeneration generation,
                                      McpServerEntity server,
                                      ToolEntity tool,
                                      String mcpToolName,
                                      String rawToolInput) {
        if (generation.stopped.get()) {
            return "{\"error\":\"对话已中止\"}";
        }
        if (generation.toolCallCount.incrementAndGet() > MAX_TOOL_CALLS_PER_TURN) {
            return "{\"error\":\"已超出单轮最大工具调用次数限制\"}";
        }

        String toolCallId = "call_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        Map<String, Object> argsMap = parseToolArgumentsMap(rawToolInput);
        String argsJson = toJsonOrDefault(argsMap, "{}");

        // 1. 落库并推送 TOOL_CALL（执行中）
        MessageEntity callMsg = new MessageEntity();
        callMsg.setConversationId(generation.conversationId);
        callMsg.setSequence(generation.nextSequence.getAndIncrement());
        callMsg.setRole("assistant");
        callMsg.setMessageType("TOOL_CALL");
        callMsg.setToolCallId(toolCallId);
        callMsg.setToolId(tool.getId());
        callMsg.setToolName(mcpToolName);
        callMsg.setToolArguments(argsJson);
        callMsg.setToolStatus(0);
        callMsg.setPromptTokens(0);
        callMsg.setCompletionTokens(0);
        messageMapper.insert(callMsg);
        sendSseEvent(generation.emitter, "tool_call", toMessageVO(callMsg));

        long startMs = System.currentTimeMillis();
        String resultContent = null;
        String errorMsg = null;
        int finalStatus = 1;
        try {
            resultContent = mcpClientService.callTool(server, mcpToolName, argsMap);
            toolMapper.update(null, new LambdaUpdateWrapper<ToolEntity>()
                    .eq(ToolEntity::getId, tool.getId())
                    .setSql("usage_count = usage_count + 1"));
        } catch (Exception e) {
            finalStatus = 2;
            errorMsg = e.getMessage() != null ? e.getMessage() : "MCP 工具执行失败";
            resultContent = "工具执行失败：" + errorMsg;
            log.warn("对话调用 MCP 工具失败: conversationId={}, tool={}, err={}",
                    generation.conversationId, mcpToolName, errorMsg);
        }
        long durationMs = Math.max(0L, System.currentTimeMillis() - startMs);

        // 2. 更新 TOOL_CALL 终态
        messageMapper.update(null, new LambdaUpdateWrapper<MessageEntity>()
                .eq(MessageEntity::getId, callMsg.getId())
                .set(MessageEntity::getToolStatus, finalStatus)
                .set(MessageEntity::getDurationMs, durationMs)
                .set(MessageEntity::getErrorMessage, errorMsg));

        // 3. 落库并推送 TOOL_RESULT
        MessageEntity resultMsg = new MessageEntity();
        resultMsg.setConversationId(generation.conversationId);
        resultMsg.setSequence(generation.nextSequence.getAndIncrement());
        resultMsg.setRole("tool");
        resultMsg.setMessageType("TOOL_RESULT");
        resultMsg.setContent(resultContent);
        resultMsg.setToolCallId(toolCallId);
        resultMsg.setToolId(tool.getId());
        resultMsg.setToolName(mcpToolName);
        resultMsg.setToolStatus(finalStatus);
        resultMsg.setErrorMessage(errorMsg);
        resultMsg.setDurationMs(durationMs);
        resultMsg.setPromptTokens(0);
        resultMsg.setCompletionTokens(0);
        messageMapper.insert(resultMsg);
        sendSseEvent(generation.emitter, "tool_result", toMessageVO(resultMsg));

        return truncateToolResultForModel(resultContent);
    }

    private String truncateToolResultForModel(String raw) {
        if (raw == null) {
            return "";
        }
        if (raw.length() <= MAX_TOOL_RESULT_CHARS_FOR_MODEL) {
            return raw;
        }
        return raw.substring(0, MAX_TOOL_RESULT_CHARS_FOR_MODEL)
                + "\n...(工具返回内容过长已截断，原始共 " + raw.length() + " 字符，请仅基于以上已返回内容直接作答)";
    }

    private String resolveMcpProtocolToolName(ToolEntity tool) {
        String code = tool.getToolCode();
        if (code != null && tool.getMcpServerId() != null) {
            String prefix = "mcp:" + tool.getMcpServerId() + ":";
            if (code.length() > prefix.length() && code.regionMatches(true, 0, prefix, 0, prefix.length())) {
                return code.substring(prefix.length());
            }
        }
        return tool.getName();
    }

    private String buildUniqueLlmToolName(String rawName, Long toolId, Set<String> usedNames) {
        String sanitized = (rawName == null ? "mcp_tool" : rawName).replaceAll("[^a-zA-Z0-9_-]", "_");
        if (sanitized.isBlank()) {
            sanitized = "mcp_tool_" + toolId;
        }
        if (sanitized.length() > 60) {
            sanitized = sanitized.substring(0, 60);
        }
        String candidate = sanitized;
        if (usedNames.contains(candidate)) {
            candidate = sanitized + "_" + toolId;
        }
        usedNames.add(candidate);
        return candidate;
    }

    private String normalizeInputSchema(String schema) {
        if (schema == null || schema.isBlank()) {
            return "{\"type\":\"object\",\"properties\":{}}";
        }
        try {
            JsonNode node = objectMapper.readTree(schema);
            if (node != null && node.isObject()) {
                return objectMapper.writeValueAsString(node);
            }
        } catch (Exception ignored) {
        }
        return "{\"type\":\"object\",\"properties\":{}}";
    }

    private Map<String, Object> parseToolArgumentsMap(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(raw, new TypeReference<>() {
            });
            return parsed != null ? parsed : Collections.emptyMap();
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private String toJsonOrDefault(Object value, String fallback) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private OpenAiChatOptions buildChatOptions(AgentEntity agent, String modelName, List<ToolCallback> toolCallbacks,
                                               ResolvedModelConfig resolvedModel) {
        boolean supportsThinking = resolvedModel != null && resolvedModel.supportsThinking();
        boolean deepThinking = supportsThinking && Integer.valueOf(1).equals(agent.getDeepThinking());

        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(modelName)
                .streamUsage(true);
        if (agent.getTemperature() != null) {
            builder.temperature(agent.getTemperature().doubleValue());
        }
        if (agent.getTopP() != null) {
            builder.topP(agent.getTopP().doubleValue());
        }
        Integer maxTokens = agent.getMaxTokens();
        if (maxTokens != null && maxTokens > 0) {
            // 开启深度思考时思考链也会占用 max_tokens，至少保留 4096 避免思考截断导致正文为空
            int effectiveMaxTokens = deepThinking ? Math.max(maxTokens, 4096) : maxTokens;
            builder.maxTokens(effectiveMaxTokens);
        }
        if (supportsThinking) {
            builder.extraBody(Map.of("thinking", Map.of("type", deepThinking ? "enabled" : "disabled")));
        }
        if (resolvedModel != null && resolvedModel.frequencyPenalty() != null) {
            // 温和的频率惩罚可有效抑制长上下文下“重复同一句话”的退化死循环
            builder.frequencyPenalty(resolvedModel.frequencyPenalty());
        }
        if (toolCallbacks != null && !toolCallbacks.isEmpty()) {
            builder.toolCallbacks(toolCallbacks);
            builder.internalToolExecutionEnabled(true);
        }
        return builder.build();
    }

    /**
     * 首轮对话异步提炼摘要标题（类似 Gemini 自动命名）：
     * 优先调用当前模型快速总结 6~16 字标题，失败时回退为首句精简摘要；
     * 仅在数据库标题仍为默认“新对话”时更新，避免覆盖用户手动重命名。
     */
    private void autoGenerateConversationTitle(ActiveGeneration generation,
                                               Long conversationId,
                                               String firstUserMessage,
                                               OpenAiApi openAiApi,
                                               String modelName,
                                               boolean isDeepSeek,
                                               String titlePrefix,
                                               String expectedOldTitle) {
        String generated = null;
        try {
            String snippet = firstUserMessage == null ? "" : firstUserMessage.trim();
            if (snippet.length() > 500) {
                snippet = snippet.substring(0, 500);
            }
            OpenAiChatOptions.Builder optBuilder = OpenAiChatOptions.builder()
                    .model(modelName)
                    .temperature(0.3)
                    .maxTokens(40);
            if (isDeepSeek) {
                optBuilder.extraBody(Map.of("thinking", Map.of("type", "disabled")));
            }
            OpenAiChatModel titleModel = OpenAiChatModel.builder()
                    .openAiApi(openAiApi)
                    .defaultOptions(optBuilder.build())
                    .build();
            List<Message> promptMsgs = List.of(
                    new SystemMessage("你是对话标题生成器。请根据用户的第一条消息提炼一个简短精准的对话标题："
                            + "6到16个字，与用户输入同语言，不要包含引号、书名号、冒号、句号、序号或任何解释，只直接输出标题本身。"),
                    new UserMessage(snippet)
            );
            ChatResponse resp = titleModel.call(new Prompt(promptMsgs, optBuilder.build()));
            if (resp != null && resp.getResult() != null && resp.getResult().getOutput() != null) {
                generated = sanitizeGeneratedTitle(resp.getResult().getOutput().getText());
            }
        } catch (Exception e) {
            log.debug("模型自动生成会话标题失败，回退至首句摘要: conversationId={}, err={}", conversationId, e.getMessage());
        }

        String summary = (generated != null && !generated.isBlank())
                ? generated
                : fallbackTitleFromContent(firstUserMessage);
        if (summary == null || summary.isBlank() || DEFAULT_TITLE.equals(summary)) {
            return;
        }
        String prefix = titlePrefix == null ? "" : titlePrefix;
        String finalTitle = prefix + summary;
        if (finalTitle.length() > 60) {
            finalTitle = finalTitle.substring(0, 60).trim();
        }

        try {
            LambdaUpdateWrapper<ConversationEntity> wrapper = new LambdaUpdateWrapper<ConversationEntity>()
                    .eq(ConversationEntity::getId, conversationId);
            if (expectedOldTitle != null && !expectedOldTitle.isBlank()) {
                wrapper.eq(ConversationEntity::getTitle, expectedOldTitle);
            } else {
                wrapper.and(w -> w.isNull(ConversationEntity::getTitle)
                        .or().eq(ConversationEntity::getTitle, "")
                        .or().eq(ConversationEntity::getTitle, DEFAULT_TITLE));
            }
            wrapper.set(ConversationEntity::getTitle, finalTitle);

            int updated = conversationMapper.update(null, wrapper);
            if (updated > 0) {
                log.info("已自动生成会话标题: conversationId={}, title={}", conversationId, finalTitle);
                if (!generation.stopped.get() && !generation.completed.get()) {
                    Map<String, Object> titlePayload = new LinkedHashMap<>();
                    titlePayload.put("conversationId", conversationId);
                    titlePayload.put("title", finalTitle);
                    sendSseEvent(generation.emitter, "title", titlePayload);
                }
            }
        } catch (Exception e) {
            log.warn("写入自动生成的会话标题失败: conversationId={}", conversationId, e);
        }
    }

    private String sanitizeGeneratedTitle(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String firstLine = raw.replace("\r", "\n").lines()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .findFirst()
                .orElse("");
        if (firstLine.isEmpty()) {
            return null;
        }
        String cleaned = firstLine
                .replaceAll("^(标题|对话标题|摘要|Title)\\s*[：:]\\s*", "")
                .replaceAll("^[\"'`「」『』《》【】\\[\\]()（）]+", "")
                .replaceAll("[\"'`「」『』《》【】\\[\\]()（）]+$", "")
                .replaceAll("[。！？!?.,，；;：:]+$", "")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > 30 ? cleaned.substring(0, 30).trim() : cleaned;
    }

    private String fallbackTitleFromContent(String content) {
        if (content == null || content.isBlank()) {
            return null;
        }
        String cleaned = content
                .replaceAll("```[\\s\\S]*?```", " ")
                .replaceAll("[#*>`]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() <= 18) {
            return cleaned;
        }
        return cleaned.substring(0, 18).trim() + "…";
    }

    private void sendSseEvent(SseEmitter emitter, String eventName, Object data) {
        synchronized (emitter) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(data, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                log.debug("SSE 推送失败（客户端可能已断开）: event={}, err={}", eventName, e.getMessage());
            }
        }
    }

    private void completeEmitterSafely(SseEmitter emitter) {
        synchronized (emitter) {
            try {
                emitter.complete();
            } catch (IllegalStateException ignored) {
                // 已关闭时忽略
            }
        }
    }

    private String readEnvOrProp(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            value = System.getProperty(key);
        }
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /** 校验会话存在且属于当前登录用户 */
    private ConversationEntity requireOwnedConversation(Long id, Long currentUserId) {
        ConversationEntity entity = requireExist(id);
        if (!Objects.equals(entity.getUserId(), currentUserId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该会话，id=" + id);
        }
        return entity;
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

    private record BoundMcpTool(ToolEntity tool, McpServerEntity server) {
    }

    private static final class ActiveGeneration {
        private final Long conversationId;
        private final SseEmitter emitter;
        private final StringBuilder contentBuffer = new StringBuilder();
        private final AtomicBoolean stopped = new AtomicBoolean(false);
        private final AtomicBoolean completed = new AtomicBoolean(false);
        private final AtomicBoolean saved = new AtomicBoolean(false);
        private final AtomicInteger promptTokens = new AtomicInteger(0);
        private final AtomicInteger completionTokens = new AtomicInteger(0);
        private final AtomicInteger nextSequence = new AtomicInteger(1);
        private final AtomicInteger toolCallCount = new AtomicInteger(0);
        private volatile Disposable disposable;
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

        private void setContent(String content) {
            synchronized (contentBuffer) {
                contentBuffer.setLength(0);
                if (content != null) {
                    contentBuffer.append(content);
                }
            }
        }

        private String getFullContent() {
            synchronized (contentBuffer) {
                return contentBuffer.toString();
            }
        }
    }

}
