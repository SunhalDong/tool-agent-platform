<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElNotification, type FormInstance, type FormRules } from 'element-plus'
import { ArrowLeft, Refresh, Upload } from '@element-plus/icons-vue'
import {
  createMcpServer,
  getMcpServer,
  listMcpTags,
  listMcpTools,
  publishMcpServer,
  syncMcpTools,
  testMcpConnection,
  updateMcpServer,
  type McpServer,
  type McpServerSave,
  type TagItem,
  type ToolItem,
  type TransportType,
} from '@/api/mcp'
import {
  CONFIG_TYPE,
  ENABLE_STATUS,
  HEALTH,
  TRANSPORT,
  VISIBILITY,
  errMsg,
  formatTime,
  healthMeta,
} from '@/utils/mcp'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const id = computed<number | null>(() => {
  const raw = route.params.id
  if (raw === undefined || raw === null || raw === '') return null
  const num = Number(raw)
  return Number.isFinite(num) ? num : null
})
const isEdit = computed(() => id.value !== null)

const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const syncingTools = ref(false)
const publishing = ref(false)
const toolsLoading = ref(false)
const tools = ref<ToolItem[]>([])
const detail = ref<McpServer | null>(null)
const formRef = ref<FormInstance>()
const tagOptions = ref<TagItem[]>([])

// 从 mcpServers JSON 导入（新建页的便捷入口）
const importDialogVisible = ref(false)
const importText = ref('')
const importing = ref(false)
const importFileRef = ref<HTMLInputElement | null>(null)

// PRD：左侧基础信息（名称/简介/标签）+ 公开/私密；连接配置由右侧 JSON 配置维护
const form = reactive<{
  name: string
  description: string
  tags: string[]
  isPublic: number
}>({
  name: '',
  description: '',
  tags: [],
  isPublic: VISIBILITY.PUBLIC,
})

// 安装方式 = JSON 配置：STDIO 用 command/args/cwd/env，HTTP/SSE 用 url/type；可选 timeoutSeconds
const configText = ref('')
const configError = ref('')

const NAME_PATTERN = /^[A-Za-z0-9_]{1,15}$/

