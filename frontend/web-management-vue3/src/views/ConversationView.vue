<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { getCurrentUserId } from '@/utils/agent'
import { renderMarkdown } from '@/utils/markdown'
import { getAgentDetail, getAgentPage, type AgentListVO } from '@/api/agent'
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

const PAGE_SIZE = 100
const route = useRoute()
const router = useRouter()

const scopedAgentId = computed<number | null>(() => {
  const raw = route.query.agentId
  const value = Array.isArray(raw) ? raw[0] : raw
  if (typeof value !== 'string' || !value.trim()) return null
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : null
})
const scopedAgentName = ref<string>('')
const agentList = ref<AgentListVO[]>([])
const collapsedAgentIds = ref<Set<number>>(new Set())
const createTargetAgentId = ref<number | null>(null)

const agentNameMap = computed<Map<number, string>>(() => {
  const map = new Map<number, string>()
  for (const agent of agentList.value) {
    map.set(agent.id, agent.name)
  }
  if (scopedAgentId.value !== null && scopedAgentName.value) {
    map.set(scopedAgentId.value, scopedAgentName.value)
  }
  return map
})

interface AgentConversationGroup {
  agentId: number
  agentName: string
  conversations: ConversationVO[]
}

const groupedConversations = computed<AgentConversationGroup[]>(() => {
  const map = new Map<number, ConversationVO[]>()
  for (const conv of conversations.value) {
    const list = map.get(conv.agentId)
    if (list) {
      list.push(conv)
    } else {
      map.set(conv.agentId, [conv])
    }
  }
  // 无搜索关键字时，把没有对话的 Agent 也列出来，方便按 Agent 查看或直接新建
  if (!keyword.value.trim()) {
    for (const agent of agentList.value) {
      if (!map.has(agent.id)) {
        map.set(agent.id, [])
      }
    }
  }
  const targetId = scopedAgentId.value
  if (targetId !== null && !map.has(targetId)) {
    map.set(targetId, [])
  }
  const groups = Array.from(map.entries()).map(([agentId, list]) => ({
    agentId,
    agentName: agentNameMap.value.get(agentId) || `智能体 #${agentId}`,
    conversations: list,
  }))
  // 从某个 Agent 点“进入对话”进来时，把该 Agent 分组置顶，页面结构与直接进对话管理完全一致
  if (targetId !== null) {
    groups.sort((a, b) => (a.agentId === targetId ? -1 : b.agentId === targetId ? 1 : 0))
  }
  return groups
})

