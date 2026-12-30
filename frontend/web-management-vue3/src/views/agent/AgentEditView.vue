<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { ArrowLeft, Bottom, Delete, Plus, Top } from '@element-plus/icons-vue'
import TagPicker from '@/components/agent/TagPicker.vue'
import {
  createConversation,
  stopGeneration,
  streamChat,
  type ActiveSkillVO,
  type ActiveToolVO,
} from '@/api/conversation'
import {
  bindAgentMcp,
  bindAgentSkills,
  bindAgentTools,
  createAgent,
  getAgentDetail,
  getAgentOptions,
  publishAgent,
  updateAgent,
  uploadAgentAvatar,
} from '@/api/agent'
import type {
  AgentDetailVO,
  AgentOptionsVO,
  AgentSaveRequest,
  AgentSkillBindingVO,
  McpOptionVO,
  ModelProviderVO,
  TagVO,
} from '@/api/agent'
import {
  AGENT_STATUS,
  AGENT_TYPE,
  EDIT_MODE,
  FLAG,
  OUTPUT_FORMAT,
  agentStatusLabel,
  agentStatusTagType,
  agentTypeLabel,
} from '@/constants/agent'
import { formatAgentDate, getCurrentUserId, trimToNull } from '@/utils/agent'
import { renderMarkdown } from '@/utils/markdown'

interface AgentForm {
  name: string
  description: string
  avatar: string
  systemPrompt: string
  modelProvider: string
  modelName: string
  temperature: number
  topP: number
  maxTokens: number
  historyRounds: number
  outputFormat: string
  openingMessage: string
  suggestedQuestions: string[]
  deepThinking: number
  agentType: string
  editMode: string
  tagIds: number[]
  isPublic: number
}

interface DebugToolCall {
  key: string
  toolCallId?: string | null
  toolName: string
  toolArguments?: unknown
  resultContent?: string | null
  toolStatus?: number | null
  durationMs?: number | null
  errorMessage?: string | null
}

interface DebugMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  streaming?: boolean
  error?: boolean
  tokenUsage?: number
  toolCalls?: DebugToolCall[]
  showTools?: boolean
}

const DEBUG_TOOL_STATUS_MAP: Record<number, { text: string; type: 'primary' | 'success' | 'danger' }> = {
  0: { text: '执行中', type: 'primary' },
  1: { text: '成功', type: 'success' },
  2: { text: '失败', type: 'danger' },
}

const route = useRoute()
const router = useRouter()
const initialId = () => {
  const raw = route.params.id
  if (typeof raw !== 'string' || !raw.trim()) return null
  const n = Number(raw)
  return Number.isFinite(n) ? n : null
}
const agentId = ref<number | null>(initialId())
const currentUserId = getCurrentUserId()
const loading = ref(false)
const saving = ref(false)
const publishing = ref(false)
const avatarUploading = ref(false)
const detail = ref<AgentDetailVO | null>(null)
const readOnly = computed(() => !!detail.value && detail.value.ownerId !== currentUserId)
const debugInput = ref('')
const debugMessages = ref<DebugMessage[]>([])
const debugSending = ref(false)
const debugConversationId = ref<number | null>(null)
const debugConversationTitle = ref('')
const debugMessagesRef = ref<HTMLElement | null>(null)
const debugActiveSkills = ref<ActiveSkillVO[]>([])
const debugActiveTools = ref<ActiveToolVO[]>([])
let debugAbortController: AbortController | null = null

const form = reactive<AgentForm>({
  name: '',
  description: '',
  avatar: '',
  systemPrompt: '',
  modelProvider: '',
  modelName: '',
  temperature: 0.7,
  topP: 1,
  maxTokens: 2048,
  historyRounds: 10,
  outputFormat: OUTPUT_FORMAT.MARKDOWN,
  openingMessage: '',
  suggestedQuestions: [],
  deepThinking: FLAG.OFF,
  agentType: AGENT_TYPE.CHAT,
  editMode: EDIT_MODE.SINGLE,
  tagIds: [],
  isPublic: FLAG.OFF,
})

const options = ref<AgentOptionsVO>({
  mcpServers: [],
  standaloneTools: [],
  skills: [],
  tags: [],
  modelProviders: [],
  defaultModelProvider: null,
  defaultModelName: null,
})
const mcpServerIds = ref<number[]>([])
const authorizedToolIds = ref<number[]>([])
const skillBindings = ref<AgentSkillBindingVO[]>([])
const selectedProvider = computed<ModelProviderVO | null>(() => {
  return options.value.modelProviders.find((provider) => provider.code === form.modelProvider) ?? null
})
const availableModels = computed(() => selectedProvider.value?.models ?? [])

function selectProvider(provider: ModelProviderVO | undefined) {
  if (!provider) return
  form.modelProvider = provider.code
  form.modelName = provider.defaultModel || provider.models[0]?.id || ''
}

function handleProviderChange(providerCode: string) {
  selectProvider(options.value.modelProviders.find((provider) => provider.code === providerCode))
}

function ensureModelSelection() {
  let provider = options.value.modelProviders.find((item) => item.code === form.modelProvider)
  if (!provider) {
    const fallbackCode = options.value.defaultModelProvider || options.value.modelProviders[0]?.code
    provider = options.value.modelProviders.find((item) => item.code === fallbackCode) || options.value.modelProviders[0]
    selectProvider(provider)
    return
  }
  if (!provider.models.some((model) => model.id === form.modelName)) {
    form.modelName = provider.defaultModel || provider.models[0]?.id || ''
  }
}

function applyDetail(d: AgentDetailVO) {
  form.name = d.name || ''
  form.description = d.description || ''
  form.avatar = d.avatar || ''
  form.systemPrompt = d.systemPrompt || ''
  form.modelProvider = d.modelProvider || options.value.defaultModelProvider || ''
  form.modelName = d.modelName || options.value.defaultModelName || ''
  form.temperature = Number(d.temperature ?? 0.7)
  form.topP = Number(d.topP ?? 1)
  form.maxTokens = d.maxTokens ?? 2048
  form.historyRounds = d.historyRounds ?? 10
  form.outputFormat = d.outputFormat || OUTPUT_FORMAT.MARKDOWN
  form.openingMessage = d.openingMessage || ''
  form.suggestedQuestions = [...(d.suggestedQuestions || [])]
  form.deepThinking = d.deepThinking ?? FLAG.OFF
  form.agentType = d.agentType || AGENT_TYPE.CHAT
  form.editMode = d.editMode || EDIT_MODE.SINGLE
  form.tagIds = (d.tags || []).map((t) => t.id)
  form.isPublic = d.isPublic ?? FLAG.OFF
  mcpServerIds.value = (d.mcpServers || []).map((s) => s.id)
  authorizedToolIds.value = (d.tools || []).filter((t) => t.enabled === FLAG.ON).map((t) => t.toolId)
  skillBindings.value = (d.skills || []).map((s) => ({ ...s }))
}

