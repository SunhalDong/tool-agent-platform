<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  createConversation,
  deleteConversation,
  getConversationDetail,
  listConversations,
  listMessages,
  stopGeneration,
  streamChat,
  updateConversationTitle,
  updateMessageFeedback,
  type ConversationDetailVO,
  type ConversationVO,
  type MessageVO,
} from '@/api/conversation'

const PAGE_SIZE = 20
const route = useRoute()

function presetAgentId(): number | null {
  const raw = route.query.agentId
  const value = Array.isArray(raw) ? raw[0] : raw
  if (typeof value !== 'string' || !value.trim()) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null
}

const TOOL_STATUS_MAP: Record<number, { text: string; type: 'primary' | 'success' | 'danger' }> = {
  0: { text: '执行中', type: 'primary' },
  1: { text: '成功', type: 'success' },
  2: { text: '失败', type: 'danger' },
}

// 会话列表状态
const conversations = ref<ConversationVO[]>([])
const listLoading = ref(false)
const page = ref(1)
const total = ref(0)
const keyword = ref('')
const filterUserId = ref<number | undefined>(undefined)

// 当前会话与消息状态
const activeId = ref<number | null>(null)
const detail = ref<ConversationDetailVO | null>(null)
const messages = ref<MessageVO[]>([])
const msgLoading = ref(false)
const includeTool = ref(true)

// 输入与流式状态
const inputValue = ref('')
const streaming = ref(false)
let abortController: AbortController | null = null
const messagesContainerRef = ref<HTMLElement | null>(null)

// 新建会话弹窗
const createVisible = ref(false)
const createSubmitting = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive({
  agentId: 1,
  userId: 1,
  title: '',
})
const createRules: FormRules = {
  agentId: [{ required: true, message: '请输入 agentId', trigger: 'blur' }],
  userId: [{ required: true, message: '请输入 userId', trigger: 'blur' }],
  title: [{ max: 200, message: '标题长度不能超过 200', trigger: 'blur' }],
}

// 修改标题弹窗
const renameVisible = ref(false)
const renameSubmitting = ref(false)
const renameTargetId = ref<number | null>(null)
const renameFormRef = ref<FormInstance>()
const renameForm = reactive({
  title: '',
})
const renameRules: FormRules = {
  title: [
    { required: true, whitespace: true, message: '请输入会话标题', trigger: 'blur' },
    { max: 200, message: '标题长度不能超过 200', trigger: 'blur' },
  ],
}

function formatTime(value?: string): string {
  if (!value) return ''
  return String(value).replace('T', ' ').slice(0, 16)
}

function formatJson(value: unknown): string {
  try {
    return JSON.stringify(value, null, 2)
  } catch {
    return String(value)
  }
}

async function scrollToBottom() {
  await nextTick()
  const el = messagesContainerRef.value
  if (el) {
    el.scrollTop = el.scrollHeight
  }
}

// 查询会话列表
async function fetchConversations(targetPage = page.value) {
  listLoading.value = true
  try {
    const res = await listConversations({
      page: targetPage,
      size: PAGE_SIZE,
      keyword: keyword.value.trim() || undefined,
      userId: filterUserId.value,
    })
    conversations.value = res?.records || []
    total.value = res?.total || 0
    page.value = res?.current || targetPage
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '加载会话列表失败')
  } finally {
    listLoading.value = false
  }
}

// 查询会话详情 + 历史消息
async function fetchActiveConversation(id: number | null, showTool = includeTool.value) {
  if (!id) {
    detail.value = null
    messages.value = []
    return
  }
  msgLoading.value = true
  try {
    const [detailRes, msgRes] = await Promise.all([
      getConversationDetail(id),
      listMessages(id, { page: 1, size: 200, includeTool: showTool }),
    ])
    detail.value = detailRes || null
    messages.value = msgRes?.records || []
    await scrollToBottom()
  } catch (err) {
    detail.value = null
    messages.value = []
    ElMessage.error(err instanceof Error ? err.message : '加载会话详情失败')
  } finally {
    msgLoading.value = false
  }
}

