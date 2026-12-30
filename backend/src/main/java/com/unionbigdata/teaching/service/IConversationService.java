package com.unionbigdata.teaching.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.unionbigdata.teaching.vo.ChatRequestVO;
import com.unionbigdata.teaching.vo.ConversationCreateVO;
import com.unionbigdata.teaching.vo.ConversationDetailVO;
import com.unionbigdata.teaching.vo.ConversationTitleUpdateVO;
import com.unionbigdata.teaching.vo.ConversationVO;
import com.unionbigdata.teaching.vo.MessageFeedbackVO;
import com.unionbigdata.teaching.vo.MessageVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 对话管理服务接口。
 * <p>
 * 负责会话的增删改查、历史消息查询、SSE 流式对话、中止生成以及消息反馈。
 * 所有方法都接收当前登录用户 ID（{@code currentUserId}），用于归属与可见性校验。
 */
public interface IConversationService {

    /**
     * 创建新会话，发起用户为当前登录用户。
     *
     * @param request       创建会话参数（agentId、可选标题）
     * @param currentUserId 当前登录用户 ID
     * @return 创建后的会话信息
     */
    ConversationVO createConversation(ConversationCreateVO request, Long currentUserId);

    /**
     * 分页查询当前登录用户的会话列表，按最近更新时间倒序排列。
     *
     * @param page          当前页码（从 1 开始）
     * @param size          每页条数
     * @param agentId       智能体 ID（可选）
     * @param status        会话状态：0 结束，1 进行中（可选）
     * @param keyword       标题模糊搜索关键字（可选）
     * @param currentUserId 当前登录用户 ID
     * @return 会话分页结果
     */
    IPage<ConversationVO> pageConversations(long page, long size, Long agentId, Integer status,
                                            String keyword, Long currentUserId);

    /**
     * 获取会话详情（包含所属 Agent 的名称、头像、开场白和引导问题）。
     *
     * @param id            会话 ID
     * @param currentUserId 当前登录用户 ID
     * @return 会话详情
     */
    ConversationDetailVO getConversationDetail(Long id, Long currentUserId);

    /**
     * 修改会话标题。
     *
     * @param id            会话 ID
     * @param request       新的会话标题
     * @param currentUserId 当前登录用户 ID
     */
    void updateConversationTitle(Long id, ConversationTitleUpdateVO request, Long currentUserId);

    /**
     * 删除会话；若当前正在流式生成则先中止，并通过外键级联删除历史消息。
     *
     * @param id            会话 ID
     * @param currentUserId 当前登录用户 ID
     * @return 是否成功删除了记录
     */
    boolean deleteConversation(Long id, Long currentUserId);

    /**
     * 分页获取会话历史消息，按 sequence 升序排列。
     *
     * @param conversationId 会话 ID
     * @param page           当前页码（从 1 开始）
     * @param size           每页条数
     * @param includeTool    是否包含工具调用与结果消息（TOOL_CALL / TOOL_RESULT）
     * @param currentUserId  当前登录用户 ID
     * @return 消息分页结果
     */
    IPage<MessageVO> pageMessages(Long conversationId, long page, long size, boolean includeTool,
                                  Long currentUserId);

    /**
     * 发送用户消息并通过 SSE 流式返回模型输出。
     * <p>
     * 事件类型：start / delta / done（正常结束）、stopped（主动中止）、error（异常）。
     *
     * @param conversationId 会话 ID
     * @param request        用户消息内容
     * @param currentUserId  当前登录用户 ID
     * @return SSE 发射器
     */
    SseEmitter streamChat(Long conversationId, ChatRequestVO request, Long currentUserId);

    /**
     * 中止指定会话正在进行的流式生成，并将已生成片段落库。
     *
     * @param conversationId 会话 ID
     * @param currentUserId  当前登录用户 ID
     * @return true 表示成功中止了正在进行的生成，false 表示当前无进行中的生成
     */
    boolean stopGeneration(Long conversationId, Long currentUserId);

    /**
     * 更新指定消息的用户反馈（点赞 / 点踩 / 取消）。
     *
     * @param messageId     消息 ID
     * @param request       反馈参数：1 点赞，-1 点踩，null 取消反馈
     * @param currentUserId 当前登录用户 ID
     */
    void updateMessageFeedback(Long messageId, MessageFeedbackVO request, Long currentUserId);

}