async function refreshDetail() {
  if (agentId.value == null) return
  const d = await getAgentDetail(agentId.value)
  detail.value = d
  applyDetail(d)
}

onMounted(async () => {
  loading.value = true
  try {
    options.value = await getAgentOptions()
    if (agentId.value != null) {
      await refreshDetail()
    } else {
      form.modelProvider = options.value.defaultModelProvider || ''
      form.modelName = options.value.defaultModelName || ''
    }
    ensureModelSelection()
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    loading.value = false
  }
})

const mountedMcpServers = computed<McpOptionVO[]>(() => {
  const lookup = new Map<number, McpOptionVO>()
  for (const item of options.value.mcpServers) lookup.set(item.id, item)
  for (const item of detail.value?.mcpServers || []) {
    if (!lookup.has(item.id)) {
      lookup.set(item.id, {
        id: item.id,
        name: item.name,
        description: item.description,
        transportType: '',
        status: item.status,
        tools: [],
      })
    }
  }
  return mcpServerIds.value.map((id) => lookup.get(id)).filter((x): x is McpOptionVO => !!x)
})

function isToolAuthorized(id: number) {
  return authorizedToolIds.value.includes(id)
}

function setToolAuthorized(id: number, value: boolean) {
  if (value) {
    if (!authorizedToolIds.value.includes(id)) authorizedToolIds.value.push(id)
  } else {
    authorizedToolIds.value = authorizedToolIds.value.filter((x) => x !== id)
  }
}

function onToolCheckChange(id: number, value: string | number | boolean) {
  setToolAuthorized(id, Boolean(value))
}

function pruneAuthorizedTools() {
  const allowed = new Set<number>(options.value.standaloneTools.map((t) => t.id))
  for (const server of mountedMcpServers.value) {
    for (const tool of server.tools) allowed.add(tool.id)
  }
  authorizedToolIds.value = authorizedToolIds.value.filter((id) => allowed.has(id))
}

function removeMcpServer(id: number) {
  mcpServerIds.value = mcpServerIds.value.filter((x) => x !== id)
  pruneAuthorizedTools()
}

const mcpDialogVisible = ref(false)
const mcpPickIds = ref<number[]>([])
function openMcpDialog() {
  mcpPickIds.value = [...mcpServerIds.value]
  mcpDialogVisible.value = true
}
function confirmMcpPick() {
  mcpServerIds.value = [...mcpPickIds.value]
  pruneAuthorizedTools()
  mcpDialogVisible.value = false
}

const skillDialogVisible = ref(false)
const skillPickIds = ref<number[]>([])
function openSkillDialog() {
  skillPickIds.value = skillBindings.value.map((s) => s.skillId)
  skillDialogVisible.value = true
}
function confirmSkillPick() {
  const existing = new Map(skillBindings.value.map((s) => [s.skillId, s]))
  const optionById = new Map(options.value.skills.map((s) => [s.id, s]))
  skillBindings.value = skillPickIds.value.map((id, index) => {
    const old = existing.get(id)
    if (old) return { ...old, sortOrder: index }
    const item = optionById.get(id)
    return {
      skillId: id,
      name: item?.name || `Skill#${id}`,
      description: item?.description ?? null,
      version: item?.version || '',
      enabled: FLAG.ON,
      sortOrder: index,
    }
  })
  skillDialogVisible.value = false
}
function removeSkill(index: number) {
  skillBindings.value.splice(index, 1)
  skillBindings.value.forEach((item, i) => (item.sortOrder = i))
}
function moveSkill(index: number, delta: number) {
  const target = index + delta
  if (target < 0 || target >= skillBindings.value.length) return
  const arr = [...skillBindings.value]
  const current = arr[index]
  const other = arr[target]
  if (!current || !other) return
  arr[index] = other
  arr[target] = current
  arr.forEach((item, i) => (item.sortOrder = i))
  skillBindings.value = arr
}

function addQuestion() {
  if (form.suggestedQuestions.length >= 20) {
    ElMessage.warning('引导问题最多 20 条')
    return
  }
  form.suggestedQuestions.push('')
}
function removeQuestion(index: number) {
  form.suggestedQuestions.splice(index, 1)
}

function onTagCreated(tag: TagVO) {
  if (!options.value.tags.some((item) => item.id === tag.id)) {
    options.value.tags.push(tag)
  }
}

async function handleAvatarUpload(uploadOptions: UploadRequestOptions) {
  const file = uploadOptions.file as File
  if (!['image/jpeg', 'image/png', 'image/gif', 'image/webp'].includes(file.type)) {
    ElMessage.warning('头像仅支持 jpg/jpeg/png/gif/webp 图片')
    return
  }
  if (file.size > 2 * 1024 * 1024) {
    ElMessage.warning('头像大小不能超过 2MB')
    return
  }
  avatarUploading.value = true
  try {
    const url = await uploadAgentAvatar(file)
    form.avatar = url
    ElMessage.success('头像上传成功')
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    avatarUploading.value = false
  }
}

function validateBasic() {
  const name = form.name.trim()
  if (!name) {
    ElMessage.warning('请输入 Agent 名称')
    return false
  }
  if (name.length > 15) {
    ElMessage.warning('Agent 名称不能超过15个字符')
    return false
  }
  const description = form.description.trim()
  if (!description) {
    ElMessage.warning('请输入 Agent 简介')
    return false
  }
  if (description.length > 60) {
    ElMessage.warning('Agent 简介不能超过60个字符')
    return false
  }
  if (!form.systemPrompt.trim()) {
    ElMessage.warning('请输入系统提示词')
    return false
  }
  if (!form.modelProvider) {
    ElMessage.warning('请选择模型厂商')
    return false
  }
  if (!availableModels.value.some((model) => model.id === form.modelName)) {
    ElMessage.warning('请选择当前厂商支持的模型')
    return false
  }
  return true
}

function buildPayload(): AgentSaveRequest {
  return {
    name: form.name.trim(),
    description: trimToNull(form.description),
    avatar: trimToNull(form.avatar),
    systemPrompt: form.systemPrompt.trim() ? form.systemPrompt : null,
    modelProvider: trimToNull(form.modelProvider),
    modelName: trimToNull(form.modelName),
    temperature: Number(form.temperature),
    topP: Number(form.topP),
    maxTokens: Number(form.maxTokens),
    historyRounds: Number(form.historyRounds),
    outputFormat: form.outputFormat,
    openingMessage: trimToNull(form.openingMessage),
    suggestedQuestions: form.suggestedQuestions.map((s) => s.trim()).filter(Boolean),
    deepThinking: Number(form.deepThinking),
    agentType: form.agentType || AGENT_TYPE.CHAT,
    editMode: form.editMode || EDIT_MODE.SINGLE,
    tagIds: [...form.tagIds],
    isPublic: Number(form.isPublic),
  }
}