function handleSelectConversation(id: number) {
  if (streaming.value && id !== activeId.value) {
    ElMessage.warning('当前会话正在生成中，请先停止生成')
    return
  }
  activeId.value = id
  fetchActiveConversation(id, includeTool.value)
}

function handleToggleIncludeTool(val: string | number | boolean) {
  const checked = Boolean(val)
  includeTool.value = checked
  if (activeId.value) {
    fetchActiveConversation(activeId.value, checked)
  }
}

function openCreateDialog() {
  createForm.agentId = presetAgentId() ?? 1
  createForm.userId = filterUserId.value ?? 1
  createForm.title = ''
  createVisible.value = true
}

async function handleCreateSubmit() {
  const form = createFormRef.value
  if (!form) return
  try {
    await form.validate()
  } catch {
    return
  }
  createSubmitting.value = true
  try {
    const created = await createConversation({
      agentId: createForm.agentId,
      userId: createForm.userId,
      title: createForm.title.trim() || undefined,
    })
    ElMessage.success('会话创建成功')
    createVisible.value = false
    await fetchConversations(1)
    if (created?.id) {
      activeId.value = created.id
      await fetchActiveConversation(created.id, includeTool.value)
    }
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '创建会话失败')
  } finally {
    createSubmitting.value = false
  }
}

function openRenameDialog(id: number, currentTitle: string | null) {
  renameTargetId.value = id
  renameForm.title = currentTitle || ''
  renameVisible.value = true
}

async function handleRenameSubmit() {
  const form = renameFormRef.value
  if (!form || renameTargetId.value === null) return
  try {
    await form.validate()
  } catch {
    return
  }
  renameSubmitting.value = true
  try {
    const newTitle = renameForm.title.trim()
    await updateConversationTitle(renameTargetId.value, newTitle)
    ElMessage.success('标题已更新')
    renameVisible.value = false
    if (activeId.value === renameTargetId.value && detail.value) {
      detail.value = { ...detail.value, title: newTitle }
    }
    await fetchConversations(page.value)
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '修改标题失败')
  } finally {
    renameSubmitting.value = false
  }
}

async function handleDelete(id: number) {
  try {
    await ElMessageBox.confirm('确定删除该会话及全部历史消息？', '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteConversation(id)
    ElMessage.success('会话已删除')
    if (activeId.value === id) {
      activeId.value = null
      detail.value = null
      messages.value = []
    }
    await fetchConversations(page.value)
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '删除会话失败')
  }
}

