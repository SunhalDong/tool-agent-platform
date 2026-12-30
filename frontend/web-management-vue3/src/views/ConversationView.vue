<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Delete, EditPen } from '@element-plus/icons-vue'
import { getCurrentUserId } from '@/utils/agent'
import { renderMarkdown } from '@/utils/markdown'
import { currentTheme } from '@/utils/theme'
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
// 延迟创建草稿态（类似 Gemini）：点击“新建会话”直接进入待发送对话，发送首句时才落库并自动提炼标题
const draftAgentId = ref<number | null>(null)
const draftAgentLocked = ref(false)
const isDraftMode = computed(() => activeId.value === null && draftAgentId.value !== null)
const hasWorkspace = computed(() => activeId.value !== null || draftAgentId.value !== null)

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
  draftAgentId.value = null
  draftAgentLocked.value = false
  activeId.value = id
  fetchActiveConversation(id)
}

async function loadDraftAgentPreview(targetAgentId: number) {
  msgLoading.value = true
  try {
    const agent = await getAgentDetail(targetAgentId)
    if (draftAgentId.value !== targetAgentId || activeId.value !== null) return
    const activeSkills = (agent.skills || [])
      .filter((s) => s.enabled === 1)
      .map((s) => ({
        skillId: s.skillId,
        name: s.name,
        description: s.description,
        version: s.version,
        enabled: s.enabled,
        sortOrder: s.sortOrder,
      }))
    const activeTools = (agent.tools || [])
      .filter((t) => t.enabled === 1 && t.status === 1 && t.toolType === 'MCP')
      .map((t) => ({
        toolId: t.toolId,
        toolCode: t.toolCode,
        name: t.name,
        description: t.description,
        toolType: t.toolType,
        mcpServerId: t.mcpServerId,
        status: t.status,
        enabled: t.enabled,
      }))
    detail.value = {
      id: 0,
      agentId: agent.id,
      userId: getCurrentUserId() ?? 0,
      title: '新对话',
      status: 1,
      agentName: agent.name,
      agentAvatar: agent.avatar,
      openingMessage: agent.openingMessage,
      suggestedQuestions: agent.suggestedQuestions || [],
      activeSkills,
      activeTools,
    }
  } catch {
    if (draftAgentId.value !== targetAgentId || activeId.value !== null) return
    detail.value = {
      id: 0,
      agentId: targetAgentId,
      userId: getCurrentUserId() ?? 0,
      title: '新对话',
      status: 1,
      agentName: agentNameMap.value.get(targetAgentId) || `智能体 #${targetAgentId}`,
      openingMessage: null,
      suggestedQuestions: [],
      activeSkills: [],
      activeTools: [],
    }
  } finally {
    msgLoading.value = false
  }
}

async function startNewDraftConversation(targetAgentId?: number) {
  if (streaming.value) {
    ElMessage.warning('当前会话正在生成中，请先停止生成')
    return
  }
  const explicit = typeof targetAgentId === 'number' && targetAgentId > 0 ? targetAgentId : null
  const chosenAgentId =
    explicit ?? detail.value?.agentId ?? scopedAgentId.value ?? agentList.value[0]?.id ?? null
  if (!chosenAgentId) {
    ElMessage.warning('请先在 Agent 管理中创建一个智能体')
    return
  }
  activeId.value = null
  messages.value = []
  selectedTraceTurn.value = null
  draftAgentId.value = chosenAgentId
  draftAgentLocked.value = explicit !== null
  if (collapsedAgentIds.value.has(chosenAgentId)) {
    const next = new Set(collapsedAgentIds.value)
    next.delete(chosenAgentId)
    collapsedAgentIds.value = next
  }
  await loadDraftAgentPreview(chosenAgentId)
}