async function saveAll(): Promise<number | null> {
  if (!validateBasic()) return null
  const payload = buildPayload()
  let id = agentId.value
  if (id == null) {
    id = await createAgent(payload)
    agentId.value = id
  } else {
    await updateAgent(id, payload)
  }
  await bindAgentMcp(id, [...mcpServerIds.value])
  await bindAgentTools(id, [...authorizedToolIds.value])
  await bindAgentSkills(
    id,
    skillBindings.value.map((s) => ({
      skillId: s.skillId,
      enabled: s.enabled,
      sortOrder: s.sortOrder,
    })),
  )
  return id
}

async function handleSave() {
  if (saving.value || publishing.value || debugSending.value) return
  saving.value = true
  const wasNew = agentId.value == null
  try {
    const id = await saveAll()
    if (id == null) return
    if (wasNew) {
      await router.replace({ name: 'agent-edit', params: { id } })
    }
    await refreshDetail()
    ElMessage.success('保存成功')
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    saving.value = false
  }
}

async function handlePublish() {
  if (saving.value || publishing.value || debugSending.value) return
  publishing.value = true
  const wasNew = agentId.value == null
  try {
    const id = await saveAll()
    if (id == null) return
    const result = await publishAgent(id)
    if (wasNew) {
      await router.replace({ name: 'agent-edit', params: { id } })
    }
    await refreshDetail()
    ElMessage.success(`发布成功，当前版本 ${result.publishedVersion}`)
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    publishing.value = false
  }
}

async function handleEnterChat() {
  if (saving.value || publishing.value || debugSending.value) return
  if (agentId.value == null) {
    ElMessage.warning('请先保存并发布 Agent 后再进入对话')
    return
  }
  saving.value = true
  try {
    const id = await saveAll()
    if (id == null) return
    await refreshDetail()
    if (detail.value?.status !== AGENT_STATUS.PUBLISHED) {
      ElMessage.warning('请先点击“发布版本”，发布后再进入对话')
      return
    }
    await router.push({ path: '/conversation', query: { agentId: id } })
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    saving.value = false
  }
}

const draftEnabledSkillNames = computed(() =>
  skillBindings.value.filter((s) => s.enabled === FLAG.ON).map((s) => s.name),
)

const draftAuthorizedToolNames = computed(() => {
  const idSet = new Set(authorizedToolIds.value)
  const names: string[] = []
  for (const server of mountedMcpServers.value) {
    for (const tool of server.tools) {
      if (idSet.has(tool.id)) names.push(tool.name)
    }
  }
  for (const tool of options.value.standaloneTools) {
    if (idSet.has(tool.id)) names.push(tool.name)
  }
  return names
})

const displayDebugSkills = computed(() =>
  debugActiveSkills.value.length > 0
    ? debugActiveSkills.value.map((s) => s.name)
    : draftEnabledSkillNames.value,
)

const displayDebugTools = computed(() =>
  debugActiveTools.value.length > 0
    ? debugActiveTools.value.map((t) => t.name)
    : draftAuthorizedToolNames.value,
)

function formatDebugJson(value: unknown): string {
  try {
    return JSON.stringify(value, null, 2)
  } catch {
    return String(value)
  }
}

function toggleDebugTools(message: DebugMessage) {
  message.showTools = !message.showTools
}

function handleDebugEnter(e: KeyboardEvent) {
  if (e.isComposing || e.shiftKey) return
  e.preventDefault()
  void handleSendDebug()
}

async function scrollDebugToBottom() {
  await nextTick()
  const el = debugMessagesRef.value
  if (el) el.scrollTop = el.scrollHeight
}

function useDebugQuestion(question: string) {
  if (readOnly.value || debugSending.value) return
  debugInput.value = question
  void handleSendDebug()
}

function resetDebugConversation() {
  if (debugSending.value) {
    ElMessage.warning('请先停止当前调试生成')
    return
  }
  debugConversationId.value = null
  debugConversationTitle.value = ''
  debugMessages.value = []
  debugActiveSkills.value = []
  debugActiveTools.value = []
  debugInput.value = ''
}

async function handleSendDebug() {
  const content = debugInput.value.trim()
  if (!content || debugSending.value || readOnly.value) return
  if (!validateBasic()) return

  debugSending.value = true
  const userTempId = `debug-user-${Date.now()}`
  const assistantTempId = `debug-assistant-${Date.now()}`
  const wasNew = agentId.value == null
  let stage: 'save' | 'chat' = 'save'

  try {
    const id = await saveAll()
    if (id == null) return
    if (wasNew) {
      await router.replace({ name: 'agent-edit', params: { id } })
    }
    await refreshDetail()

    stage = 'chat'
    let conversationId = debugConversationId.value
    if (conversationId == null) {
      const created = await createConversation({
        agentId: id,
        title: `调试：${form.name.trim() || 'Agent'}`,
      })
      conversationId = created.id
      debugConversationId.value = conversationId
      debugConversationTitle.value = created.title || `调试：${form.name.trim() || 'Agent'}`
    }

    debugInput.value = ''
    debugMessages.value.push(
      { id: userTempId, role: 'user', content },
      { id: assistantTempId, role: 'assistant', content: '', streaming: true, toolCalls: [], showTools: false },
    )
    await scrollDebugToBottom()

    debugAbortController = new AbortController()
    await streamChat(conversationId, content, {
      signal: debugAbortController.signal,
      onStart: (payload) => {
        if (Array.isArray(payload?.activeSkills)) {
          debugActiveSkills.value = payload.activeSkills
        }
        if (Array.isArray(payload?.activeTools)) {
          debugActiveTools.value = payload.activeTools
        }
      },
      onTitle: (payload) => {
        if (payload?.title?.trim()) {
          debugConversationTitle.value = payload.title.trim()
        }
      },
      onToolCall: (toolMsg) => {
        const target = debugMessages.value.find((item) => item.id === assistantTempId)
        if (!target || !toolMsg) return
        if (!target.toolCalls) target.toolCalls = []
        target.toolCalls.push({
          key: toolMsg.toolCallId || `call-${Date.now()}-${target.toolCalls.length}`,
          toolCallId: toolMsg.toolCallId,
          toolName: toolMsg.toolName || '未知工具',
          toolArguments: toolMsg.toolArguments,
          toolStatus: toolMsg.toolStatus ?? 0,
          durationMs: toolMsg.durationMs ?? null,
          errorMessage: toolMsg.errorMessage ?? null,
        })
        void scrollDebugToBottom()
      },
      onToolResult: (resultMsg) => {
        const target = debugMessages.value.find((item) => item.id === assistantTempId)
        if (!target || !resultMsg) return
        if (!target.toolCalls) target.toolCalls = []
        const matched = resultMsg.toolCallId
          ? target.toolCalls.find((c) => c.toolCallId === resultMsg.toolCallId)
          : undefined
        if (matched) {
          matched.resultContent = resultMsg.content ?? matched.resultContent
          if (resultMsg.toolStatus !== null && resultMsg.toolStatus !== undefined) {
            matched.toolStatus = resultMsg.toolStatus
          }
          if (resultMsg.durationMs !== null && resultMsg.durationMs !== undefined) {
            matched.durationMs = resultMsg.durationMs
          }
          if (resultMsg.errorMessage) {
            matched.errorMessage = resultMsg.errorMessage
          }
        } else {
          target.toolCalls.push({
            key: resultMsg.toolCallId || `result-${Date.now()}`,
            toolCallId: resultMsg.toolCallId,
            toolName: resultMsg.toolName || '未知工具',
            resultContent: resultMsg.content ?? null,
            toolStatus: resultMsg.toolStatus ?? 1,
            durationMs: resultMsg.durationMs ?? null,
            errorMessage: resultMsg.errorMessage ?? null,
          })
        }
        void scrollDebugToBottom()
      },
      onDelta: (payload) => {
        const target = debugMessages.value.find((item) => item.id === assistantTempId)
        if (!target || !payload?.content) return
        target.content += payload.content
        void scrollDebugToBottom()
      },
      onDone: (payload) => {
        const target = debugMessages.value.find((item) => item.id === assistantTempId)
        if (!target) return
        if (payload?.content !== undefined) target.content = payload.content
        if (payload?.tokenUsage !== undefined) target.tokenUsage = payload.tokenUsage
        target.streaming = false
      },
      onStopped: (payload) => {
        const target = debugMessages.value.find((item) => item.id === assistantTempId)
        if (!target) return
        if (payload?.content !== undefined) target.content = payload.content
        target.streaming = false
      },
      onError: (payload) => {
        const target = debugMessages.value.find((item) => item.id === assistantTempId)
        const message = payload?.message || '模型调用失败'
        if (target) {
          target.content = target.content || message
          target.streaming = false
          target.error = true
        }
        ElMessage.error(message)
      },
    })
  } catch (err) {
    if (stage === 'save') return
    const target = debugMessages.value.find((item) => item.id === assistantTempId)
    if (err instanceof DOMException && err.name === 'AbortError') {
      if (target) target.streaming = false
    } else {
      const message = err instanceof Error ? err.message : '调试发送失败'
      ElMessage.error(message)
      if (target) {
        target.content = target.content || message
        target.streaming = false
        target.error = true
      }
    }
  } finally {
    debugAbortController = null
    debugSending.value = false
  }
}