function toggleAgentGroup(agentId: number) {
  const next = new Set(collapsedAgentIds.value)
  if (next.has(agentId)) {
    next.delete(agentId)
  } else {
    next.add(agentId)
  }
  collapsedAgentIds.value = next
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

// 当前会话与消息状态
const activeId = ref<number | null>(null)
const detail = ref<ConversationDetailVO | null>(null)
const messages = ref<MessageVO[]>([])
const msgLoading = ref(false)

// 右侧独立分栏：MCP 调用轨迹与 Skill / 工具能力面板
const inspectorOpen = ref(true)
const inspectorTab = ref<'traces' | 'capabilities'>('traces')
const selectedTraceTurn = ref<number | null>(null)

interface ToolTraceItem {
  key: string
  turnIndex: number
  toolCallId?: string | null
  toolName: string
  toolArguments?: unknown
  resultContent?: string | null
  toolStatus?: number | null
  durationMs?: number | null
  errorMessage?: string | null
  createdAt?: string
}

interface AssistantToolSummary {
  count: number
  turnIndex: number
  running: boolean
  toolNames: string[]
}

const isToolMessage = (m: MessageVO) =>
  m.messageType === 'TOOL_CALL' || m.messageType === 'TOOL_RESULT'

// 中间对话区：只保留纯净问答消息（与工具调用完全分隔）
const chatMessages = computed<MessageVO[]>(() =>
  messages.value.filter((m) => !isToolMessage(m)),
)

// 将 TOOL_CALL 与 TOOL_RESULT 合并为按轮次分组的调用轨迹，并汇总到对应 AI 回答下方的小徽章
const toolAnalysis = computed(() => {
  const traces: ToolTraceItem[] = []
  const traceByCallId = new Map<string, ToolTraceItem>()
  const summaryByAssistantKey = new Map<string, AssistantToolSummary>()

  let turnIndex = 0
  let currentTurnCalls: ToolTraceItem[] = []

  for (const msg of messages.value) {
    if (msg.role === 'user') {
      turnIndex += 1
      currentTurnCalls = []
      continue
    }
    if (msg.messageType === 'TOOL_CALL') {
      const effectiveTurn = turnIndex > 0 ? turnIndex : 1
      const item: ToolTraceItem = {
        key: msg.toolCallId || `call-${msg.id}`,
        turnIndex: effectiveTurn,
        toolCallId: msg.toolCallId,
        toolName: msg.toolName || '未知工具',
        toolArguments: msg.toolArguments,
        resultContent: null,
        toolStatus: msg.toolStatus ?? 0,
        durationMs: msg.durationMs ?? null,
        errorMessage: msg.errorMessage ?? null,
        createdAt: msg.createdAt,
      }
      traces.push(item)
      if (msg.toolCallId) {
        traceByCallId.set(msg.toolCallId, item)
      }
      currentTurnCalls.push(item)
      continue
    }
    if (msg.messageType === 'TOOL_RESULT') {
      const matched = msg.toolCallId ? traceByCallId.get(msg.toolCallId) : undefined
      if (matched) {
        matched.resultContent = msg.content ?? matched.resultContent
        if (msg.toolStatus !== null && msg.toolStatus !== undefined) {
          matched.toolStatus = msg.toolStatus
        }
        if (msg.durationMs !== null && msg.durationMs !== undefined) {
          matched.durationMs = msg.durationMs
        }
        if (msg.errorMessage) {
          matched.errorMessage = msg.errorMessage
        }
      } else {
        const effectiveTurn = turnIndex > 0 ? turnIndex : 1
        const orphan: ToolTraceItem = {
          key: msg.toolCallId || `result-${msg.id}`,
          turnIndex: effectiveTurn,
          toolCallId: msg.toolCallId,
          toolName: msg.toolName || '未知工具',
          resultContent: msg.content ?? null,
          toolStatus: msg.toolStatus ?? 1,
          durationMs: msg.durationMs ?? null,
          errorMessage: msg.errorMessage ?? null,
          createdAt: msg.createdAt,
        }
        traces.push(orphan)
        currentTurnCalls.push(orphan)
      }
      continue
    }
    if (msg.role === 'assistant' && currentTurnCalls.length > 0) {
      summaryByAssistantKey.set(String(msg.id), {
        count: currentTurnCalls.length,
        turnIndex: turnIndex > 0 ? turnIndex : 1,
        running: currentTurnCalls.some((t) => t.toolStatus === 0),
        toolNames: currentTurnCalls.map((t) => t.toolName),
      })
      currentTurnCalls = []
    }
  }

  return { traces, summaryByAssistantKey }
})

const toolTraces = computed<ToolTraceItem[]>(() => toolAnalysis.value.traces)
const toolSummaryByAssistantKey = computed<Map<string, AssistantToolSummary>>(
  () => toolAnalysis.value.summaryByAssistantKey,
)

const filteredToolTraces = computed<ToolTraceItem[]>(() => {
  if (selectedTraceTurn.value === null) {
    return toolTraces.value
  }
  return toolTraces.value.filter((t) => t.turnIndex === selectedTraceTurn.value)
})

function openTracesForTurn(turnIndex: number) {
  inspectorOpen.value = true
  inspectorTab.value = 'traces'
  selectedTraceTurn.value = selectedTraceTurn.value === turnIndex ? null : turnIndex
}

function openCapabilitiesPanel() {
  inspectorOpen.value = true
  inspectorTab.value = 'capabilities'
}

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
  agentId: undefined as number | undefined,
  userId: getCurrentUserId(),
  title: '',
})
const createRules: FormRules = {
  agentId: [{ required: true, message: '请选择智能体', trigger: 'change' }],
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
async function fetchConversations(targetPage = page.value): Promise<ConversationVO[]> {
  listLoading.value = true
  try {
    const res = await listConversations({
      page: targetPage,
      size: PAGE_SIZE,
      keyword: keyword.value.trim() || undefined,
      userId: getCurrentUserId(),
    })
    const records = res?.records || []
    conversations.value = records
    total.value = res?.total || 0
    page.value = res?.current || targetPage
    return records
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '加载会话列表失败')
    return []
  } finally {
    listLoading.value = false
  }
}

async function loadAgentList() {
  try {
    const res = await getAgentPage({ page: 1, size: 100 })
    agentList.value = res?.records || []
  } catch {
    agentList.value = []
  }
}

async function loadScopedAgentInfo(agentId: number | null) {
  if (!agentId) {
    scopedAgentName.value = ''
    return
  }
  try {
    const agent = await getAgentDetail(agentId)
    scopedAgentName.value = agent?.name || ''
  } catch {
    scopedAgentName.value = ''
  }
}