async function handleDraftAgentChange(nextAgentId: number) {
  if (!nextAgentId || streaming.value) return
  draftAgentId.value = nextAgentId
  await loadDraftAgentPreview(nextAgentId)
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
  if (!activeId.value && !draftAgentId.value) {
    ElMessage.warning('请先选择或新建一个会话')
    return
  }
  if (!content || streaming.value) return

  inputValue.value = ''
  streaming.value = true

  // 草稿态发送首句：自动落库会话（默认标题“新对话”，由后端异步提炼摘要标题）
  let convId = activeId.value
  if (!convId && draftAgentId.value) {
    try {
      const created = await createConversation({
        agentId: draftAgentId.value,
      })
      convId = created.id
      activeId.value = convId
      draftAgentId.value = null
      draftAgentLocked.value = false
      if (detail.value) {
        detail.value = {
          ...detail.value,
          id: created.id,
          title: created.title || '新对话',
          createdAt: created.createdAt,
          updatedAt: created.updatedAt,
        }
      }
      conversations.value = [created, ...conversations.value.filter((c) => c.id !== created.id)]
      total.value = Math.max(total.value + 1, conversations.value.length)
    } catch (err) {
      inputValue.value = content
      streaming.value = false
      ElMessage.error(err instanceof Error ? err.message : '创建会话失败')
      return
    }
  }
  if (!convId) {
    streaming.value = false
    return
  }

  const tempUserId = `temp-user-${Date.now()}`
  const tempAssistantId = `temp-assistant-${Date.now()}`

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
      onTitle: (payload) => {
        const nextTitle = payload?.title?.trim()
        if (!nextTitle) return
        if (detail.value && (payload.conversationId === undefined || detail.value.id === payload.conversationId)) {
          detail.value.title = nextTitle
        }
        const targetConv = conversations.value.find(
          (c) => c.id === (payload.conversationId ?? convId),
        )
        if (targetConv) {
          targetConv.title = nextTitle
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
        fetchConversations(1).then((records) => {
          const updated = records.find((c) => c.id === convId)
          if (updated?.title && detail.value && detail.value.id === convId) {
            detail.value.title = updated.title
          }
        })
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
  if (e.isComposing || e.shiftKey) return
  e.preventDefault()
  handleSend()
}

async function initForCurrentScope() {
  const agentId = scopedAgentId.value
  activeId.value = null
  draftAgentId.value = null
  draftAgentLocked.value = false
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
      await startNewDraftConversation(agentId)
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
  <div class="conversation-page" :data-view-theme="currentTheme">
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
        <el-button type="primary" style="width: 100%" @click="startNewDraftConversation()">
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
              @click.stop="startNewDraftConversation(group.agentId)"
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
              <div class="conv-item-head">
                <div class="conv-item-title" :title="conv.title || '未命名会话'">
                  {{ conv.title || '未命名会话' }}
                </div>
                <div class="conv-item-actions" @click.stop>
                  <button
                    type="button"
                    class="conv-action-btn"
                    title="重命名会话"
                    aria-label="重命名会话"
                    @click="openRenameDialog(conv.id, conv.title)"
                  >
                    <el-icon><EditPen /></el-icon>
                  </button>
                  <button
                    type="button"
                    class="conv-action-btn danger"
                    title="删除会话"
                    aria-label="删除会话"
                    @click="handleDelete(conv.id)"
                  >
                    <el-icon><Delete /></el-icon>
                  </button>
                </div>
              </div>
              <div class="conv-item-meta">
                <el-tag :type="conv.status === 1 ? 'success' : 'info'" size="small" class="conv-status-tag">
                  {{ conv.status === 1 ? '进行中' : '已结束' }}
                </el-tag>
                <span class="conv-time">{{ formatTime(conv.updatedAt || conv.createdAt) }}</span>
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
      <div v-if="!hasWorkspace" class="chat-empty-state">
        <div class="empty-icon">AI</div>
        <div>请选择左侧会话，或点击「新建会话」开始对话</div>
      </div>

      <template v-else>
        <header class="chat-header">
          <div class="chat-header-left">
            <span class="chat-title">
              {{ isDraftMode ? '新对话' : detail?.title || `会话 #${activeId}` }}
            </span>
            <el-tag v-if="isDraftMode" type="info" effect="plain" size="small">
              发送首句后自动命名
            </el-tag>
            <el-button
              v-else-if="activeId"
              text
              size="small"
              type="primary"
              @click="openRenameDialog(activeId, detail?.title ?? '')"
            >
              改标题
            </el-button>
            <el-select
              v-if="isDraftMode && !draftAgentLocked && agentList.length > 0"
              :model-value="draftAgentId ?? undefined"
              size="small"
              filterable
              placeholder="选择智能体"
              style="width: 170px"
              @change="handleDraftAgentChange"
            >
              <el-option
                v-for="agent in agentList"
                :key="agent.id"
                :label="agent.name"
                :value="agent.id"
              />
            </el-select>
            <el-tag v-else-if="detail?.agentName" size="small">{{ detail.agentName }}</el-tag>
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
              v-if="activeId"
              size="small"
              @click="fetchActiveConversation(activeId)"
            >
              刷新
            </el-button>
          </div>
        </header>

        <div ref="messagesContainerRef" v-loading="msgLoading" class="chat-messages">
          <div class="chat-messages-inner">
            <div v-if="chatMessages.length === 0" class="chat-empty-state">
              <div class="empty-icon active">AI</div>
              <h2 class="empty-agent-name">{{ detail?.agentName || '智能体工作台' }}</h2>
              <div class="chat-opening">
                {{ detail?.openingMessage || '你好！输入消息开始对话。' }}
              </div>
              <div
                v-if="detail?.suggestedQuestions && detail.suggestedQuestions.length > 0"
                class="chat-suggestions"
              >
                <button
                  v-for="(q, idx) in detail.suggestedQuestions"
                  :key="idx"
                  type="button"
                  class="suggestion-card"
                  @click="handleSend(q)"
                >
                  <span class="suggestion-text">{{ q }}</span>
                  <span class="suggestion-arrow" aria-hidden="true">↗</span>
                </button>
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
        </div>

        <div class="chat-input-area">
          <div class="chat-composer">
            <el-input
              v-model="inputValue"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 6 }"
              :disabled="streaming || detail?.status === 0"
              placeholder="输入消息，Enter 发送，Shift + Enter 换行..."
              @keydown.enter="handleEnterKey"
            />
            <div class="chat-input-actions">
              <span class="chat-input-hint">
                {{ detail?.status === 0 ? '该会话已结束' : 'Enter 发送 · Shift + Enter 换行' }}
              </span>
              <el-button v-if="streaming" type="danger" round @click="handleStop">
                停止生成
              </el-button>
              <el-button
                v-else
                type="primary"
                round
                :disabled="!inputValue.trim() || detail?.status === 0"
                @click="handleSend()"
              >
                发送消息
              </el-button>
            </div>
          </div>
        </div>
      </template>
    </section>

    <!-- 右侧独立分栏：MCP 工具调用记录 & Skill/MCP 能力 -->
    <aside v-if="hasWorkspace && inspectorOpen" class="conversation-inspector">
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
  position: relative;
  display: flex;
  width: 100%;
  height: calc(100vh - 24px);
  min-height: 580px;
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-xl);
  overflow: hidden;
  box-shadow: var(--shadow-sm);
  font-size: 14px;
  color: var(--text-primary);
}