async function handleStopDebug() {
  if (!debugSending.value) return
  const conversationId = debugConversationId.value
  if (conversationId != null) {
    try {
      await stopGeneration(conversationId)
    } catch {
      // 忽略停止接口错误，仍中止前端流
    }
  }
  debugAbortController?.abort()
  debugAbortController = null
  debugMessages.value.forEach((item) => {
    if (item.streaming) item.streaming = false
  })
  debugSending.value = false
  ElMessage.info('已停止生成')
}

onBeforeUnmount(() => {
  if (debugSending.value && debugConversationId.value != null) {
    void stopGeneration(debugConversationId.value).catch(() => {})
  }
  debugAbortController?.abort()
})

function goBack() {
  router.push('/agents')
}
</script>

<template>
  <div v-loading="loading" class="agent-edit-page">
    <div class="edit-topbar">
      <div class="edit-heading">
        <el-button text :icon="ArrowLeft" class="back-btn" @click="goBack">返回 Agent 管理</el-button>
        <div class="title-line">
          <h1>{{ agentId ? '编辑 Agent' : '新建 Agent' }}</h1>
          <el-tag v-if="detail" :type="agentStatusTagType(detail.status)" effect="light" round>
            {{ agentStatusLabel(detail.status) }}
          </el-tag>
          <el-tag v-if="detail?.publishedVersion" type="success" effect="plain">{{ detail.publishedVersion }}</el-tag>
          <el-tag v-if="detail" :type="form.isPublic === FLAG.ON ? 'success' : 'info'" effect="plain">
            {{ form.isPublic === FLAG.ON ? '公开' : '私密' }}
          </el-tag>
          <span v-if="detail?.publishedAt" class="published-at">发布于 {{ formatAgentDate(detail.publishedAt) }}</span>
        </div>
      </div>
      <div class="top-actions">
        <el-button @click="goBack">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="publishing || readOnly" @click="handleSave">保存</el-button>
        <el-button type="warning" plain :loading="publishing" :disabled="saving || readOnly" @click="handlePublish">发布版本</el-button>
        <el-button type="primary" plain :disabled="readOnly || saving || publishing" @click="handleEnterChat">进入对话</el-button>
      </div>
    </div>

    <div class="edit-layout">
      <el-alert
        v-if="readOnly"
        type="warning"
        :closable="false"
        show-icon
        title="只读预览：该 Agent 已发布但不属于当前用户，只有负责人可以修改和发布。"
      />

      <div class="studio-workbench">
        <div class="studio-config-col">
          <section class="panel section-card">
            <div class="section-heading">
              <div>
                <span class="section-eyebrow">01 · 身份与人设</span>
                <h2>基础信息</h2>
                <p>定义智能体的头像、名称、公开可见性与核心系统提示词</p>
              </div>
            </div>
            <el-form label-position="top">
              <el-form-item label="头像">
                <div class="avatar-uploader">
                  <el-upload
                    :show-file-list="false"
                    :http-request="handleAvatarUpload"
                    accept="image/jpeg,image/png,image/gif,image/webp"
                    :disabled="avatarUploading || readOnly"
                  >
                    <div class="avatar-upload-box" :class="{ uploading: avatarUploading }">
                      <img v-if="form.avatar" :src="form.avatar" alt="Agent 头像" />
                      <el-icon v-else :size="26"><Plus /></el-icon>
                      <span v-if="avatarUploading" class="avatar-upload-mask">上传中...</span>
                    </div>
                  </el-upload>
                  <div class="avatar-upload-hint">点击上传图片（jpg/png/gif/webp，≤2MB）</div>
                  <el-input v-model="form.avatar" placeholder="也可以填写图片 URL" clearable />
                </div>
              </el-form-item>
              <el-form-item label="类型">
                <el-select v-model="form.agentType" style="width: 100%">
                  <el-option :value="AGENT_TYPE.CHAT" label="对话Agent" />
                </el-select>
              </el-form-item>
              <el-form-item label="名称" required>
                <el-input v-model="form.name" maxlength="15" show-word-limit placeholder="请输入 Agent 名称" />
              </el-form-item>
              <el-form-item label="简介" required>
                <el-input
                  v-model="form.description"
                  type="textarea"
                  :rows="3"
                  maxlength="60"
                  show-word-limit
                  placeholder="简单介绍智能体的用途"
                />
              </el-form-item>
              <el-form-item label="系统提示词" required>
                <el-input
                  v-model="form.systemPrompt"
                  type="textarea"
                  :rows="11"
                  resize="vertical"
                  placeholder="# 角色&#10;你是对话助手，结合用户问题和当前对话上下文回答。&#10;&#10;# 执行要求&#10;1. 信息不足时，先向用户追问。&#10;2. 需要工具时调用可用的 MCP 工具，依据返回结果作答。"
                />
              </el-form-item>
              <el-form-item label="公开状态">
                <el-switch
                  v-model="form.isPublic"
                  :active-value="FLAG.ON"
                  :inactive-value="FLAG.OFF"
                  inline-prompt
                  active-text="公开"
                  inactive-text="私密"
                />
                <span class="field-hint">公开且已发布后，其他用户才能在列表中看到并使用对话。</span>
              </el-form-item>
              <el-form-item label="标签">
                <TagPicker
                  v-model="form.tagIds"
                  :tags="options.tags"
                  :max="5"
                  @tag-created="onTagCreated"
                />
              </el-form-item>
            </el-form>
          </section>

          <section class="panel section-card">
            <div class="section-heading">
              <div>
                <span class="section-eyebrow">02 · 推理引擎与引导</span>
                <h2>智能体编排与模型参数</h2>
                <p>配置开场白、推荐问题、模型厂商及生成参数</p>
              </div>
            </div>

            <div class="two-col">
              <div class="form-item-like">
                <label class="form-label">开场白</label>
                <el-input
                  v-model="form.openingMessage"
                  type="textarea"
                  :rows="3"
                  maxlength="200"
                  show-word-limit
                  placeholder="将在用户开启对话时展示，引导用户快速了解功能"
                />
              </div>
              <div class="form-item-like">
                <label class="form-label">推荐问题</label>
                <div class="question-list">
                  <div v-for="(_, index) in form.suggestedQuestions" :key="index" class="question-row">
                    <el-input v-model="form.suggestedQuestions[index]" maxlength="200" placeholder="输入一条推荐问题" />
                    <el-button text type="danger" :icon="Delete" @click="removeQuestion(index)" />
                  </div>
                  <el-button text type="primary" :icon="Plus" :disabled="form.suggestedQuestions.length >= 20" @click="addQuestion">
                    添加推荐问题
                  </el-button>
                </div>
              </div>
            </div>

            <h3 class="sub-title">模型参数</h3>
            <div class="model-grid">
              <el-form-item label="模型厂商" required>
                <el-select
                  v-model="form.modelProvider"
                  placeholder="选择模型厂商"
                  style="width: 100%"
                  @change="handleProviderChange"
                >
                  <el-option
                    v-for="provider in options.modelProviders"
                    :key="provider.code"
                    :label="provider.name"
                    :value="provider.code"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="选择大模型" required>
                <el-select
                  v-model="form.modelName"
                  placeholder="选择当前厂商支持的模型"
                  style="width: 100%"
                >
                  <el-option
                    v-for="model in availableModels"
                    :key="model.id"
                    :label="model.name"
                    :value="model.id"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="生成随机性（temperature）">
                <el-input-number v-model="form.temperature" :min="0" :max="2" :step="0.1" :precision="2" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item label="Top P">
                <el-input-number v-model="form.topP" :min="0" :max="1" :step="0.05" :precision="2" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item label="最大回复长度（maxTokens）">
                <el-input-number v-model="form.maxTokens" :min="1" :step="128" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item label="携带上下文轮数">
                <el-input-number v-model="form.historyRounds" :min="0" :step="1" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item label="输出格式">
                <el-radio-group v-model="form.outputFormat">
                  <el-radio-button :value="OUTPUT_FORMAT.TEXT">文本</el-radio-button>
                  <el-radio-button :value="OUTPUT_FORMAT.MARKDOWN">Markdown</el-radio-button>
                  <el-radio-button :value="OUTPUT_FORMAT.JSON">JSON</el-radio-button>
                </el-radio-group>
              </el-form-item>
              <el-form-item label="深度思考">
                <el-switch v-model="form.deepThinking" :active-value="FLAG.ON" :inactive-value="FLAG.OFF" active-text="开" inactive-text="关" />
              </el-form-item>
            </div>
            <div v-if="selectedProvider" class="model-runtime-info">
              <span>API 地址：{{ selectedProvider.apiBaseUrl }}</span>
              <span>API 模型 ID：{{ form.modelName || '-' }}</span>
              <span>API Key：{{ selectedProvider.apiKeyConfigured ? '已配置' : '未配置' }}</span>
            </div>
            <el-alert
              v-if="selectedProvider && !selectedProvider.apiKeyConfigured"
              class="model-alert"
              type="warning"
              :closable="false"
              show-icon
              :title="`尚未配置 ${selectedProvider.name} 的 API Key`"
            >
              Agent 可以正常保存和发布；真正调用模型前，请在后端设置环境变量
              <code>{{ selectedProvider.apiKeyEnv }}</code> 后重启服务。
            </el-alert>
          </section>

          <section class="panel section-card">
            <div class="section-heading with-action">
              <div>
                <h2>MCP 服务</h2>
                <p>挂载可用的 MCP 服务获得工具池，再逐个勾选要授权给当前 Agent 的工具；服务新增的工具不会自动授权。</p>
              </div>
              <el-button type="primary" plain :icon="Plus" @click="openMcpDialog">添加 MCP 服务</el-button>
            </div>

            <div v-if="mountedMcpServers.length === 0" class="empty-block">
              暂未挂载 MCP 服务，点击右上角「添加 MCP 服务」选择。
            </div>
            <div v-else class="mcp-grid">
              <div v-for="server in mountedMcpServers" :key="server.id" class="mcp-card">
                <div class="mcp-head">
                  <div class="mcp-head-text">
                    <div class="mcp-name">
                      {{ server.name }}
                      <el-tag v-if="server.status !== FLAG.ON" type="danger" size="small">不可用</el-tag>
                    </div>
                    <p>{{ server.description || '暂无描述' }}</p>
                  </div>
                  <el-button link type="danger" @click="removeMcpServer(server.id)">移除</el-button>
                </div>
                <div class="tool-list">
                  <span v-if="server.tools.length === 0" class="muted small-text">该服务暂无可显示的工具</span>
                  <div v-for="tool in server.tools" :key="tool.id" class="tool-row">
                    <el-checkbox
                      :model-value="isToolAuthorized(tool.id)"
                      @change="onToolCheckChange(tool.id, $event)"
                    >
                      <span class="tool-name">{{ tool.name }}</span>
                    </el-checkbox>
                    <span class="tool-desc">{{ tool.description || '暂无描述' }}</span>
                  </div>
                </div>
              </div>
            </div>

            <div v-if="options.standaloneTools.length > 0" class="standalone-block">
              <h3 class="sub-title">内置 / 自定义工具</h3>
              <p class="hint">这些工具不依赖 MCP 服务，但同样需要逐个勾选授权。</p>
              <div class="tool-list">
                <div v-for="tool in options.standaloneTools" :key="tool.id" class="tool-row">
                  <el-checkbox
                    :model-value="isToolAuthorized(tool.id)"
                    @change="onToolCheckChange(tool.id, $event)"
                  >
                    <span class="tool-name">{{ tool.name }}</span>
                    <el-tag size="small" effect="plain" type="info" class="type-tag">{{ tool.toolType }}</el-tag>
                  </el-checkbox>
                  <span class="tool-desc">{{ tool.description || '暂无描述' }}</span>
                </div>
              </div>
            </div>
          </section>

          <section class="panel section-card">
            <div class="section-heading with-action">
              <div>
                <h2>Skill</h2>
                <p>通过挂载已发布的 Skill 让智能体按可复用的任务规则工作，可调整启用状态和加载顺序。</p>
              </div>
              <el-button type="primary" plain :icon="Plus" @click="openSkillDialog">添加 Skill</el-button>
            </div>
            <div v-if="skillBindings.length === 0" class="empty-block">
              暂未挂载 Skill，点击右上角「添加 Skill」选择。
            </div>
            <div v-else class="skill-list">
              <div v-for="(skill, index) in skillBindings" :key="skill.skillId" class="skill-row">
                <div class="skill-info">
                  <div class="skill-title">
                    <strong>{{ skill.name }}</strong>
                    <el-tag v-if="skill.version" size="small" effect="plain" type="info">v{{ skill.version.replace(/^v/i, '') }}</el-tag>
                  </div>
                  <p>{{ skill.description || '暂无描述' }}</p>
                </div>
                <div class="skill-actions">
                  <el-switch v-model="skill.enabled" :active-value="FLAG.ON" :inactive-value="FLAG.OFF" inline-prompt active-text="启用" inactive-text="停用" />
                  <el-button text :icon="Top" :disabled="index === 0" title="上移" @click="moveSkill(index, -1)" />
                  <el-button text :icon="Bottom" :disabled="index === skillBindings.length - 1" title="下移" @click="moveSkill(index, 1)" />
                  <el-button text type="danger" :icon="Delete" title="移除" @click="removeSkill(index)" />
                </div>
              </div>
            </div>
          </section>
        </div>

        <div class="edit-col col-debug">
          <section class="panel debug-card">
            <div class="section-heading">
              <div>
                <h2>对话助手调试</h2>
                <p>使用当前草稿真实调用模型；发送前自动保存草稿，调试会话标题以“调试：”开头。</p>
              </div>
            </div>
            <div class="debug-preview">
              <div class="preview-head">
                <img v-if="form.avatar" :src="form.avatar" class="preview-avatar-img" alt="头像" />
                <span v-else class="preview-avatar">{{ (form.name || 'A').slice(0, 1) }}</span>
                <div>
                  <strong>{{ form.name || '未命名 Agent' }}</strong>
                  <span>{{ agentTypeLabel(form.agentType) }} · {{ form.modelName || '未选模型' }}</span>
                </div>
              </div>
              <div v-if="displayDebugSkills.length || displayDebugTools.length" class="debug-cap-tags">
                <el-tooltip
                  v-if="displayDebugSkills.length"
                  :content="`生效 Skill：${displayDebugSkills.join('、')}`"
                  placement="top"
                >
                  <el-tag type="success" effect="plain" size="small">
                    Skill {{ displayDebugSkills.length }}
                  </el-tag>
                </el-tooltip>
                <el-tooltip
                  v-if="displayDebugTools.length"
                  :content="`已授权 MCP 工具：${displayDebugTools.join('、')}`"
                  placement="top"
                >
                  <el-tag type="warning" effect="plain" size="small">
                    MCP {{ displayDebugTools.length }}
                  </el-tag>
                </el-tooltip>
              </div>
              <div class="preview-bubble">
                {{ form.openingMessage || '暂无开场白' }}
              </div>
              <div v-if="form.suggestedQuestions.filter(Boolean).length" class="preview-questions">
                <button
                  v-for="(question, index) in form.suggestedQuestions.filter(Boolean)"
                  :key="index"
                  type="button"
                  class="preview-question"
                  :disabled="readOnly || debugSending"
                  @click="useDebugQuestion(question)"
                >
                  {{ question }}
                </button>
              </div>
              <div v-if="debugMessages.length" ref="debugMessagesRef" class="debug-messages">
                <div
                  v-for="message in debugMessages"
                  :key="message.id"
                  class="debug-message-wrap"
                  :class="message.role"
                >
                  <div
                    class="debug-message"
                    :class="[
                      message.role,
                      {
                        streaming: message.streaming,
                        error: message.error,
                        'is-markdown': message.role === 'assistant' && !message.error && Boolean(message.content),
                      },
                    ]"
                  >
                    <span v-if="message.streaming && !message.content" class="debug-thinking">
                      {{
                        message.toolCalls?.some((c) => c.toolStatus === 0)
                          ? '正在调用 MCP 工具...'
                          : '思考中...'
                      }}
                    </span>
                    <div
                      v-else-if="message.role === 'assistant' && !message.error"
                      class="markdown-body"
                      v-html="renderMarkdown(message.content)"
                    />
                    <template v-else>{{ message.content }}</template>
                  </div>

                  <div
                    v-if="message.role === 'assistant' && ((message.toolCalls && message.toolCalls.length > 0) || (message.tokenUsage && message.tokenUsage > 0))"
                    class="debug-msg-meta"
                  >
                    <button
                      v-if="message.toolCalls && message.toolCalls.length > 0"
                      type="button"
                      class="debug-tool-badge"
                      :class="{ running: message.toolCalls.some((c) => c.toolStatus === 0) }"
                      @click="toggleDebugTools(message)"
                    >
                      <span class="debug-tool-dot" />
                      {{
                        message.toolCalls.some((c) => c.toolStatus === 0)
                          ? `正在调用工具 (${message.toolCalls.length})...`
                          : `本次调用了 ${message.toolCalls.length} 个工具 · ${message.showTools ? '收起' : '详情'}`
                      }}
                    </button>
                    <span v-if="message.tokenUsage && message.tokenUsage > 0" class="debug-token-text">
                      Tokens: {{ message.tokenUsage }}
                    </span>
                  </div>

                  <div
                    v-if="message.showTools && message.toolCalls && message.toolCalls.length > 0"
                    class="debug-tool-panel"
                  >
                    <div v-for="call in message.toolCalls" :key="call.key" class="debug-tool-item">
                      <div class="debug-tool-head">
                        <span class="debug-tool-name">{{ call.toolName }}</span>
                        <el-tag
                          v-if="call.toolStatus !== null && call.toolStatus !== undefined && DEBUG_TOOL_STATUS_MAP[call.toolStatus]"
                          :type="DEBUG_TOOL_STATUS_MAP[call.toolStatus]!.type"
                          size="small"
                        >
                          {{ DEBUG_TOOL_STATUS_MAP[call.toolStatus]!.text }}
                        </el-tag>
                        <span v-if="call.durationMs !== null && call.durationMs !== undefined" class="debug-tool-ms">
                          {{ call.durationMs }} ms
                        </span>
                      </div>
                      <pre v-if="call.toolArguments">{{ formatDebugJson(call.toolArguments) }}</pre>
                      <pre v-if="call.resultContent">{{ call.resultContent }}</pre>
                      <pre v-if="call.errorMessage" class="debug-tool-err">{{ call.errorMessage }}</pre>
                    </div>
                  </div>
                </div>
              </div>
              <div class="debug-toolbar">
                <span class="debug-toolbar-title" :title="debugConversationTitle || ''">
                  {{ debugConversationId ? (debugConversationTitle || `调试会话 #${debugConversationId}`) : '发送首条消息后自动创建并命名调试会话' }}
                </span>
                <el-button
                  text
                  size="small"
                  :disabled="debugSending || debugMessages.length === 0"
                  @click="resetDebugConversation"
                >
                  新对话
                </el-button>
              </div>
              <el-input
                v-model="debugInput"
                type="textarea"
                :rows="3"
                :disabled="readOnly || debugSending"
                :placeholder="readOnly ? '只读模式不可调试' : '输入调试问题，Enter 发送，Shift+Enter 换行'"
                @keydown.enter="handleDebugEnter"
              />
              <div class="debug-actions">
                <el-button v-if="debugSending" type="danger" plain @click="handleStopDebug">停止生成</el-button>
                <el-button
                  type="primary"
                  :loading="debugSending"
                  :disabled="readOnly || saving || publishing || !debugInput.trim()"
                  @click="handleSendDebug"
                >
                  {{ debugSending ? '调试中' : '发送调试' }}
                </el-button>
              </div>
              <p class="debug-tip">
                调试会使用当前表单的提示词、模型参数、MCP 与 Skill 配置；调试会话会保留在“对话管理”中。
              </p>
            </div>
          </section>
        </div>
      </div>

      <div class="bottom-actions">
        <el-button @click="goBack">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="publishing || readOnly" @click="handleSave">保存</el-button>
        <el-button type="warning" plain :loading="publishing" :disabled="saving || readOnly" @click="handlePublish">发布版本</el-button>
        <el-button type="primary" plain :disabled="readOnly || saving || publishing" @click="handleEnterChat">进入对话</el-button>
      </div>
    </div>

    <el-dialog v-model="mcpDialogVisible" title="选择 MCP 服务" width="640px" destroy-on-close>
      <p class="dialog-tip">勾选本 Agent 可以挂载的 MCP 服务；服务下的工具需要在主页面逐个勾选授权。</p>
      <div v-if="options.mcpServers.length === 0" class="empty-block">暂无可选 MCP 服务，请先在 MCP 服务管理中添加并启用服务。</div>
      <el-checkbox-group v-model="mcpPickIds" class="pick-list">
        <div v-for="server in options.mcpServers" :key="server.id" class="pick-card">
          <el-checkbox :value="server.id">
            <span class="pick-name">{{ server.name }}</span>
          </el-checkbox>
          <div class="pick-desc">{{ server.description || '暂无描述' }} · {{ server.tools.length }} 个工具</div>
        </div>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="mcpDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmMcpPick">确认</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="skillDialogVisible" title="选择 Skill" width="640px" destroy-on-close>
      <p class="dialog-tip">勾选要挂载到当前 Agent 的已发布 Skill，可在主页面调整启用状态和加载顺序。</p>
      <div v-if="options.skills.length === 0" class="empty-block">暂无可选 Skill，请先在 Skills 管理中添加并发布。</div>
      <el-checkbox-group v-model="skillPickIds" class="pick-list">
        <div v-for="skill in options.skills" :key="skill.id" class="pick-card">
          <el-checkbox :value="skill.id">
            <span class="pick-name">{{ skill.name }}</span>
          </el-checkbox>
          <div class="pick-desc">{{ skill.description || '暂无描述' }} · v{{ skill.version }}</div>
        </div>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="skillDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="confirmSkillPick">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.agent-edit-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.edit-topbar {
  position: sticky;
  top: 12px;
  z-index: 25;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
  padding: 14px 18px;
  border-radius: var(--radius-lg);
  background: var(--surface-header);
  backdrop-filter: blur(22px) saturate(185%);
  -webkit-backdrop-filter: blur(22px) saturate(185%);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-sm);
}