function clearAgentScope() {
  router.push({ path: '/conversation' })
}

// 查询会话详情 + 历史消息（后端仍拉取工具记录，供右侧独立分栏与回答徽章统计使用）
async function fetchActiveConversation(id: number | null) {
  selectedTraceTurn.value = null
  if (!id) {
    detail.value = null
    messages.value = []
    return
  }
  msgLoading.value = true
  try {
    const [detailRes, msgRes] = await Promise.all([
      getConversationDetail(id),
      listMessages(id, { page: 1, size: 200, includeTool: true }),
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
  fetchActiveConversation(id)
}

function openCreateDialog(targetAgentId?: number) {
  const lockedAgentId =
    typeof targetAgentId === 'number' && targetAgentId > 0 ? targetAgentId : scopedAgentId.value
  createTargetAgentId.value = lockedAgentId
  createForm.agentId = lockedAgentId ?? agentList.value[0]?.id
  createForm.userId = getCurrentUserId()
  createForm.title = ''
  createVisible.value = true
}

async function handleCreateSubmit() {
  if (createSubmitting.value) return
  const form = createFormRef.value
  if (!form) return
  try {
    await form.validate()
  } catch {
    return
  }
  const agentIdToUse = createTargetAgentId.value ?? createForm.agentId
  if (!agentIdToUse) {
    ElMessage.warning('请先选择一个智能体')
    return
  }
  createSubmitting.value = true
  try {
    const created = await createConversation({
      agentId: agentIdToUse,
      userId: createForm.userId,
      title: createForm.title.trim() || undefined,
    })
    ElMessage.success('会话创建成功')
    createVisible.value = false
    await fetchConversations(1)
    if (created?.id) {
      activeId.value = created.id
      await fetchActiveConversation(created.id)
    }
  } catch (err) {
    ElMessage.error(err instanceof Error ? err.message : '创建会话失败')
  } finally {
    createSubmitting.value = false
  }
}

function handleCreateEnter(e: KeyboardEvent) {
  if (e.isComposing) return
  e.preventDefault()
  handleCreateSubmit()
}

function handleRenameEnter(e: KeyboardEvent) {
  if (e.isComposing) return
  e.preventDefault()
  handleRenameSubmit()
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
        if (payload?.userMessageId) {
          const target = messages.value.find((m) => m.id === tempUserId)
          if (target) target.id = payload.userMessageId
        }
        if (detail.value) {
          detail.value = {
            ...detail.value,
            ...(Array.isArray(payload?.activeSkills) ? { activeSkills: payload.activeSkills } : {}),
            ...(Array.isArray(payload?.activeTools) ? { activeTools: payload.activeTools } : {}),
          }
        }
      },
      onToolCall: (toolMsg) => {
        if (!toolMsg) return
        const idx = messages.value.findIndex((m) => m.id === tempAssistantId)
        if (idx >= 0) {
          messages.value.splice(idx, 0, toolMsg)
        } else {
          messages.value.push(toolMsg)
        }
        scrollToBottom()
      },
      onToolResult: (resultMsg) => {
        if (!resultMsg) return
        if (resultMsg.toolCallId) {
          const callItem = messages.value.find(
            (m) => m.messageType === 'TOOL_CALL' && m.toolCallId === resultMsg.toolCallId,
          )
          if (callItem) {
            callItem.toolStatus = resultMsg.toolStatus
            callItem.durationMs = resultMsg.durationMs
            callItem.errorMessage = resultMsg.errorMessage
          }
        }
        const idx = messages.value.findIndex((m) => m.id === tempAssistantId)
        if (idx >= 0) {
          messages.value.splice(idx, 0, resultMsg)
        } else {
          messages.value.push(resultMsg)
        }
        scrollToBottom()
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

async function initForCurrentScope() {
  const agentId = scopedAgentId.value
  activeId.value = null
  detail.value = null
  messages.value = []
  await Promise.all([loadAgentList(), loadScopedAgentInfo(agentId), fetchConversations(1)])
  if (agentId !== null) {
    // 只展开当前点击进入的 Agent 分组，其余分组默认折叠，界面与对话管理保持一致
    const collapsed = new Set<number>()
    for (const group of groupedConversations.value) {
      if (group.agentId !== agentId) {
        collapsed.add(group.agentId)
      }
    }
    collapsedAgentIds.value = collapsed

    const agentConvs = conversations.value.filter((c) => c.agentId === agentId)
    if (agentConvs.length > 0 && agentConvs[0]) {
      activeId.value = agentConvs[0].id
      await fetchActiveConversation(agentConvs[0].id)
    } else {
      openCreateDialog(agentId)
    }
  } else {
    collapsedAgentIds.value = new Set()
  }
}

watch(scopedAgentId, () => {
  initForCurrentScope()
})

onMounted(() => {
  initForCurrentScope()
})
</script>

<template>
  <div class="conversation-page">
    <!-- 左侧会话列表 -->
    <aside class="conversation-sidebar">
      <div class="sidebar-top">
        <div v-if="scopedAgentId !== null" class="scoped-agent-bar">
          <span class="scoped-agent-name">
            当前智能体：{{ scopedAgentName || `#${scopedAgentId}` }}
          </span>
          <el-button text size="small" type="primary" @click="clearAgentScope">
            查看全部
          </el-button>
        </div>
        <el-button type="primary" style="width: 100%" @click="openCreateDialog()">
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
        </div>
      </div>

      <div v-loading="listLoading" class="sidebar-list">
        <!-- 统一按 Agent 分组展示各自对应的对话 -->
        <el-empty
          v-if="groupedConversations.length === 0"
          description="暂无智能体或会话"
          :image-size="60"
        />
        <div
          v-for="group in groupedConversations"
          :key="group.agentId"
          class="agent-group"
        >
          <div
            class="agent-group-header"
            :class="{ focused: scopedAgentId === group.agentId }"
            @click="toggleAgentGroup(group.agentId)"
          >
            <div class="agent-group-left">
              <span class="agent-group-arrow">
                {{ collapsedAgentIds.has(group.agentId) ? '▸' : '▾' }}
              </span>
              <span class="agent-group-name">{{ group.agentName }}</span>
              <span class="agent-group-count">{{ group.conversations.length }}</span>
            </div>
            <el-button
              text
              size="small"
              type="primary"
              @click.stop="openCreateDialog(group.agentId)"
            >
              ＋ 新建
            </el-button>
          </div>
          <div v-show="!collapsedAgentIds.has(group.agentId)" class="agent-group-body">
            <div v-if="group.conversations.length === 0" class="agent-group-empty">
              暂无对话
            </div>
            <div
              v-for="conv in group.conversations"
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
            <el-tag
              v-if="(detail?.activeSkills?.length || 0) > 0"
              type="success"
              effect="plain"
              size="small"
              class="clickable-tag"
              @click="openCapabilitiesPanel"
            >
              Skill {{ detail?.activeSkills?.length }}
            </el-tag>
            <el-tag
              v-if="(detail?.activeTools?.length || 0) > 0"
              type="warning"
              effect="plain"
              size="small"
              class="clickable-tag"
              @click="openCapabilitiesPanel"
            >
              MCP {{ detail?.activeTools?.length }}
            </el-tag>
            <el-tag v-if="detail?.status === 0" type="info" size="small">已结束</el-tag>
          </div>
          <div class="chat-header-right">
            <el-button
              size="small"
              :type="inspectorOpen ? 'primary' : 'default'"
              plain
              @click="inspectorOpen = !inspectorOpen"
            >
              {{ inspectorOpen ? '收起工具/Skill面板' : `工具与 Skill (${toolTraces.length})` }}
            </el-button>
            <el-button
              size="small"
              @click="fetchActiveConversation(activeId)"
            >
              刷新
            </el-button>
          </div>
        </header>

        <div ref="messagesContainerRef" v-loading="msgLoading" class="chat-messages">
          <div v-if="chatMessages.length === 0" class="chat-empty-state">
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
              v-for="msg in chatMessages"
              :key="String(msg.id)"
              class="msg-row"
              :class="msg.role === 'user' ? 'user' : msg.role === 'system' ? 'system' : 'assistant'"
            >
              <div class="msg-avatar" :class="msg.role">
                {{ msg.role === 'user' ? '我' : 'AI' }}
              </div>

              <div class="msg-body">
                <div class="msg-bubble" :class="{ 'is-markdown': msg.role === 'assistant' }">
                  <div
                    v-if="msg.role === 'assistant'"
                    class="markdown-body"
                    v-html="renderMarkdown(msg.content)"
                  />
                  <span v-else>{{ msg.content }}</span>
                  <span v-if="msg.streaming" class="streaming-cursor" />
                </div>

                <!-- 回答下方小徽章 + 操作区 -->
                <div v-if="msg.role === 'assistant'" class="msg-footer">
                  <el-tooltip
                    v-if="toolSummaryByAssistantKey.get(String(msg.id))"
                    :content="`点击查看右侧详情：${toolSummaryByAssistantKey.get(String(msg.id))!.toolNames.join('、')}`"
                    placement="top"
                  >
                    <button
                      type="button"
                      class="tool-badge-btn"
                      :class="{
                        running: toolSummaryByAssistantKey.get(String(msg.id))!.running,
                        active:
                          inspectorOpen &&
                          inspectorTab === 'traces' &&
                          selectedTraceTurn === toolSummaryByAssistantKey.get(String(msg.id))!.turnIndex,
                      }"
                      @click="openTracesForTurn(toolSummaryByAssistantKey.get(String(msg.id))!.turnIndex)"
                    >
                      <span class="tool-badge-dot" />
                      {{
                        toolSummaryByAssistantKey.get(String(msg.id))!.running
                          ? `正在调用工具 (${toolSummaryByAssistantKey.get(String(msg.id))!.count})...`
                          : `本次调用了 ${toolSummaryByAssistantKey.get(String(msg.id))!.count} 个工具`
                      }}
                    </button>
                  </el-tooltip>

                  <template v-if="!msg.streaming">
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
                  </template>
                </div>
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

    <!-- 右侧独立分栏：MCP 工具调用记录 & Skill/MCP 能力 -->
    <aside v-if="activeId && inspectorOpen" class="conversation-inspector">
      <div class="inspector-header">
        <div class="inspector-tabs">
          <button
            type="button"
            class="inspector-tab"
            :class="{ active: inspectorTab === 'traces' }"
            @click="inspectorTab = 'traces'"
          >
            调用记录
            <span class="inspector-count">{{ toolTraces.length }}</span>
          </button>
          <button
            type="button"
            class="inspector-tab"
            :class="{ active: inspectorTab === 'capabilities' }"
            @click="inspectorTab = 'capabilities'"
          >
            Skill & MCP
            <span class="inspector-count">
              {{ (detail?.activeSkills?.length || 0) + (detail?.activeTools?.length || 0) }}
            </span>
          </button>
        </div>
        <el-button text size="small" @click="inspectorOpen = false">收起</el-button>
      </div>

      <div class="inspector-body">
        <!-- Tab 1: MCP 工具调用轨迹 -->
        <template v-if="inspectorTab === 'traces'">
          <div v-if="selectedTraceTurn !== null" class="trace-filter-bar">
            <span>仅看第 {{ selectedTraceTurn }} 轮调用</span>
            <el-button text size="small" type="primary" @click="selectedTraceTurn = null">
              查看全部
            </el-button>
          </div>

          <el-empty
            v-if="filteredToolTraces.length === 0"
            description="暂未触发 MCP 工具调用"
            :image-size="60"
          />

          <div v-else class="trace-list">
            <div v-for="trace in filteredToolTraces" :key="trace.key" class="trace-card">
              <div class="trace-card-header">
                <span class="trace-turn">第 {{ trace.turnIndex }} 轮</span>
                <span class="trace-name" :title="trace.toolName">{{ trace.toolName }}</span>
                <el-tag
                  v-if="trace.toolStatus !== null && trace.toolStatus !== undefined && TOOL_STATUS_MAP[trace.toolStatus]"
                  :type="TOOL_STATUS_MAP[trace.toolStatus]!.type"
                  size="small"
                >
                  {{ TOOL_STATUS_MAP[trace.toolStatus]!.text }}
                </el-tag>
              </div>

              <div v-if="trace.durationMs !== null && trace.durationMs !== undefined" class="trace-meta">
                耗时：{{ trace.durationMs }} ms
                <span v-if="trace.createdAt"> · {{ formatTime(trace.createdAt) }}</span>
              </div>

              <div v-if="trace.toolArguments" class="trace-section">
                <div class="trace-section-label">入参</div>
                <pre>{{ formatJson(trace.toolArguments) }}</pre>
              </div>

              <div v-if="trace.resultContent" class="trace-section">
                <div class="trace-section-label">返回结果</div>
                <pre>{{ trace.resultContent }}</pre>
              </div>

              <div v-if="trace.errorMessage" class="trace-section">
                <div class="trace-section-label error">错误信息</div>
                <pre class="tool-error">{{ trace.errorMessage }}</pre>
              </div>
            </div>
          </div>
        </template>

        <!-- Tab 2: 当前生效的 Skill 与已授权 MCP 工具 -->
        <template v-else>
          <div class="capability-group">
            <div class="capability-group-title">
              已生效 Skill（{{ detail?.activeSkills?.length || 0 }}）
            </div>
            <div v-if="!detail?.activeSkills?.length" class="capability-empty">
              当前 Agent 未启用 Skill
            </div>
            <div
              v-for="skill in detail?.activeSkills || []"
              :key="`cap-skill-${skill.skillId}`"
              class="capability-card skill"
            >
              <div class="capability-card-top">
                <span class="capability-name">{{ skill.name }}</span>
                <el-tag type="success" size="small" effect="plain">
                  {{ skill.version || '已启用' }}
                </el-tag>
              </div>
              <div class="capability-desc">
                {{ skill.description || '该 Skill 的规则已注入当前会话系统提示词。' }}
              </div>
            </div>
          </div>

          <div class="capability-group">
            <div class="capability-group-title">
              已授权 MCP 工具（{{ detail?.activeTools?.length || 0 }}）
            </div>
            <div v-if="!detail?.activeTools?.length" class="capability-empty">
              当前 Agent 未挂载或未授权 MCP 工具
            </div>
            <div
              v-for="tool in detail?.activeTools || []"
              :key="`cap-tool-${tool.toolId}`"
              class="capability-card mcp"
            >
              <div class="capability-card-top">
                <span class="capability-name">{{ tool.name }}</span>
                <el-tag type="warning" size="small" effect="plain">MCP</el-tag>
              </div>
              <div class="capability-desc">
                {{ tool.description || '已授权给当前 Agent，对话时按需自动调用。' }}
              </div>
            </div>
          </div>
        </template>
      </div>
    </aside>

    <!-- 新建会话弹窗 -->
    <el-dialog v-model="createVisible" title="新建会话" width="420px">
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-position="top"
        @submit.prevent
      >
        <el-form-item v-if="createTargetAgentId === null" label="选择智能体" prop="agentId">
          <el-select
            v-model="createForm.agentId"
            placeholder="请选择智能体"
            style="width: 100%"
            filterable
          >
            <el-option
              v-for="agent in agentList"
              :key="agent.id"
              :label="agent.name"
              :value="agent.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="会话标题（可选）" prop="title">
          <el-input
            v-model="createForm.title"
            placeholder="不填默认为“新对话”"
            @keydown.enter="handleCreateEnter"
          />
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
      <el-form
        ref="renameFormRef"
        :model="renameForm"
        :rules="renameRules"
        label-position="top"
        @submit.prevent
      >
        <el-form-item label="新标题" prop="title">
          <el-input v-model="renameForm.title" @keydown.enter="handleRenameEnter" />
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
  height: calc(100vh - 110px);
  min-height: 560px;
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  overflow: hidden;
  box-shadow: var(--shadow-sm);
  font-size: 14px;
  color: var(--text-primary);
}

.conversation-sidebar {
  width: 300px;
  min-width: 268px;
  display: flex;
  flex-direction: column;
  border-right: 1px solid rgba(203, 213, 225, 0.48);
  background: rgba(255, 255, 255, 0.48);
}

.sidebar-top {
  padding: 14px;
  border-bottom: 1px solid rgba(203, 213, 225, 0.42);
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: rgba(255, 255, 255, 0.56);
}

.scoped-agent-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 10px;
  border-radius: 10px;
  background: rgba(37, 99, 235, 0.09);
  border: 1px solid rgba(59, 130, 246, 0.25);
  font-size: 13px;
  color: #1e40af;
}

.scoped-agent-name {
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.agent-group {
  margin-bottom: 10px;
}

.agent-group-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 7px 10px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.62);
  border: 1px solid rgba(255, 255, 255, 0.78);
  cursor: pointer;
  user-select: none;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.agent-group-header:hover {
  background: rgba(255, 255, 255, 0.88);
}

.agent-group-header.focused {
  background: rgba(37, 99, 235, 0.09);
  border-color: rgba(59, 130, 246, 0.28);
}

.agent-group-left {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex: 1;
}

.agent-group-arrow {
  font-size: 12px;
  color: var(--app-muted);
  width: 14px;
  text-align: center;
  flex-shrink: 0;
}

.agent-group-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.agent-group-count {
  font-size: 12px;
  color: var(--text-secondary);
  background: rgba(255, 255, 255, 0.9);
  border-radius: 10px;
  padding: 0 7px;
  line-height: 20px;
  flex-shrink: 0;
}

.agent-group-body {
  padding: 5px 0 0 8px;
}

.agent-group-empty {
  padding: 8px 10px;
  font-size: 13px;
  color: var(--text-faint);
}

.sidebar-filters {
  display: flex;
  gap: 6px;
}

.sidebar-list {
  flex: 1;
  overflow-y: auto;
  padding: 10px;
}

.conv-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 10px 12px;
  margin-bottom: 4px;
  border-radius: 12px;
  border: 1px solid transparent;
  cursor: pointer;
  transition: all 0.16s ease;
}