.conversation-sidebar {
  width: 270px;
  min-width: 248px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border-right: 1px solid var(--divider-soft);
  background: var(--surface-pane);
}

.sidebar-top {
  padding: 14px;
  border-bottom: 1px solid var(--divider-soft);
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: var(--surface-card);
}

.scoped-agent-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 6px 10px;
  border-radius: 10px;
  background: var(--brand-soft);
  border: 1px solid var(--brand-border);
  font-size: 13px;
  color: var(--brand-deep);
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
  background: var(--surface-card);
  border: 1px solid var(--glass-border);
  cursor: pointer;
  user-select: none;
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .agent-group-header:hover {
    background: var(--surface-card-strong);
  }
}

.agent-group-header:active {
  transform: scale(0.98);
}

.agent-group-header.focused {
  background: var(--brand-soft);
  border-color: var(--brand-border);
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
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary);
  background: var(--surface-card-strong);
  border: 1px solid var(--divider-soft);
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
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 9px 11px 9px 12px;
  margin-bottom: 4px;
  border-radius: 12px;
  border: 1px solid transparent;
  cursor: pointer;
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease;
}

.conv-item.active::before {
  content: '';
  position: absolute;
  left: 3px;
  top: 10px;
  bottom: 10px;
  width: 3px;
  border-radius: 999px;
  background: var(--brand);
}

@media (hover: hover) and (pointer: fine) {
  .conv-item:hover {
    background: var(--surface-card);
    border-color: var(--glass-border);
  }
}

.conv-item:active {
  transform: scale(0.985);
}

.conv-item.active {
  background: var(--brand-soft);
  border-color: var(--brand-border);
}