.edit-heading {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.back-btn {
  align-self: flex-start;
  padding-left: 0;
  color: var(--app-muted);
}

.title-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.title-line h1 {
  font-size: 20px;
  font-weight: 700;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.published-at {
  color: var(--text-faint);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.top-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.edit-layout {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-bottom: 40px;
}

.studio-workbench {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 420px;
  gap: 18px;
  align-items: start;
}

.studio-config-col,
.edit-col {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.section-eyebrow {
  display: inline-block;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.05em;
  color: var(--brand);
  text-transform: uppercase;
  margin-bottom: 2px;
}

.panel {
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}

.section-card {
  padding: 20px 22px 22px;
}

.section-heading {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--divider-soft);
}

.section-heading.with-action {
  flex-direction: row;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.section-heading h2 {
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.section-heading p {
  color: var(--app-muted);
  font-size: 12px;
  line-height: 1.6;
}

.sub-title {
  margin: 4px 0 14px;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.two-col,
.model-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.model-runtime-info {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 18px;
  margin: -2px 0 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--surface-subtle);
  border: 1px solid var(--divider-soft);
  color: var(--app-muted);
  font-size: 12px;
  line-height: 1.6;
}

.model-alert {
  margin-bottom: 4px;
}

.model-alert code {
  padding: 1px 5px;
  border-radius: 4px;
  background: rgba(245, 158, 11, 0.16);
  color: #d97706;
  font-size: 12px;
}

.agent-edit-page :deep(.el-form-item__label) {
  color: var(--text-body);
  font-weight: 500;
  font-size: 13px;
}

.agent-edit-page :deep(.el-form-item) {
  margin-bottom: 15px;
}

.form-item-like {
  margin-bottom: 15px;
}

.form-label {
  display: block;
  color: var(--text-body);
  font-weight: 500;
  font-size: 13px;
  margin-bottom: 6px;
}

.field-hint {
  margin-left: 10px;
  color: var(--app-muted);
  font-size: 12px;
  line-height: 1.6;
}

.avatar-uploader {
  width: 100%;
}

.avatar-upload-box {
  width: 88px;
  height: 88px;
  border-radius: 12px;
  border: 1px dashed var(--border-strong);
  background: var(--surface-subtle);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--app-muted);
  overflow: hidden;
  cursor: pointer;
  position: relative;
}

.avatar-upload-box img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.avatar-upload-mask {
  position: absolute;
  inset: 0;
  background: var(--surface-card-strong);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--brand);
  font-size: 12px;
}

.avatar-upload-hint {
  margin: 7px 0 8px;
  color: var(--app-muted);
  font-size: 11px;
  line-height: 1.5;
}

.question-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.question-row {
  display: flex;
  align-items: center;
  gap: 4px;
}

.question-row .el-button {
  flex-shrink: 0;
}

.empty-block {
  padding: 24px;
  text-align: center;
  color: var(--app-muted);
  border: 1px dashed var(--border-strong);
  border-radius: 10px;
  background: var(--surface-subtle);
  font-size: 13px;
}

.mcp-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 14px;
}

.mcp-card {
  border: 1px solid var(--divider-soft);
  border-radius: 12px;
  padding: 14px 16px;
  background: var(--surface-subtle);
}

.mcp-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--divider-soft);
}