async function handleSend(customText?: string) {
  const content = (customText ?? inputValue.value).trim()
  if (!activeId.value) {
    ElMessage.warning('请先选择或创建一个会话')
    return
  }
  if (!content || streaming.value) return

  const convId = activeId.value
  const tempUserId = `temp-user-${Date.now()}`
  const tempAssistantId = `temp-assistant-${Date.now()}`

  inputValue.value = ''
  streaming.value = true

  messages.value.push(
    {
      id: tempUserId,
      conversationId: convId,
      role: 'user',
      messageType: 'TEXT',
      content,
      createdAt: new Date().toISOString(),
    },
    {
      id: tempAssistantId,
      conversationId: convId,
      role: 'assistant',
      messageType: 'TEXT',
      content: '',
      streaming: true,
      promptTokens: 0,
      completionTokens: 0,
      tokenUsage: 0,
    },
  )
  await scrollToBottom()

  abortController = new AbortController()

  try {
    await streamChat(convId, content, {
      signal: abortController.signal,
      onStart: (payload) => {
        if (!payload?.userMessageId) return
        const target = messages.value.find((m) => m.id === tempUserId)
        if (target) target.id = payload.userMessageId
      },
      onDelta: (payload) => {
        const delta = payload?.content || ''
        if (!delta) return
        const target = messages.value.find((m) => m.id === tempAssistantId)
        if (target) {
          target.content = (target.content || '') + delta
          scrollToBottom()
        }
      },
      onDone: (payload) => {
        const target = messages.value.find((m) => m.id === tempAssistantId)
        if (target) {
          if (payload?.messageId !== undefined) target.id = payload.messageId
          if (payload?.content !== undefined) target.content = payload.content
          if (payload?.promptTokens !== undefined) target.promptTokens = payload.promptTokens
          if (payload?.completionTokens !== undefined) target.completionTokens = payload.completionTokens
          if (payload?.tokenUsage !== undefined) target.tokenUsage = payload.tokenUsage
          target.streaming = false
        }
        fetchConversations(1)
      },
      onStopped: (payload) => {
        const target = messages.value.find((m) => m.id === tempAssistantId)
        if (target) {
          if (payload?.messageId !== undefined) target.id = payload.messageId
          if (payload?.content !== undefined) target.content = payload.content
          target.streaming = false
        }
      },
      onError: (payload) => {
        ElMessage.error(payload?.message || '模型调用失败')
        const target = messages.value.find((m) => m.id === tempAssistantId)
        if (target) target.streaming = false
      },
    })
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') {
      const target = messages.value.find((m) => m.id === tempAssistantId)
      if (target) target.streaming = false
    } else {
      ElMessage.error(err instanceof Error ? err.message : '发送失败')
      messages.value = messages.value.filter(
        (m) => m.id !== tempUserId && m.id !== tempAssistantId,
      )
    }
  } finally {
    abortController = null
    streaming.value = false
  }
}

async function handleStop() {
  if (!activeId.value) return
  try {
    await stopGeneration(activeId.value)
  } catch {
    // 忽略网络错误，仍中止前端流
  } finally {
    abortController?.abort()
    abortController = null
    streaming.value = false
    messages.value.forEach((m) => {
      if (m.streaming) m.streaming = false
    })
    ElMessage.info('已停止生成')
  }
}

async function handleFeedback(msg: MessageVO, targetValue: 1 | -1) {
  if (typeof msg.id !== 'number') {
    ElMessage.info('请等待消息落库后再评价')
    return
  }
  const nextFeedback: 1 | -1 | null = msg.feedback === targetValue ? null : targetValue
  try {
    await updateMessageFeedback(msg.id, nextFeedback)
    msg.feedback = nextFeedback
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '反馈失败')
  }
}

function handleEnterKey(e: KeyboardEvent) {
  if (!e.shiftKey) {
    e.preventDefault()
    handleSend()
  }
}

onMounted(() => {
  fetchConversations(1)
  if (presetAgentId() !== null) {
    openCreateDialog()
  }
})
</script>