.conv-item-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  min-height: 24px;
  min-width: 0;
}

.conv-item-title {
  flex: 1;
  min-width: 0;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--text-primary);
  line-height: 1.45;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.conv-item.active .conv-item-title {
  color: var(--brand);
  font-weight: 600;
}

.conv-item-actions {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

@media (hover: hover) and (pointer: fine) {
  .conv-item:not(:hover):not(.active) .conv-item-actions {
    display: none;
  }
}

.conv-action-btn {
  width: 24px;
  height: 24px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--app-muted);
  font-size: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .conv-action-btn:hover {
    background: var(--surface-card-strong);
    color: var(--brand);
  }

  .conv-action-btn.danger:hover {
    background: rgba(239, 68, 68, 0.12);
    color: #ef4444;
  }
}

.conv-action-btn:active {
  transform: scale(0.92);
}

.conv-item-meta {
  width: 100%;
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
  color: var(--app-muted);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-width: 0;
}

.conv-status-tag {
  flex-shrink: 0;
}

.conv-time {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sidebar-footer {
  padding: 10px;
  border-top: 1px solid var(--divider-soft);
  display: flex;
  justify-content: center;
  background: var(--surface-card);
}

.conversation-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  background: transparent;
}

.chat-header {
  height: 58px;
  padding: 0 20px;
  border-bottom: 1px solid var(--divider-soft);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: var(--surface-card);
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
  letter-spacing: -0.015em;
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
  background: rgba(245, 158, 11, 0.13);
  color: #d97706;
  font-size: 12px;
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  line-height: 20px;
  cursor: pointer;
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .tool-badge-btn:hover {
    background: rgba(245, 158, 11, 0.22);
    border-color: rgba(245, 158, 11, 0.55);
  }
}

.tool-badge-btn:active {
  transform: scale(0.97);
}

.tool-badge-btn.active {
  background: rgba(245, 158, 11, 0.22);
  border-color: #f59e0b;
}

.tool-badge-btn.running {
  background: var(--brand-soft);
  border-color: var(--brand-border);
  color: var(--brand);
}

.tool-badge-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: currentColor;
}

.conversation-inspector {
  width: 320px;
  min-width: 288px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border-left: 1px solid var(--divider-soft);
  background: var(--surface-pane);
}

/* 中等及笔记本屏幕下，工具/Skill 面板以右侧浮层抽屉展开，绝不挤压主对话区宽度 */
@media (max-width: 1520px) {
  .conversation-inspector {
    position: absolute;
    top: 0;
    right: 0;
    bottom: 0;
    width: min(360px, 86vw);
    min-width: 0;
    z-index: 25;
    background: var(--surface-dialog);
    backdrop-filter: blur(22px) saturate(180%);
    -webkit-backdrop-filter: blur(22px) saturate(180%);
    box-shadow: -14px 0 36px -12px rgba(15, 23, 42, 0.22);
  }
}

.inspector-header {
  height: 58px;
  padding: 0 14px;
  border-bottom: 1px solid var(--divider-soft);
  background: var(--surface-card);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.inspector-tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  background: var(--surface-muted);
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
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    color var(--duration-fast) ease,
    box-shadow var(--duration-fast) ease;
}

.inspector-tab:active {
  transform: scale(0.97);
}

.inspector-tab.active {
  background: var(--surface-card-strong);
  color: var(--text-primary);
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(var(--brand-rgb), 0.12);
}

.inspector-count {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  padding: 0 6px;
  border-radius: 8px;
  background: var(--divider-soft);
  color: var(--text-secondary);
  line-height: 18px;
}

.inspector-tab.active .inspector-count {
  background: var(--brand-soft);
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
  background: var(--brand-soft);
  border: 1px solid var(--brand-border);
  font-size: 13px;
  color: var(--brand-deep);
}

.trace-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.trace-card {
  background: var(--surface-card-strong);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-xs);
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
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary);
  background: var(--surface-muted);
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
  font-variant-numeric: tabular-nums;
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
  color: #ef4444;
}

.trace-card pre {
  margin: 0;
  padding: 8px 10px;
  background: var(--surface-code);
  border: 1px solid var(--divider-soft);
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
  color: #ef4444;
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
  background: var(--surface-subtle);
  border: 1px dashed var(--border-strong);
  border-radius: 12px;
}