.mcp-head-text {
  min-width: 0;
}

.mcp-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  color: var(--text-primary);
}

.mcp-head p {
  margin-top: 4px;
  color: var(--app-muted);
  font-size: 12px;
}

.tool-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 10px;
}

.tool-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px 12px;
  padding: 6px 10px;
  border-radius: 8px;
  background: var(--surface-card);
  border: 1px solid var(--divider-soft);
}

.tool-row .el-checkbox {
  margin-right: 0;
  height: auto;
}

.tool-name {
  font-weight: 500;
  color: var(--text-primary);
}

.tool-desc {
  color: var(--app-muted);
  font-size: 12px;
  flex: 1;
  min-width: 100px;
}

.type-tag {
  margin-left: 6px;
}

.standalone-block {
  margin-top: 18px;
}

.hint {
  margin: -8px 0 10px;
  color: var(--app-muted);
  font-size: 12px;
}

.skill-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.skill-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 14px;
  border: 1px solid var(--divider-soft);
  border-radius: 10px;
  background: var(--surface-subtle);
}

.skill-info {
  min-width: 0;
}

.skill-title {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--text-primary);
}

.skill-info p {
  margin-top: 4px;
  color: var(--app-muted);
  font-size: 12px;
}

.skill-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.debug-card {
  padding: 20px 18px;
  position: sticky;
  top: 102px;
}