.conv-item:hover {
  background: rgba(255, 255, 255, 0.72);
  border-color: rgba(255, 255, 255, 0.9);
}

.conv-item.active {
  background: rgba(37, 99, 235, 0.1);
  border-color: rgba(59, 130, 246, 0.28);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.75);
}

.conv-item-main {
  flex: 1;
  min-width: 0;
}

.conv-item-title {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
  line-height: 1.45;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.conv-item.active .conv-item-title {
  color: #1d4ed8;
  font-weight: 600;
}

.conv-item-meta {
  margin-top: 4px;
  font-size: 12px;
  color: var(--app-muted);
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
  padding: 10px;
  border-top: 1px solid rgba(203, 213, 225, 0.42);
  display: flex;
  justify-content: center;
  background: rgba(255, 255, 255, 0.56);
}

.conversation-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: rgba(255, 255, 255, 0.34);
}

.chat-header {
  height: 58px;
  padding: 0 20px;
  border-bottom: 1px solid rgba(203, 213, 225, 0.45);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: rgba(255, 255, 255, 0.62);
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
  color: var(--text-primary);
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.clickable-tag {
  cursor: pointer;
}

.chat-header-right {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.tool-badge-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 11px;
  margin-right: 4px;
  border-radius: 999px;
  border: 1px solid rgba(245, 158, 11, 0.35);
  background: rgba(255, 251, 235, 0.88);
  color: #b45309;
  font-size: 12px;
  font-weight: 500;
  line-height: 20px;
  cursor: pointer;
  transition: all 0.16s ease;
}

.tool-badge-btn:hover,
.tool-badge-btn.active {
  background: #fef3c7;
  border-color: #f59e0b;
  color: #92400e;
}

.tool-badge-btn.running {
  background: rgba(37, 99, 235, 0.1);
  border-color: rgba(59, 130, 246, 0.35);
  color: #2563eb;
}

.tool-badge-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.conversation-inspector {
  width: 348px;
  min-width: 308px;
  display: flex;
  flex-direction: column;
  border-left: 1px solid rgba(203, 213, 225, 0.48);
  background: rgba(255, 255, 255, 0.48);
}

.inspector-header {
  height: 58px;
  padding: 0 14px;
  border-bottom: 1px solid rgba(203, 213, 225, 0.45);
  background: rgba(255, 255, 255, 0.62);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.inspector-tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  background: rgba(226, 236, 252, 0.58);
  padding: 3px;
  border-radius: 10px;
}

.inspector-tab {
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
  padding: 5px 10px;
  border-radius: 8px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  transition: all 0.16s ease;
}

.inspector-tab.active {
  background: rgba(255, 255, 255, 0.94);
  color: var(--text-primary);
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.1);
}