.capability-card {
  background: var(--surface-card-strong);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-xs);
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
  padding: 20px 24px 14px;
  background: var(--surface-subtle);
}

.chat-messages-inner {
  width: 100%;
  min-height: 100%;
  display: flex;
  flex-direction: column;
}

.chat-empty-state {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  font-size: 14px;
  color: var(--app-muted);
  text-align: center;
  padding: 24px 12px;
}

.empty-icon {
  width: 56px;
  height: 56px;
  flex-shrink: 0;
  border-radius: 18px;
  background: rgba(148, 163, 184, 0.35);
  color: #ffffff;
  font-size: 17px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
}

.empty-icon.active {
  background: var(--brand-gradient);
  box-shadow: 0 12px 28px -4px rgba(var(--brand-rgb), 0.34);
}

.empty-agent-name {
  font-size: 20px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.chat-opening {
  max-width: 560px;
  font-size: 14px;
  line-height: 1.65;
  color: var(--text-body);
  background: var(--surface-card-strong);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-sm);
  border-radius: 16px;
  padding: 14px 20px;
}

.chat-suggestions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  width: 100%;
  max-width: 600px;
  margin-top: 4px;
}

.suggestion-card {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 13px;
  border: 1px solid var(--glass-border);
  background: var(--surface-card);
  color: var(--text-body);
  font-size: 13px;
  line-height: 1.5;
  text-align: left;
  cursor: pointer;
  box-shadow: var(--shadow-xs);
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease,
    color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .suggestion-card:hover {
    background: var(--surface-card-strong);
    border-color: var(--brand-border);
    color: var(--brand);
    transform: translateY(-1px);
  }
}

.suggestion-card:active {
  transform: scale(0.98);
}

.suggestion-text {
  flex: 1;
  min-width: 0;
}

.suggestion-arrow {
  color: var(--text-faint);
  font-size: 13px;
  flex-shrink: 0;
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
  box-shadow: 0 4px 12px rgba(var(--brand-rgb), 0.26);
}

.msg-avatar.assistant {
  background: var(--assistant-gradient);
  box-shadow: 0 4px 12px rgba(var(--brand-accent-rgb), 0.24);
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
  box-shadow: 0 6px 18px -4px rgba(var(--brand-rgb), 0.34);
}

.msg-row.assistant .msg-bubble {
  background: var(--surface-card-strong);
  color: var(--text-primary);
  border: 1px solid var(--glass-border);
  border-top-left-radius: 5px;
  box-shadow: var(--shadow-xs);
}

.msg-row.system .msg-bubble {
  background: rgba(245, 158, 11, 0.14);
  color: #d97706;
  border: 1px solid rgba(245, 158, 11, 0.35);
  font-size: 13px;
}

.msg-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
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
  padding: 12px 24px 18px;
  background: var(--surface-subtle);
}

.chat-composer {
  width: 100%;
  padding: 10px 12px 10px 14px;
  border-radius: 18px;
  background: var(--surface-card-strong);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-sm);
  display: flex;
  flex-direction: column;
  gap: 8px;
  transition:
    border-color var(--duration-fast) ease,
    box-shadow var(--duration-ui) var(--ease-out);
}

.chat-composer:focus-within {
  border-color: var(--brand-border);
  box-shadow:
    0 0 0 3px rgba(var(--brand-rgb), 0.14),
    var(--shadow-md);
}

.chat-composer :deep(.el-textarea__inner) {
  padding: 4px 2px;
  font-size: 14px;
  line-height: 1.6;
  color: var(--text-primary);
  background: transparent !important;
  box-shadow: none !important;
  border-radius: 0 !important;
  resize: none;
}

.chat-input-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding-top: 6px;
  border-top: 1px solid var(--divider-soft);
}

.chat-input-hint {
  font-size: 12px;
  color: var(--text-faint);
}

@media (max-width: 920px) {
  .conversation-page {
    height: calc(100vh - 86px);
  }

  .chat-suggestions {
    grid-template-columns: 1fr;
  }
}

@media (prefers-reduced-motion: reduce) {
  .agent-group-header:active,
  .conv-item:active,
  .tool-badge-btn:active,
  .inspector-tab:active,
  .suggestion-card:hover,
  .suggestion-card:active {
    transform: none;
  }
}