const rules: FormRules = {
  name: [
    { required: true, message: '请输入服务名称', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (!(value || '').trim()) {
          callback(new Error('请输入服务名称'))
          return
        }
        if (!NAME_PATTERN.test(value.trim())) {
          callback(new Error('服务名称只能包含英文字母、数字、下划线，且不超过 15 个字符'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  description: [
    { required: true, message: '请输入简介', trigger: 'blur' },
    { max: 60, message: '简介不能超过 60 个字符', trigger: 'blur' },
  ],
}

interface ParsedConfig {
  transportType: TransportType
  url: string | null
  command: string | null
  args: string[]
  cwd: string | null
  env: Record<string, string>
  timeoutSeconds: number
}

/** 解析「安装方式 = JSON 配置」文本；支持 STDIO（command/args/cwd/env）与 HTTP/SSE（url/type） */
function parseConfigText(text: string): ParsedConfig {
  const raw: unknown = JSON.parse(text)
  if (raw === null || typeof raw !== 'object' || Array.isArray(raw)) {
    throw new Error('服务配置需为 JSON 对象')
  }
  const obj = raw as Record<string, unknown>
  const url = typeof obj.url === 'string' ? obj.url.trim() : ''
  const command = typeof obj.command === 'string' ? obj.command.trim() : ''
  if (!url && !command) {
    throw new Error('JSON 配置需包含 command（STDIO）或 url（HTTP/SSE）')
  }
  if (url && !/^https?:\/\/\S+$/i.test(url)) {
    throw new Error('url 需以 http:// 或 https:// 开头')
  }
  const typeRaw = String(obj.type ?? obj.transportType ?? '').toLowerCase()
  const transportType: TransportType = url
    ? (typeRaw.includes('sse') ? TRANSPORT.SSE : TRANSPORT.STREAMABLE_HTTP)
    : TRANSPORT.STDIO

  const args = Array.isArray(obj.args) ? obj.args.map((a) => String(a)).filter((a) => a.trim() !== '') : []
  const cwd = typeof obj.cwd === 'string' && obj.cwd.trim() ? obj.cwd.trim() : null
  const env: Record<string, string> = {}
  if (obj.env && typeof obj.env === 'object' && !Array.isArray(obj.env)) {
    for (const [k, v] of Object.entries(obj.env as Record<string, unknown>)) {
      if (k.trim()) env[k.trim()] = v === null || v === undefined ? '' : String(v)
    }
  }
  let timeoutSeconds = 30
  if (obj.timeoutSeconds !== undefined && obj.timeoutSeconds !== null) {
    const n = Number(obj.timeoutSeconds)
    if (!Number.isFinite(n) || n < 1 || n > 600) {
      throw new Error('timeoutSeconds 需在 1~600 秒之间')
    }
    timeoutSeconds = Math.floor(n)
  }
  return { transportType, url: url || null, command: url ? null : command, args, cwd: url ? null : cwd, env, timeoutSeconds }
}

/** 把服务当前配置转成 JSON 文本放回编辑器 */
function configFromServer(server: McpServer): string {
  const obj: Record<string, unknown> = {}
  if (server.transportType === TRANSPORT.STDIO) {
    obj.command = server.command ?? ''
    if (server.args?.length) obj.args = server.args
    if (server.cwd) obj.cwd = server.cwd
    if (server.env && Object.keys(server.env).length > 0) obj.env = server.env
  } else {
    obj.url = server.url ?? ''
    obj.type = server.transportType === TRANSPORT.SSE ? CONFIG_TYPE.SSE : CONFIG_TYPE.STREAMABLE_HTTP
  }
  if (server.timeoutSeconds && server.timeoutSeconds !== 30) obj.timeoutSeconds = server.timeoutSeconds
  return JSON.stringify(obj, null, 2)
}

function resetForm() {
  form.name = ''
  form.description = ''
  form.tags = []
  form.isPublic = VISIBILITY.PUBLIC
  configText.value = ''
  configError.value = ''
  tools.value = []
  detail.value = null
  formRef.value?.clearValidate()
}

function fillForm(server: McpServer) {
  form.name = server.name
  form.description = server.description ?? ''
  form.tags = [...(server.tags ?? [])]
  form.isPublic = server.isPublic ?? VISIBILITY.PUBLIC
  configText.value = configFromServer(server)
  configError.value = ''
}

async function loadTags() {
  try {
    tagOptions.value = await listMcpTags()
  } catch {
    // 标签加载失败不阻断表单
  }
}

async function loadTools() {
  if (id.value === null) return
  toolsLoading.value = true
  try {
    tools.value = await listMcpTools(id.value)
  } catch {
    tools.value = []
  } finally {
    toolsLoading.value = false
  }
}

async function loadDetail() {
  if (id.value === null) return
  loading.value = true
  try {
    const server = await getMcpServer(id.value)
    // 公开的他人 MCP 只读可见；编辑页仅拥有者可进入（后端也会返回 403）
    if (server.userId !== auth.user?.id) {
      ElMessage.warning('仅拥有者可编辑该 MCP 服务')
      router.replace('/mcp')
      return
    }
    detail.value = server
    fillForm(server)
    formRef.value?.clearValidate()
    await loadTools()
  } catch {
    // 错误提示由 http 拦截器统一弹出（如 403 无权查看），这里只做返回列表处理
    router.replace('/mcp')
  } finally {
    loading.value = false
  }
}

/** 获取 MCP 工具列表：调用 MCP 服务 tools/list 并写入 tool 表 */
async function onSyncTools() {
  if (id.value === null) {
    ElMessage.warning('请先保存服务，再获取 MCP 工具列表')
    return
  }
  syncingTools.value = true
  try {
    const list = await syncMcpTools(id.value)
    tools.value = list
    try {
      detail.value = await getMcpServer(id.value)
    } catch {
      // 忽略详情刷新失败
    }
    ElMessage.success(`获取成功，共 ${list.length} 个工具`)
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    syncingTools.value = false
  }
}

/** 发布版本：需先有已同步的工具 */
async function onPublish() {
  if (id.value === null) {
    ElMessage.warning('请先保存服务，再发布版本')
    return
  }
  publishing.value = true
  try {
    const version = await publishMcpServer(id.value)
    if (detail.value) {
      detail.value.publishedVersion = version
      detail.value.publishedAt = new Date().toISOString().slice(0, 19)
    }
    ElNotification({
      type: 'success',
      title: '发布成功',
      message: `MCP 服务「${form.name}」已发布为 v${version}`,
    })
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    publishing.value = false
  }
}

// ==================== 从 mcpServers JSON 导入（新建页便捷入口） ====================

function openImportDialog() {
  importText.value = ''
  importDialogVisible.value = true
}

function triggerImportFile() {
  importFileRef.value?.click()
}

async function onImportFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  try {
    importText.value = await file.text()
    ElMessage.success(`已读取文件：${file.name}`)
  } catch (e) {
    ElMessage.error('读取文件失败：' + errMsg(e))
  } finally {
    input.value = ''
  }
}

/** 把 MCP 配置（mcpServers 格式 / 单个服务对象 / 数组）解析成新建请求列表 */
function parseMcpConfig(text: string): McpServerSave[] {
  const raw: unknown = JSON.parse(text)
  if (raw === null || typeof raw !== 'object') {
    throw new Error('配置内容需为 JSON 对象')
  }
  const entries: Array<{ key?: string; value: Record<string, unknown> }> = []
  const obj = raw as Record<string, unknown>
  if (obj.mcpServers && typeof obj.mcpServers === 'object' && !Array.isArray(obj.mcpServers)) {
    for (const [key, value] of Object.entries(obj.mcpServers as Record<string, unknown>)) {
      if (value && typeof value === 'object') entries.push({ key, value: value as Record<string, unknown> })
    }
  } else if (Array.isArray(raw)) {
    for (const value of raw) {
      if (value && typeof value === 'object') entries.push({ value: value as Record<string, unknown> })
    }
  } else if (obj.command || obj.url) {
    entries.push({ value: obj })
  }
  if (entries.length === 0) {
    throw new Error('未找到可导入的 MCP 配置（需要 mcpServers，或包含 command / url 的对象）')
  }

  return entries.map(({ key, value }) => {
    const name = String(value.name ?? key ?? '').trim()
    if (!NAME_PATTERN.test(name)) {
      throw new Error(`服务名称「${name}」不符合规则：只能用英文字母、数字、下划线，且不超过 15 个字符`)
    }
    const url = typeof value.url === 'string' ? value.url.trim() : ''
    const typeRaw = String(value.type ?? value.transportType ?? value.transport ?? '').toLowerCase()
    const command = typeof value.command === 'string' ? value.command.trim() : ''
    if (!url && !command) throw new Error(`服务「${name}」缺少 command 或 url`)
    if (url && !/^https?:\/\//i.test(url)) throw new Error(`服务「${name}」的 url 需以 http:// 或 https:// 开头`)

    const transportType: TransportType = url
      ? (typeRaw.includes('sse') ? TRANSPORT.SSE : TRANSPORT.STREAMABLE_HTTP)
      : TRANSPORT.STDIO
    const args = Array.isArray(value.args) ? value.args.map((a) => String(a)) : []
    const cwd = typeof value.cwd === 'string' && value.cwd.trim() ? value.cwd.trim() : null
    const env: Record<string, string> = {}
    if (value.env && typeof value.env === 'object' && !Array.isArray(value.env)) {
      for (const [k, v] of Object.entries(value.env as Record<string, unknown>)) {
        if (k.trim()) env[k.trim()] = v === null || v === undefined ? '' : String(v)
      }
    }
    const rawDesc = typeof value.description === 'string' && value.description.trim() ? value.description.trim() : '从 MCP 配置 JSON 导入'
    const description = rawDesc.length > 60 ? rawDesc.slice(0, 60) : rawDesc
    const tags = Array.isArray(value.tags)
      ? value.tags.map((t) => String(t)).filter(Boolean).slice(0, 5)
      : ['导入']

    return {
      name,
      description,
      transportType,
      url: url || null,
      command: url ? null : command,
      args: url ? null : args,
      cwd: url ? null : cwd,
      env: url ? null : Object.keys(env).length > 0 ? env : null,
      timeoutSeconds: 30,
      status: 1,
      isPublic: value.isPublic === VISIBILITY.PRIVATE ? VISIBILITY.PRIVATE : VISIBILITY.PUBLIC,
      tags,
    } satisfies McpServerSave
  })
}

async function confirmImport() {
  if (!importText.value.trim()) {
    ElMessage.warning('请先粘贴 MCP 配置 JSON，或选择 .json 文件')
    return
  }
  let payloads: McpServerSave[]
  try {
    payloads = parseMcpConfig(importText.value)
  } catch (e) {
    ElMessage.error('MCP 配置解析失败：' + errMsg(e))
    return
  }
  importing.value = true
  const createdIds: number[] = []
  const failures: string[] = []
  for (const payload of payloads) {
    try {
      createdIds.push(await createMcpServer(payload))
    } catch (e) {
      failures.push(`${payload.name}：${errMsg(e)}`)
    }
  }
  importing.value = false
  if (createdIds.length === 0) {
    ElMessage.error(`导入失败：${failures.join('；')}`)
    return
  }
  importDialogVisible.value = false
  if (failures.length > 0) {
    ElMessage.warning(`成功 ${createdIds.length} 个，失败 ${failures.length} 个：${failures.join('；')}`)
  } else {
    ElMessage.success(`成功导入 ${createdIds.length} 个 MCP 服务`)
  }
  if (createdIds.length === 1) {
    await router.replace(`/mcp/${createdIds[0]}/edit`)
  } else {
    await router.push('/mcp')
  }
}

function buildPayload(): McpServerSave {
  const cfg = parseConfigText(configText.value)
  return {
    name: form.name.trim(),
    description: form.description.trim(),
    transportType: cfg.transportType,
    url: cfg.url,
    command: cfg.command,
    args: cfg.args,
    cwd: cfg.cwd,
    env: cfg.env,
    timeoutSeconds: cfg.timeoutSeconds,
    status: detail.value?.status ?? 1,
    isPublic: form.isPublic,
    tags: form.tags.map((t) => t.trim()).filter(Boolean),
  }
}

async function onSubmit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  let payload: McpServerSave
  try {
    payload = buildPayload()
    configError.value = ''
  } catch (e) {
    configError.value = '服务配置 JSON 解析失败：' + errMsg(e)
    ElMessage.error(configError.value)
    return
  }
  saving.value = true
  try {
    if (isEdit.value && id.value !== null) {
      await updateMcpServer(id.value, payload)
      ElMessage.success('保存成功')
      await loadDetail()
    } else {
      const newId = await createMcpServer(payload)
      ElMessage.success('保存成功，可以点击「测试连接」「获取 MCP 工具列表」')
      await router.replace(`/mcp/${newId}/edit`)
    }
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    saving.value = false
  }
}

async function onTest() {
  if (id.value === null) {
    ElMessage.warning('请先保存服务，再测试连接')
    return
  }
  testing.value = true
  try {
    const result = await testMcpConnection(id.value)
    if (detail.value) {
      detail.value.healthStatus = HEALTH.OK
      detail.value.lastCheckedAt = result.checkedAt
    }
    ElNotification({
      type: 'success',
      title: '连接成功',
      message: `${result.message}（耗时 ${result.latencyMs} ms），可点击「获取 MCP 工具列表」将工具写入工具表`,
    })
  } catch (e) {
    if (detail.value) {
      detail.value.healthStatus = HEALTH.FAIL
      detail.value.lastCheckedAt = new Date().toISOString().slice(0, 19)
    }
    ElNotification({
      type: 'error',
      title: '连接失败',
      message: errMsg(e) || '请检查连接配置',
      duration: 7000,
    })
  } finally {
    testing.value = false
  }
}

function goBack() {
  router.push('/mcp')
}

watch(
  () => configText.value,
  () => {
    if (configError.value) configError.value = ''
  },
)

watch(
  () => route.params.id,
  (val) => {
    if (val !== undefined && val !== null && val !== '') {
      loadDetail()
    } else if (!loading.value) {
      resetForm()
    }
  },
)

onMounted(() => {
  loadTags()
  if (id.value !== null) {
    loadDetail()
  }
})
</script>

<template>
  <div v-loading="loading" class="edit-wrap">
    <div class="page-header">
      <div>
        <el-button link type="primary" :icon="ArrowLeft" class="back-link" @click="goBack">
          返回 MCP 服务列表
        </el-button>
        <h1 class="page-title">{{ isEdit ? '编辑 MCP 服务' : '新建 MCP 服务' }}</h1>
        <p class="page-subtitle">
          PRD：基础信息（名称 / 简介 / 标签）+ 安装方式 JSON 配置；保存后点击「测试连接」「获取 MCP 工具列表」，核对后发布版本。
        </p>
        <div v-if="isEdit && detail" class="meta-strip">
          <el-tag size="small" :type="healthMeta(detail.healthStatus).type" effect="light" round disable-transitions>
            状态：{{ healthMeta(detail.healthStatus).label }}
          </el-tag>
          <span class="meta-item">最近检查：{{ formatTime(detail.lastCheckedAt) }}</span>
          <span class="meta-item">已入库工具：{{ detail.toolCount }} 个</span>
          <span class="meta-item">最近同步：{{ formatTime(detail.toolsSyncedAt) }}</span>
        </div>
      </div>
      <div class="header-actions">
        <el-button @click="goBack">取消</el-button>
        <el-button v-if="isEdit" :loading="testing" @click="onTest">测试连接</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">保存</el-button>
        <el-button v-if="isEdit" type="success" :loading="publishing" @click="onPublish">发布版本</el-button>
        <el-button v-if="!isEdit" :icon="Upload" @click="openImportDialog">从 MCP JSON 导入</el-button>
      </div>
    </div>

    <el-alert
      v-if="!isEdit"
      class="demo-tip"
      type="info"
      :closable="false"
      show-icon
      title="服务配置 JSON 示例（仓库自带演示 MCP 服务）"
      description='STDIO：{"command":"node","args":["server.js"],"cwd":"E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo","env":{"DEMO_MODE":"1"}}；HTTP：{"url":"http://127.0.0.1:9000/mcp","type":"streamableHttp"}。也可从 mcpServers JSON 批量导入。'
    />

    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      class="edit-form"
      @submit.prevent
    >
      <div class="panel form-card">
        <div class="card-title">
          <span class="card-index">01</span>
          基础信息
        </div>

        <el-form-item label="名称" prop="name">
          <el-input
            v-model="form.name"
            maxlength="15"
            show-word-limit
            placeholder="英文/数字/下划线，≤15，例如：session_query"
          />
          <div class="field-hint">PRD 约束：必填，只能包含英文字母、数字、下划线，最长 15 个字符。</div>
        </el-form-item>

        <el-form-item label="简介" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="60"
            show-word-limit
            placeholder="必填，≤60，例如：获取当前会话的历史消息"
          />
        </el-form-item>

        <el-form-item label="标签" prop="tags">
          <el-select
            v-model="form.tags"
            multiple
            filterable
            allow-create
            default-first-option
            :multiple-limit="5"
            placeholder="选择已有标签，或直接输入后按回车创建（最多 5 个）"
            style="width: 100%"
          >
            <el-option v-for="tag in tagOptions" :key="tag.id" :label="tag.name" :value="tag.name" />
          </el-select>
        </el-form-item>

        <el-form-item label="公开 / 私密">
          <el-switch
            v-model="form.isPublic"
            :active-value="VISIBILITY.PUBLIC"
            :inactive-value="VISIBILITY.PRIVATE"
          />
          <span class="inline-hint">
            {{ form.isPublic === VISIBILITY.PUBLIC ? '公开：所有用户可见、可被 Agent 挂载' : '私密：仅自己可见' }}
          </span>
        </el-form-item>
      </div>

      <div class="panel form-card">
        <div class="card-title">
          <span class="card-index">02</span>
          服务配置
          <span class="card-title-hint">服务类型：外部服务 · 安装方式：JSON 配置</span>
        </div>

        <div class="config-tags">
          <span class="config-pill">服务类型：外部服务</span>
          <span class="config-pill">安装方式：JSON 配置</span>
          <span class="config-pill">字段：description / command / args / cwd / env</span>
        </div>

        <el-form-item label="MCP 服务配置（JSON）">
          <el-input
            v-model="configText"
            type="textarea"
            :rows="11"
            class="mono config-editor"
            resize="vertical"
            :placeholder="`{\n  &quot;command&quot;: &quot;node&quot;,\n  &quot;args&quot;: [&quot;server.js&quot;],\n  &quot;cwd&quot;: &quot;E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo&quot;,\n  &quot;env&quot;: { &quot;DEMO_MODE&quot;: &quot;1&quot; }\n}`"
          />
          <div class="field-hint">
            STDIO：`command`（必填）、`args`、`cwd`、`env`；HTTP/SSE：`url`（必填）、`type`（`sse` / `streamableHttp`）；可选
            `timeoutSeconds`（默认 30）。提交前请保证 JSON 格式正确。
          </div>
          <div v-if="configError" class="config-error">{{ configError }}</div>
        </el-form-item>
      </div>

      <!-- 编辑已有服务时：获取 MCP 工具列表、核对并发布版本 -->
      <div v-if="isEdit" class="panel form-card">
        <div class="card-title">
          <span class="card-index">03</span>
          MCP 工具列表与发布
          <span class="card-title-hint">先获取工具列表并核对，再发布版本</span>
        </div>

        <div class="tool-toolbar">
          <div class="tool-toolbar-left">
            <el-tag
              v-if="detail?.publishedVersion"
              type="success"
              effect="light"
              round
              disable-transitions
            >
              已发布版本：v{{ detail.publishedVersion }}
            </el-tag>
            <el-tag v-else type="info" effect="light" round disable-transitions>尚未发布</el-tag>
            <span class="inline-hint">
              已入库工具：{{ tools.length }} 个 · 最近同步：{{ formatTime(detail?.toolsSyncedAt) }}
            </span>
          </div>
          <div class="tool-toolbar-right">
            <el-button :icon="Refresh" :loading="syncingTools" @click="onSyncTools">
              获取 MCP 工具列表
            </el-button>
          </div>
        </div>

        <div v-loading="toolsLoading" class="edit-tools">
          <el-empty
            v-if="!toolsLoading && tools.length === 0"
            :image-size="70"
            description="还没有工具：点击「获取 MCP 工具列表」从 MCP 服务拉取 tools/list"
          />
          <div v-for="tool in tools" :key="tool.id" class="edit-tool-item">
            <div class="edit-tool-head">
              <span class="tool-name mono">{{ tool.name }}</span>
              <el-tag
                size="small"
                disable-transitions
                :type="tool.status === ENABLE_STATUS.ENABLED ? 'success' : 'info'"
                effect="plain"
              >
                {{ tool.status === ENABLE_STATUS.ENABLED ? '启用' : '禁用' }}
              </el-tag>
              <span class="edit-tool-desc">{{ tool.description || '暂无工具描述' }}</span>
            </div>
            <details class="tool-schema-details">
              <summary>查看参数 Schema</summary>
              <pre class="mono tool-schema-code">{{
                tool.inputSchema ? JSON.stringify(tool.inputSchema, null, 2) : '无参数定义'
              }}</pre>
            </details>
          </div>
        </div>
      </div>
    </el-form>

    <!-- 从 mcpServers JSON 导入弹窗（新建页） -->
    <el-dialog v-model="importDialogVisible" title="从 MCP JSON 导入" width="700px" destroy-on-close>
      <div class="import-body">
        <p class="import-desc">
          支持粘贴 <span class="mono">mcpServers</span> 格式的配置（如外部客户端里的配置），或选择本地
          <span class="mono">.json</span> 文件：支持 <span class="mono">command / args / cwd / env</span>（STDIO）与
          <span class="mono">url / type</span>（HTTP / SSE），可一次导入多个服务。名称需为英文/数字/下划线 ≤15，简介 ≤60。
        </p>
        <el-input
          v-model="importText"
          type="textarea"
          :rows="10"
          class="mono"
          resize="vertical"
          placeholder='{"mcpServers":{"query_demo":{"description":"我的查询服务","command":"node","args":["server.js"],"cwd":"E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo"}}}'
        />
        <div class="import-actions">
          <el-button :icon="Upload" @click="triggerImportFile">选择 .json 文件</el-button>
          <input
            ref="importFileRef"
            type="file"
            accept=".json,application/json"
            style="display: none"
            @change="onImportFileChange"
          />
          <span class="inline-hint">
            示例文件：<span class="mono">tools/mcp-demo/mcp-servers.example.json</span>
          </span>
        </div>
      </div>
      <template #footer>
        <el-button @click="importDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="importing" @click="confirmImport">解析并导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.edit-wrap {
  max-width: 980px;
}

.back-link {
  padding: 0;
  margin-bottom: 10px;
  font-size: 13px;
}

.meta-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
  font-size: 12px;
  color: #6b7280;
}

.meta-item {
  padding: 2px 10px;
  background: #eef1f8;
  border-radius: 20px;
  line-height: 22px;
}

.header-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  flex-shrink: 0;
  padding-top: 24px;
}

.demo-tip {
  margin-bottom: 14px;
  border-radius: 10px;
}

.demo-tip :deep(.el-alert__description) {
  line-height: 1.65;
  word-break: break-all;
}

.form-card {
  padding: 20px 24px 8px;
  margin-bottom: 14px;
}

.card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: #111827;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px dashed #e5e7eb;
}