.inspector-count {
  font-size: 12px;
  padding: 0 6px;
  border-radius: 8px;
  background: rgba(203, 213, 225, 0.45);
  color: var(--text-secondary);
  line-height: 18px;
}

.inspector-tab.active .inspector-count {
  background: rgba(37, 99, 235, 0.1);
  color: var(--brand);
}

.inspector-body {
  flex: 1;
  overflow-y: auto;
  padding: 14px;
}

.trace-filter-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 10px;
  margin-bottom: 12px;
  border-radius: 10px;
  background: rgba(37, 99, 235, 0.09);
  border: 1px solid rgba(59, 130, 246, 0.25);
  font-size: 13px;
  color: #1e40af;
}

.trace-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.trace-card {
  background: rgba(255, 255, 255, 0.84);
  border: 1px solid rgba(255, 255, 255, 0.92);
  box-shadow: 0 4px 14px -4px rgba(37, 99, 235, 0.08);
  border-radius: 12px;
  padding: 12px;
  font-size: 13px;
  color: var(--text-secondary);
}

.trace-card-header {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
}

.trace-turn {
  font-size: 12px;
  color: var(--text-secondary);
  background: rgba(226, 236, 252, 0.65);
  padding: 1px 7px;
  border-radius: 6px;
  flex-shrink: 0;
}