<template>
  <div class="conversation-page">
    <!-- 左侧会话列表 -->
    <aside class="conversation-sidebar">
      <div class="sidebar-top">
        <el-button type="primary" style="width: 100%" @click="openCreateDialog">
          ＋ 新建会话
        </el-button>
        <div class="sidebar-filters">
          <el-input
            v-model="keyword"
            size="small"
            clearable
            placeholder="搜索标题"
            @keyup.enter="fetchConversations(1)"
            @clear="fetchConversations(1)"
          />
          <el-input-number
            v-model="filterUserId"
            size="small"
            :min="1"
            :controls="false"
            placeholder="userId"
            style="width: 86px"
            @change="fetchConversations(1)"
          />
        </div>
      </div>

      <div v-loading="listLoading" class="sidebar-list">
        <el-empty v-if="conversations.length === 0" description="暂无会话" :image-size="60" />
        <div
          v-for="conv in conversations"
          :key="conv.id"
          class="conv-item"
          :class="{ active: conv.id === activeId }"
          @click="handleSelectConversation(conv.id)"
        >
          <div class="conv-item-main">
            <div class="conv-item-title">{{ conv.title || '未命名会话' }}</div>
            <div class="conv-item-meta">
              <el-tag :type="conv.status === 1 ? 'success' : 'info'" size="small">
                {{ conv.status === 1 ? '进行中' : '已结束' }}
              </el-tag>
              <span>{{ formatTime(conv.updatedAt || conv.createdAt) }}</span>
            </div>
          </div>
          <div class="conv-item-actions" @click.stop>
            <el-button
              text
              size="small"
              type="primary"
              @click="openRenameDialog(conv.id, conv.title)"
            >
              重命名
            </el-button>
            <el-button text size="small" type="danger" @click="handleDelete(conv.id)">
              删除
            </el-button>
          </div>
        </div>
      </div>

      <div class="sidebar-footer">
        <el-pagination
          v-model:current-page="page"
          small
          layout="prev, pager, next"
          :page-size="PAGE_SIZE"
          :total="total"
          @current-change="fetchConversations"
        />
      </div>
    </aside>

    <!-- 右侧对话主区 -->
    <section class="conversation-main">
      <div v-if="!activeId" class="chat-empty-state">
        <div class="empty-icon">AI</div>
        <div>请选择左侧会话，或点击「新建会话」开始对话</div>
      </div>

      <template v-else>
        <header class="chat-header">
          <div class="chat-header-left">
            <span class="chat-title">{{ detail?.title || `会话 #${activeId}` }}</span>
            <el-button
              text
              size="small"
              type="primary"
              @click="openRenameDialog(activeId, detail?.title ?? '')"
            >
              改标题
            </el-button>
            <el-tag v-if="detail?.agentName" size="small">{{ detail.agentName }}</el-tag>
            <el-tag v-if="detail?.status === 0" type="info" size="small">已结束</el-tag>
          </div>
          <div class="chat-header-right">
            <span class="tool-switch-label">
              工具消息
              <el-switch
                :model-value="includeTool"
                size="small"
                @change="handleToggleIncludeTool"
              />
            </span>
            <el-button
              size="small"
              @click="fetchActiveConversation(activeId, includeTool)"
            >
              刷新
            </el-button>
          </div>
        </header>

        <div ref="messagesContainerRef" v-loading="msgLoading" class="chat-messages">
          <div v-if="messages.length === 0" class="chat-empty-state">
            <div class="empty-icon active">AI</div>
            <div class="chat-opening">
              {{ detail?.openingMessage || '你好！输入消息开始对话。' }}
            </div>
            <div
              v-if="detail?.suggestedQuestions && detail.suggestedQuestions.length > 0"
              class="chat-suggestions"
            >
              <el-button
                v-for="(q, idx) in detail.suggestedQuestions"
                :key="idx"
                size="small"
                @click="handleSend(q)"
              >
                {{ q }}
              </el-button>
            </div>
          </div>

          <template v-else>
            <div
              v-for="msg in messages"
              :key="String(msg.id)"
              class="msg-row"
              :class="msg.role === 'user' ? 'user' : msg.role === 'system' ? 'system' : 'assistant'"
            >
              <div
                class="msg-avatar"
                :class="
                  msg.messageType === 'TOOL_CALL' || msg.messageType === 'TOOL_RESULT'
                    ? 'tool'
                    : msg.role
                "
              >
                {{
                  msg.messageType === 'TOOL_CALL' || msg.messageType === 'TOOL_RESULT'
                    ? 'T'
                    : msg.role === 'user'
                      ? '我'
                      : 'AI'
                }}
              </div>

              <div class="msg-body">
                <!-- 工具消息卡片 -->
                <div
                  v-if="msg.messageType === 'TOOL_CALL' || msg.messageType === 'TOOL_RESULT'"
                  class="tool-card"
                >
                  <div class="tool-card-header">
                    <el-tag
                      :type="msg.messageType === 'TOOL_CALL' ? 'warning' : 'info'"
                      size="small"
                    >
                      {{ msg.messageType }}
                    </el-tag>
                    <span>{{ msg.toolName || '工具' }}</span>
                    <el-tag
                      v-if="msg.toolStatus !== null && msg.toolStatus !== undefined && TOOL_STATUS_MAP[msg.toolStatus]"
                      :type="TOOL_STATUS_MAP[msg.toolStatus]!.type"
                      size="small"
                    >
                      {{ TOOL_STATUS_MAP[msg.toolStatus]!.text }}
                    </el-tag>
                    <span v-if="msg.durationMs !== null && msg.durationMs !== undefined">
                      {{ msg.durationMs }} ms
                    </span>
                  </div>
                  <pre v-if="msg.toolArguments">{{ formatJson(msg.toolArguments) }}</pre>
                  <pre v-if="msg.content">{{ msg.content }}</pre>
                  <pre v-if="msg.errorMessage" class="tool-error">{{ msg.errorMessage }}</pre>
                </div>

                <!-- 文本消息气泡 -->
                <template v-else>
                  <div class="msg-bubble">
                    <span>{{ msg.content }}</span>
                    <span v-if="msg.streaming" class="streaming-cursor" />
                  </div>
                  <div v-if="msg.role === 'assistant' && !msg.streaming" class="msg-footer">
                    <el-button
                      text
                      size="small"
                      :type="msg.feedback === 1 ? 'primary' : 'info'"
                      @click="handleFeedback(msg, 1)"
                    >
                      {{ msg.feedback === 1 ? '已点赞' : '点赞' }}
                    </el-button>
                    <el-button
                      text
                      size="small"
                      :type="msg.feedback === -1 ? 'danger' : 'info'"
                      @click="handleFeedback(msg, -1)"
                    >
                      {{ msg.feedback === -1 ? '已点踩' : '点踩' }}
                    </el-button>
                    <span v-if="msg.tokenUsage && msg.tokenUsage > 0">
                      Tokens: {{ msg.tokenUsage }}
                    </span>
                    <span v-if="msg.createdAt">{{ formatTime(msg.createdAt) }}</span>
                  </div>
                </template>
              </div>
            </div>
          </template>
        </div>

        <div class="chat-input-area">
          <el-input
            v-model="inputValue"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 5 }"
            :disabled="streaming || detail?.status === 0"
            placeholder="输入消息，Enter 发送，Shift+Enter 换行"
            @keydown.enter="handleEnterKey"
          />
          <div class="chat-input-actions">
            <span class="chat-input-hint">
              会话 ID：{{ activeId }}
              <template v-if="detail?.agentId"> · Agent ID：{{ detail.agentId }}</template>
            </span>
            <el-button v-if="streaming" type="danger" @click="handleStop">
              停止生成
            </el-button>
            <el-button
              v-else
              type="primary"
              :disabled="!inputValue.trim() || detail?.status === 0"
              @click="handleSend()"
            >
              发送
            </el-button>
          </div>
        </div>
      </template>
    </section>

    <!-- 新建会话弹窗 -->
    <el-dialog v-model="createVisible" title="新建会话" width="420px">
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-position="top">
        <el-form-item label="智能体 ID（agentId）" prop="agentId">
          <el-input-number v-model="createForm.agentId" :min="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="用户 ID（userId）" prop="userId">
          <el-input-number v-model="createForm.userId" :min="1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="会话标题（可选）" prop="title">
          <el-input v-model="createForm.title" placeholder="不填默认为“新对话”" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="handleCreateSubmit">
          创建
        </el-button>
      </template>
    </el-dialog>

    <!-- 修改标题弹窗 -->
    <el-dialog v-model="renameVisible" title="修改会话标题" width="400px">
      <el-form ref="renameFormRef" :model="renameForm" :rules="renameRules" label-position="top">
        <el-form-item label="新标题" prop="title">
          <el-input v-model="renameForm.title" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="renameVisible = false">取消</el-button>
        <el-button type="primary" :loading="renameSubmitting" @click="handleRenameSubmit">
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.conversation-page {
  display: flex;
  height: calc(100vh - 76px);
  min-height: 540px;
  background: #ffffff;
  border: 1px solid #e4e7ed;
  border-radius: 10px;
  overflow: hidden;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.04);
}