/* 「宣纸墨韵」对话工作台书信排版细节 */
.conversation-page[data-view-theme='ink'] .chat-title,
.conversation-page[data-view-theme='ink'] .empty-agent-name {
  font-family: var(--font-display);
}

.conversation-page[data-view-theme='ink'] .empty-icon.active {
  border-radius: 8px;
  background: #b93a2b;
  font-family: var(--font-display);
  box-shadow:
    inset 0 0 0 2px rgba(252, 250, 244, 0.45),
    0 6px 18px -4px rgba(185, 58, 43, 0.3);
}

.conversation-page[data-view-theme='ink'] .msg-avatar {
  border-radius: 6px;
  font-family: var(--font-display);
}

.conversation-page[data-view-theme='ink'] .msg-row.user .msg-bubble {
  border-radius: 8px 2px 8px 8px;
  background: #1c1917;
  color: #fcfaf4;
  box-shadow: 0 3px 10px -2px rgba(28, 25, 23, 0.18);
}

.conversation-page[data-view-theme='ink'] .msg-row.assistant .msg-bubble {
  border-radius: 2px 8px 8px 8px;
  background: #fffdf8;
  border: 1px solid rgba(36, 33, 29, 0.14);
  border-left: 2.5px solid rgba(185, 58, 43, 0.62);
  box-shadow: 0 2px 8px rgba(28, 25, 23, 0.05);
}

.conversation-page[data-view-theme='ink'] .chat-composer {
  border-radius: 10px;
  background: #fffdf8;
  border: 1px solid rgba(36, 33, 29, 0.18);
}

.conversation-page[data-view-theme='ink'] .suggestion-card {
  border-radius: 6px;
  background: #fcfaf4;
}

/* 「克劳德暖笺 · Claude.ai」标志性衬线阅读对话布局 */
.conversation-page[data-view-theme='claude'] {
  background: #faf9f5;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: 1px solid rgba(31, 30, 29, 0.09);
  box-shadow: 0 2px 10px rgba(31, 30, 29, 0.04);
}

.conversation-page[data-view-theme='claude'] .conversation-sidebar,
.conversation-page[data-view-theme='claude'] .conversation-inspector {
  background: #f3f1e9;
}

.conversation-page[data-view-theme='claude'] .sidebar-top,
.conversation-page[data-view-theme='claude'] .sidebar-footer,
.conversation-page[data-view-theme='claude'] .chat-header,
.conversation-page[data-view-theme='claude'] .inspector-header {
  background: #faf9f5;
}

.conversation-page[data-view-theme='claude'] .chat-title,
.conversation-page[data-view-theme='claude'] .empty-agent-name {
  font-family: var(--font-display);
  font-weight: 600;
}

.conversation-page[data-view-theme='claude'] .empty-agent-name {
  font-size: 24px;
}

.conversation-page[data-view-theme='claude'] .empty-icon.active {
  background: #c96442;
  font-family: var(--font-display);
  box-shadow: 0 8px 20px -6px rgba(201, 100, 66, 0.35);
}

.conversation-page[data-view-theme='claude'] .chat-messages,
.conversation-page[data-view-theme='claude'] .chat-input-area {
  background: #faf9f5;
}

/* 用户消息：Claude 招牌暖石柔胶囊（深炭字，不抢阅读焦点） */
.conversation-page[data-view-theme='claude'] .msg-avatar.user {
  background: #2f2d2a;
  box-shadow: none;
}

.conversation-page[data-view-theme='claude'] .msg-avatar.assistant {
  background: #c96442;
  font-family: var(--font-display);
  box-shadow: none;
}

.conversation-page[data-view-theme='claude'] .msg-row.user .msg-bubble {
  background: #eae8df;
  color: #1f1e1d;
  border: 1px solid rgba(31, 30, 29, 0.06);
  border-radius: 18px 4px 18px 18px;
  box-shadow: none;
}

/* AI 回复：克劳德暖白纸笺样式，饱满清晰且保持文学衬线阅读感 */
.conversation-page[data-view-theme='claude'] .msg-row.assistant .msg-body {
  max-width: 86%;
}

.conversation-page[data-view-theme='claude'] .msg-row.assistant .msg-bubble {
  background: #ffffff;
  border: 1px solid rgba(31, 30, 29, 0.08);
  box-shadow: 0 1px 3px rgba(31, 30, 29, 0.04);
  padding: 13px 18px;
  border-radius: 4px 16px 16px 16px;
}