.trace-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.trace-meta {
  font-size: 12px;
  color: var(--app-muted);
  margin-bottom: 8px;
}

.trace-section {
  margin-top: 8px;
}

.trace-section-label {
  font-size: 12px;
  font-weight: 500;
  color: var(--app-muted);
  margin-bottom: 4px;
}

.trace-section-label.error {
  color: #dc2626;
}

.trace-card pre {
  margin: 0;
  padding: 8px 10px;
  background: rgba(241, 245, 252, 0.85);
  border: 1px solid rgba(203, 213, 225, 0.45);
  border-radius: 8px;
  max-height: 170px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.55;
  color: var(--text-body);
}

.tool-error {
  color: #dc2626;
}

.capability-group {
  margin-bottom: 18px;
}

.capability-group-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 10px;
}

.capability-empty {
  font-size: 13px;
  color: var(--text-faint);
  padding: 12px;
  background: rgba(255, 255, 255, 0.65);
  border: 1px dashed rgba(148, 163, 184, 0.45);
  border-radius: 12px;
}

.capability-card {
  background: rgba(255, 255, 255, 0.84);
  border: 1px solid rgba(255, 255, 255, 0.92);
  box-shadow: 0 4px 14px -4px rgba(37, 99, 235, 0.07);
  border-radius: 12px;
  padding: 12px;
  margin-bottom: 8px;
}