.card-index {
  font-size: 11px;
  font-weight: 600;
  color: var(--brand);
  background: var(--brand-soft);
  padding: 2px 7px;
  border-radius: 6px;
  letter-spacing: 0.5px;
}

.card-title-hint {
  margin-left: auto;
  font-size: 12px;
  font-weight: 400;
  color: #9ca3af;
}

.field-hint {
  margin-top: 5px;
  font-size: 12px;
  line-height: 1.5;
  color: #9ca3af;
  width: 100%;
}

.inline-hint {
  margin-left: 10px;
  font-size: 12px;
  color: #9ca3af;
}

.config-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 14px;
}

.config-pill {
  font-size: 12px;
  color: var(--text-secondary);
  background: var(--surface-subtle);
  border: 1px solid var(--divider-soft);
  border-radius: 20px;
  padding: 3px 10px;
}

.config-editor :deep(textarea) {
  font-family: ui-monospace, 'Cascadia Code', Consolas, Menlo, monospace;
  font-size: 12.5px;
  line-height: 1.6;
  background: var(--surface-code);
}

.config-error {
  margin-top: 6px;
  color: #f56c6c;
  font-size: 12px;
  line-height: 1.5;
}

.tool-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.tool-toolbar-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.tool-toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.edit-tools {
  min-height: 96px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-bottom: 8px;
}

.edit-tool-item {
  border: 1px solid var(--divider-soft);
  border-radius: 10px;
  padding: 11px 14px;
  background: var(--surface-subtle);
}

.edit-tool-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.edit-tool-head .tool-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.edit-tool-desc {
  color: var(--app-muted);
  font-size: 12px;
  line-height: 1.5;
}

.tool-schema-details {
  margin-top: 8px;
}

.tool-schema-details summary {
  cursor: pointer;
  color: var(--brand);
  font-size: 12px;
  user-select: none;
  outline: none;
}

.tool-schema-details .tool-schema-code {
  margin: 8px 0 0;
  padding: 10px 12px;
  background: #f1f4f9;
  border-radius: 8px;
  color: #374151;
  line-height: 1.55;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

.import-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.import-desc {
  margin: 0;
  color: #6b7280;
  font-size: 13px;
  line-height: 1.65;
}

.import-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.form-card :deep(.el-form-item) {
  margin-bottom: 18px;
}

.form-card :deep(.el-form-item__label) {
  font-weight: 500;
  color: #374151;
  padding-bottom: 4px;
}
</style>