.conversation-sidebar {
  width: 296px;
  min-width: 260px;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #ebeef5;
  background: #f8f9fb;
}

.sidebar-top {
  padding: 12px;
  border-bottom: 1px solid #ebeef5;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.sidebar-filters {
  display: flex;
  gap: 6px;
}

.sidebar-list {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.conv-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 10px 10px;
  margin-bottom: 4px;
  border-radius: 8px;
  border: 1px solid transparent;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.conv-item:hover {
  background: #ecf5ff;
}

.conv-item.active {
  background: #d9ecff;
  border-color: #a0cfff;
}

.conv-item-main {
  flex: 1;
  min-width: 0;
}

.conv-item-title {
  font-size: 14px;
  font-weight: 500;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.conv-item-meta {
  margin-top: 4px;
  font-size: 12px;
  color: #909399;
  display: flex;
  align-items: center;
  gap: 6px;
}

.conv-item-actions {
  display: flex;
  align-items: center;
  opacity: 0;
  transition: opacity 0.15s ease;
}

.conv-item:hover .conv-item-actions,
.conv-item.active .conv-item-actions {
  opacity: 1;
}

.sidebar-footer {
  padding: 8px;
  border-top: 1px solid #ebeef5;
  display: flex;
  justify-content: center;
  background: #fff;
}

.conversation-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: #fff;
}

.chat-header {
  height: 56px;
  padding: 0 20px;
  border-bottom: 1px solid #ebeef5;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.chat-header-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.chat-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.chat-header-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}

.tool-switch-label {
  font-size: 12px;
  color: #606266;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px 24px;
  background: #f5f7fa;
}

.chat-empty-state {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: #606266;
  text-align: center;
  padding: 24px;
}

.empty-icon {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: #dcdfe6;
  color: #fff;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.empty-icon.active {
  background: #67c23a;
}

.chat-opening {
  max-width: 520px;
  font-size: 15px;
  color: #303133;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 10px;
  padding: 12px 18px;
}

.chat-suggestions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  max-width: 560px;
}

.msg-row {
  display: flex;
  margin-bottom: 18px;
  gap: 10px;
  align-items: flex-start;
}

.msg-row.user {
  flex-direction: row-reverse;
}

.msg-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.msg-avatar.user {
  background: #409eff;
}

.msg-avatar.assistant {
  background: #67c23a;
}

.msg-avatar.system {
  background: #e6a23c;
}

.msg-avatar.tool {
  background: #722ed1;
}

.msg-body {
  max-width: 76%;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.msg-row.user .msg-body {
  align-items: flex-end;
}

.msg-bubble {
  padding: 10px 14px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.msg-row.user .msg-bubble {
  background: #409eff;
  color: #fff;
  border-top-right-radius: 4px;
}

.msg-row.assistant .msg-bubble {
  background: #fff;
  color: #303133;
  border: 1px solid #e4e7ed;
  border-top-left-radius: 4px;
}

.msg-row.system .msg-bubble {
  background: #fdf6ec;
  color: #b88230;
  border: 1px solid #faecd8;
  font-size: 13px;
}

.tool-card {
  background: #fff;
  border: 1px solid #dcdfe6;
  border-radius: 8px;
  padding: 8px 12px;
  font-size: 12px;
  color: #606266;
}

.tool-card-header {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 500;
  margin-bottom: 4px;
}

.tool-card pre {
  margin: 4px 0 0;
  padding: 6px 8px;
  background: #f5f7fa;
  border-radius: 4px;
  max-height: 180px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

.tool-error {
  color: #f56c6c;
}

.msg-footer {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #909399;
}

.streaming-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  margin-left: 3px;
  background: #409eff;
  vertical-align: middle;
  animation: blink-cursor 1s steps(1) infinite;
}

@keyframes blink-cursor {
  50% {
    opacity: 0;
  }
}

.chat-input-area {
  padding: 12px 20px 14px;
  border-top: 1px solid #ebeef5;
  background: #fff;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.chat-input-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.chat-input-hint {
  font-size: 12px;
  color: #909399;
}
</style>