@media (max-width: 1520px) {
  .conversation-page[data-view-theme='claude'] .conversation-inspector {
    background: #faf9f5;
    backdrop-filter: none;
    -webkit-backdrop-filter: none;
  }
}

/* Claude 招牌悬浮大圆角纯白输入框 */
.conversation-page[data-view-theme='claude'] .chat-composer {
  border-radius: 22px;
  padding: 12px 14px 10px 18px;
  background: #ffffff;
  border: 1px solid rgba(31, 30, 29, 0.13);
  box-shadow: 0 6px 24px -8px rgba(31, 30, 29, 0.09);
}

.conversation-page[data-view-theme='claude'] .chat-composer:focus-within {
  border-color: rgba(201, 100, 66, 0.5);
  box-shadow:
    0 0 0 3px rgba(201, 100, 66, 0.12),
    0 8px 26px -8px rgba(31, 30, 29, 0.1);
}

.conversation-page[data-view-theme='claude'] .suggestion-card {
  background: #ffffff;
  border-color: rgba(31, 30, 29, 0.1);
  border-radius: 14px;
}

/* 「轻盈雾白 · WorkBuddy」清淡桌面工作台对话样式 */
.conversation-page[data-view-theme='workbuddy'] {
  background: #ffffff;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: 1px solid #e6e9ef;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.04);
}

.conversation-page[data-view-theme='workbuddy'] .conversation-sidebar,
.conversation-page[data-view-theme='workbuddy'] .conversation-inspector {
  background: #f8f9fb;
}

.conversation-page[data-view-theme='workbuddy'] .sidebar-top,
.conversation-page[data-view-theme='workbuddy'] .sidebar-footer,
.conversation-page[data-view-theme='workbuddy'] .chat-header,
.conversation-page[data-view-theme='workbuddy'] .inspector-header {
  background: #ffffff;
}

.conversation-page[data-view-theme='workbuddy'] .chat-messages,
.conversation-page[data-view-theme='workbuddy'] .chat-input-area {
  background: #ffffff;
}

.conversation-page[data-view-theme='workbuddy'] .empty-icon.active {
  background: #181b20;
  box-shadow: 0 6px 16px -4px rgba(16, 24, 40, 0.22);
}

.conversation-page[data-view-theme='workbuddy'] .msg-avatar.user {
  background: #344054;
  box-shadow: none;
}

.conversation-page[data-view-theme='workbuddy'] .msg-avatar.assistant {
  background: #4f6ef7;
  box-shadow: none;
}

/* 用户气泡：清淡浅雾蓝底 + 深炭字，长对话清爽不刺眼 */
.conversation-page[data-view-theme='workbuddy'] .msg-row.user .msg-bubble {
  background: #eef2ff;
  color: #181b20;
  border: 1px solid rgba(79, 110, 247, 0.16);
  border-radius: 14px 4px 14px 14px;
  box-shadow: none;
}

/* AI 气泡：极净微灰描边白卡 */
.conversation-page[data-view-theme='workbuddy'] .msg-row.assistant .msg-bubble {
  background: #fafbfc;
  color: #181b20;
  border: 1px solid #eaecf0;
  border-radius: 4px 14px 14px 14px;
  box-shadow: none;
}

.conversation-page[data-view-theme='workbuddy'] .chat-composer {
  border-radius: 14px;
  background: #ffffff;
  border: 1px solid #dce0e8;
  box-shadow: 0 2px 10px -2px rgba(16, 24, 40, 0.05);
}

.conversation-page[data-view-theme='workbuddy'] .chat-composer:focus-within {
  border-color: rgba(79, 110, 247, 0.55);
  box-shadow:
    0 0 0 3px rgba(79, 110, 247, 0.11),
    0 4px 14px -4px rgba(16, 24, 40, 0.08);
}

.conversation-page[data-view-theme='workbuddy'] .suggestion-card {
  background: #f9fafb;
  border-color: #e6e9ef;
  border-radius: 11px;
}

@media (max-width: 1520px) {
  .conversation-page[data-view-theme='workbuddy'] .conversation-inspector {
    background: #ffffff;
    backdrop-filter: none;
    -webkit-backdrop-filter: none;
  }
}
</style>