.debug-preview {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.preview-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.preview-head strong {
  display: block;
  color: var(--text-primary);
  font-size: 14px;
}

.preview-head span:not(.preview-avatar) {
  color: var(--app-muted);
  font-size: 11px;
}

.preview-avatar {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--brand-soft);
  border: 1px solid var(--brand-border);
  color: var(--brand);
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.preview-avatar-img {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  object-fit: cover;
  flex-shrink: 0;
}

.preview-bubble {
  padding: 12px 13px;
  border-radius: 4px 12px 12px 12px;
  background: var(--brand-soft);
  color: var(--brand-deep);
  font-size: 13px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.preview-questions {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.preview-question {
  padding: 7px 10px;
  border-radius: 8px;
  border: 1px solid var(--divider-soft);
  color: var(--text-secondary);
  font-size: 12px;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
  background: var(--surface-card);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  transition:
    transform var(--duration-press) var(--ease-out),
    border-color var(--duration-fast) ease,
    color var(--duration-fast) ease,
    background-color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .preview-question:hover:not(:disabled) {
    border-color: var(--brand-border);
    background: var(--surface-card-strong);
    color: var(--brand);
  }
}

.preview-question:active:not(:disabled) {
  transform: scale(0.98);
}

.preview-question:disabled {
  cursor: not-allowed;
  opacity: 0.7;
}

.debug-cap-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.debug-messages {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 440px;
  overflow-y: auto;
  padding: 10px 2px;
  border-top: 1px solid var(--divider-soft);
  border-bottom: 1px solid var(--divider-soft);
  scroll-behavior: smooth;
}

.debug-message-wrap {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-width: 94%;
}

.debug-message-wrap.user {
  align-self: flex-end;
  align-items: flex-end;
}

.debug-message-wrap.assistant {
  align-self: flex-start;
  align-items: flex-start;
}

.debug-message {
  padding: 9px 12px;
  border-radius: 11px;
  font-size: 14px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.debug-message.is-markdown {
  white-space: normal;
}

.debug-message.user {
  border-bottom-right-radius: 4px;
  background: var(--brand-gradient);
  color: #ffffff;
  box-shadow: 0 4px 14px rgba(var(--brand-rgb), 0.28);
}

.debug-message.assistant {
  border: 1px solid var(--glass-border);
  border-bottom-left-radius: 4px;
  background: var(--surface-card-strong);
  color: var(--text-primary);
  box-shadow: var(--shadow-xs);
}

.debug-message.assistant.streaming::after {
  content: '▍';
  margin-left: 2px;
  color: var(--brand);
  animation: blink-cursor 1s steps(1) infinite;
}

.debug-message.error {
  border-color: rgba(239, 68, 68, 0.35);
  background: rgba(239, 68, 68, 0.12);
  color: #ef4444;
}

.debug-thinking {
  color: var(--app-muted);
}

.debug-msg-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--app-muted);
}

.debug-tool-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 1px 8px;
  border-radius: 999px;
  border: 1px solid rgba(245, 158, 11, 0.38);
  background: rgba(245, 158, 11, 0.13);
  color: #d97706;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  line-height: 20px;
  cursor: pointer;
  transition: transform var(--duration-press) var(--ease-out);
}

.debug-tool-badge:active {
  transform: scale(0.97);
}

.debug-tool-badge.running {
  background: var(--brand-soft);
  border-color: var(--brand-border);
  color: var(--brand);
}

.debug-tool-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: currentColor;
}