.capability-card.skill {
  border-left: 3px solid #10b981;
}

.capability-card.mcp {
  border-left: 3px solid #f59e0b;
}

.capability-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
}

.capability-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  word-break: break-word;
}

.capability-desc {
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}

.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 22px 24px;
  background: rgba(244, 248, 255, 0.42);
}

.chat-empty-state {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  font-size: 14px;
  color: var(--app-muted);
  text-align: center;
  padding: 24px;
}

.empty-icon {
  width: 50px;
  height: 50px;
  border-radius: 16px;
  background: rgba(148, 163, 184, 0.35);
  color: #ffffff;
  font-size: 15px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.empty-icon.active {
  background: var(--brand-gradient);
  box-shadow: 0 10px 24px rgba(37, 99, 235, 0.28);
}

.chat-opening {
  max-width: 540px;
  font-size: 14px;
  line-height: 1.65;
  color: var(--text-primary);
  background: rgba(255, 255, 255, 0.85);
  border: 1px solid rgba(255, 255, 255, 0.94);
  box-shadow: 0 8px 22px -8px rgba(37, 99, 235, 0.12);
  border-radius: 16px;
  padding: 15px 20px;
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
  margin-bottom: 20px;
  gap: 10px;
  align-items: flex-start;
}

.msg-row.user {
  flex-direction: row-reverse;
}

.msg-avatar {
  width: 34px;
  height: 34px;
  border-radius: 11px;
  color: #ffffff;
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.msg-avatar.user {
  background: var(--brand-gradient);
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
}

.msg-avatar.assistant {
  background: linear-gradient(135deg, #0ea5e9, #3b82f6, #6366f1);
  box-shadow: 0 4px 12px rgba(14, 165, 233, 0.24);
}

.msg-avatar.system {
  background: #f59e0b;
}

.msg-body {
  max-width: 78%;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.msg-row.user .msg-body {
  align-items: flex-end;
}

.msg-bubble {
  padding: 11px 16px;
  border-radius: 16px;
  font-size: 14px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.msg-bubble.is-markdown {
  white-space: normal;
}

.msg-row.user .msg-bubble {
  background: var(--brand-gradient);
  color: #ffffff;
  border-top-right-radius: 5px;
  box-shadow: 0 6px 18px -4px rgba(37, 99, 235, 0.32);
}

.msg-row.assistant .msg-bubble {
  background: rgba(255, 255, 255, 0.88);
  color: var(--text-primary);
  border: 1px solid rgba(255, 255, 255, 0.96);
  border-top-left-radius: 5px;
  box-shadow: 0 6px 20px -8px rgba(15, 23, 42, 0.08), inset 0 1px 0 #ffffff;
}

.msg-row.system .msg-bubble {
  background: rgba(255, 251, 235, 0.9);
  color: #b45309;
  border: 1px solid rgba(253, 230, 138, 0.9);
  font-size: 13px;
}

.msg-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
  color: var(--app-muted);
}

.streaming-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  margin-left: 3px;
  background: var(--brand);
  vertical-align: middle;
  animation: blink-cursor 1s steps(1) infinite;
}

@keyframes blink-cursor {
  50% {
    opacity: 0;
  }
}

.chat-input-area {
  padding: 14px 20px;
  border-top: 1px solid rgba(203, 213, 225, 0.45);
  background: rgba(255, 255, 255, 0.68);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chat-input-area :deep(.el-textarea__inner) {
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-primary);
  border-radius: 12px;
}

.chat-input-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
}

.chat-input-hint {
  font-size: 12px;
  color: var(--app-muted);
}
</style>