.debug-token-text {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--app-muted);
}

.debug-tool-panel {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 8px;
  border-radius: 8px;
  background: var(--surface-subtle);
  border: 1px solid var(--divider-soft);
}

.debug-tool-item {
  background: var(--surface-card-strong);
  border: 1px solid var(--divider-soft);
  border-radius: 6px;
  padding: 6px 8px;
}

.debug-tool-head {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}

.debug-tool-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary);
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.debug-tool-ms {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--app-muted);
}

.debug-tool-item pre {
  margin: 4px 0 0;
  padding: 6px;
  border-radius: 4px;
  background: var(--surface-code);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-body);
  max-height: 120px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

.debug-tool-err {
  color: #ef4444;
}

.debug-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 24px;
  color: #6b7280;
  font-size: 12px;
}

.debug-toolbar-title {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.debug-actions {
  display: flex;
  gap: 8px;
}

.debug-actions .el-button {
  flex: 1;
}

@keyframes blink-cursor {
  50% {
    opacity: 0;
  }
}

.debug-tip {
  color: #6b7280;
  font-size: 12px;
  line-height: 1.6;
}

.bottom-actions {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;
  padding: 4px 0 16px;
}

.dialog-tip {
  margin-bottom: 14px;
  color: #7c8799;
  font-size: 12px;
}

.pick-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  width: 100%;
}

.pick-card {
  padding: 12px 14px;
  border: 1px solid var(--divider-soft);
  border-radius: 10px;
  background: var(--surface-subtle);
}

.pick-name {
  color: var(--text-primary);
  font-weight: 600;
}

.pick-desc {
  margin: 4px 0 0 24px;
  color: var(--app-muted);
  font-size: 12px;
}

.small-text {
  font-size: 12px;
}

.muted {
  color: var(--app-muted);
}

@media (max-width: 1260px) {
  .studio-workbench {
    grid-template-columns: minmax(0, 1fr) 360px;
    gap: 14px;
  }
}

@media (max-width: 1080px) {
  .studio-workbench {
    grid-template-columns: 1fr;
  }

  .col-debug {
    grid-column: auto;
  }

  .debug-card {
    position: static;
  }
}

@media (max-width: 800px) {
  .three-columns,
  .two-col,
  .model-grid {
    grid-template-columns: 1fr;
  }
}
</style>
