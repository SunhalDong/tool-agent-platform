<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElNotification, type FormInstance, type FormRules } from 'element-plus'
import { ArrowLeft, Delete, Plus, Refresh, Upload } from '@element-plus/icons-vue'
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

const route = useRoute()
const router = useRouter()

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
// 从 MCP 配置 JSON 导入（新建页）：粘贴 mcpServers 配置或选择 .json 文件
const importDialogVisible = ref(false)
const importText = ref('')
const importing = ref(false)
const importFileRef = ref<HTMLInputElement | null>(null)
const formRef = ref<FormInstance>()
const tagOptions = ref<TagItem[]>([])
const detail = ref<McpServer | null>(null)

interface EnvRow {
  key: string
  value: string
}

const form = reactive<{
  name: string
  description: string
  transportType: TransportType
  url: string
  command: string
  args: string[]
  envRows: EnvRow[]
  timeoutSeconds: number
  status: number
  tags: string[]
}>({
  name: '',
  description: '',
  transportType: 'STDIO',
  url: '',
  command: '',
  args: [],
  envRows: [],
  timeoutSeconds: 30,
  status: 1,
  tags: [],
})

const rules: FormRules = {
  name: [
    { required: true, message: '请输入服务名称', trigger: 'blur' },
    { max: 100, message: '服务名称不能超过 100 个字符', trigger: 'blur' },
  ],
  transportType: [{ required: true, message: '请选择传输方式', trigger: 'change' }],
  url: [
    {
      validator: (_rule, value: string, callback) => {
        if (form.transportType === 'STDIO') {
          callback()
          return
        }
        const text = (value || '').trim()
        if (!text) {
          callback(new Error('请填写服务地址'))
          return
        }
        if (!/^https?:\/\/\S+$/i.test(text)) {
          callback(new Error('服务地址需以 http:// 或 https:// 开头'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  command: [
    {
      validator: (_rule, value: string, callback) => {
        if (form.transportType !== 'STDIO') {
          callback()
          return
        }
        if (!(value || '').trim()) {
          callback(new Error('请填写启动命令'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
}

function errMsg(e: unknown): string {
  return e instanceof Error ? e.message : String(e)
}

function formatTime(value: string | null | undefined): string {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 19)
}

function nowLocalString(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

function healthLabel(health: string | null): string {
  if (health === 'ok') return '连接正常'
  if (health === 'fail') return '连接异常'
  return '未测试'
}

function healthType(health: string | null): 'success' | 'danger' | 'info' {
  if (health === 'ok') return 'success'
  if (health === 'fail') return 'danger'
  return 'info'
}

function resetForm() {
  form.name = ''
  form.description = ''
  form.transportType = 'STDIO'
  form.url = ''
  form.command = ''
  form.args = []
  form.envRows = []
  form.timeoutSeconds = 30
  form.status = 1
  form.tags = []
  detail.value = null
  tools.value = []
  formRef.value?.clearValidate()
}

function fillForm(server: McpServer) {
  form.name = server.name
  form.description = server.description ?? ''
  form.transportType = server.transportType
  form.url = server.url ?? ''
  form.command = server.command ?? ''
  form.args = Array.isArray(server.args) && server.args.length ? [...server.args] : []
  form.envRows = Object.entries(server.env ?? {}).map(([key, value]) => ({ key, value }))
  form.timeoutSeconds = server.timeoutSeconds ?? 30
  form.status = server.status
  form.tags = [...(server.tags ?? [])]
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
    if (!server.editable) {
      ElMessage.warning('该 MCP 服务为平台内置服务，当前身份只读，不能编辑')
      router.replace('/mcp')
      return
    }
    detail.value = server
    fillForm(server)
    formRef.value?.clearValidate()
    await loadTools()
  } catch (e) {
    ElMessage.error(errMsg(e))
    router.replace('/mcp')
  } finally {
    loading.value = false
  }
}

/** 获取工具清单：调用 MCP 服务 tools/list 并写入 tool 表 */
async function onSyncTools() {
  if (id.value === null) {
    ElMessage.warning('请先保存服务，再获取工具清单')
    return
  }
  syncingTools.value = true
  try {
    const list = await syncMcpTools(id.value)
    tools.value = list
    // 只刷新详情元信息，不回填表单，避免丢掉还没保存的表单修改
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

function onTransportChange() {
  formRef.value?.clearValidate(['url', 'command'])
}

// ==================== 从 MCP 配置 JSON 导入（“用户上传自己的 MCP”轻量入口） ====================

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
    if (!name) throw new Error('MCP 服务缺少名称')
    const url = typeof value.url === 'string' ? value.url.trim() : ''
    const typeRaw = String(value.type ?? value.transportType ?? value.transport ?? '').toLowerCase()
    const command = typeof value.command === 'string' ? value.command.trim() : ''
    if (!url && !command) throw new Error(`服务「${name}」缺少 command 或 url`)
    if (url && !/^https?:\/\//i.test(url)) throw new Error(`服务「${name}」的 url 需以 http:// 或 https:// 开头`)

    const transportType: TransportType = url
      ? typeRaw.includes('sse')
        ? 'SSE'
        : 'STREAMABLE_HTTP'
      : 'STDIO'
    const args = Array.isArray(value.args) ? value.args.map((a) => String(a)) : []
    const env: Record<string, string> = {}
    if (value.env && typeof value.env === 'object' && !Array.isArray(value.env)) {
      for (const [k, v] of Object.entries(value.env as Record<string, unknown>)) {
        if (k.trim()) env[k.trim()] = v === null || v === undefined ? '' : String(v)
      }
    }
    const tags = Array.isArray(value.tags)
      ? value.tags.map((t) => String(t)).filter(Boolean).slice(0, 5)
      : ['导入']

    return {
      name,
      description:
        typeof value.description === 'string' && value.description.trim()
          ? value.description.trim()
          : '从 MCP 配置 JSON 导入',
      transportType,
      url: url || null,
      command: url ? null : command,
      args: url ? null : args,
      env: url ? null : Object.keys(env).length > 0 ? env : null,
      timeoutSeconds: 30,
      status: 1,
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
  const isStdio = form.transportType === 'STDIO'
  const env: Record<string, string> = {}
  for (const row of form.envRows) {
    const key = row.key.trim()
    if (key) env[key] = row.value
  }
  return {
    name: form.name.trim(),
    description: form.description.trim() || null,
    transportType: form.transportType,
    url: isStdio ? null : form.url.trim(),
    command: isStdio ? form.command.trim() : null,
    args: isStdio ? form.args.map((a) => a ?? '').filter((a) => a.trim() !== '') : null,
    env: isStdio && Object.keys(env).length > 0 ? env : null,
    timeoutSeconds: form.timeoutSeconds,
    status: form.status,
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
  saving.value = true
  try {
    const payload = buildPayload()
    if (isEdit.value && id.value !== null) {
      await updateMcpServer(id.value, payload)
      ElMessage.success('保存成功')
      await loadDetail()
    } else {
      const newId = await createMcpServer(payload)
      ElMessage.success('创建成功，可以点击「测试连接」验证服务')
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
      detail.value.healthStatus = 'ok'
      detail.value.lastCheckedAt = result.checkedAt
    }
    ElNotification({
      type: 'success',
      title: '连接成功',
      message: `${result.message}（耗时 ${result.latencyMs} ms），可点击下方「获取工具清单」将工具写入工具表`,
    })
  } catch (e) {
    // 规范：连接失败返回业务码 1006，request 会抛出带 msg 的 Error
    if (detail.value) {
      detail.value.healthStatus = 'fail'
      detail.value.lastCheckedAt = nowLocalString()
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
          填写服务名称与连接配置；保存后点击「测试连接」验证连通性，再到下方「工具清单与发布」获取工具清单并发布版本。
        </p>
        <div v-if="isEdit && detail" class="meta-strip">
          <el-tag size="small" :type="healthType(detail.healthStatus)" effect="light" round>
            连接状态：{{ healthLabel(detail.healthStatus) }}
          </el-tag>
          <span class="meta-item">最近检查：{{ formatTime(detail.lastCheckedAt) }}</span>
          <span class="meta-item">已入库工具：{{ detail.toolCount }} 个</span>
          <span class="meta-item">最近同步：{{ formatTime(detail.toolsSyncedAt) }}</span>
        </div>
      </div>
      <div v-if="!isEdit" class="header-actions">
        <el-button :icon="Upload" @click="openImportDialog">从 MCP JSON 导入</el-button>
      </div>
    </div>

    <el-alert
      v-if="!isEdit"
      class="demo-tip"
      type="info"
      :closable="false"
      show-icon
      title="没有现成的 MCP 服务？仓库自带一个演示服务可用于测试"
      description="tools/mcp-demo/server.js：STDIO 方式 → 启动命令填 node，启动参数填该文件的绝对路径；或执行 node tools/mcp-demo/server.js --http --port 9000 后，用 STREAMABLE_HTTP 方式填 http://127.0.0.1:9000/mcp。"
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

        <el-form-item label="服务名称" prop="name">
          <el-input
            v-model="form.name"
            maxlength="100"
            show-word-limit
            placeholder="例如：会话查询服务"
          />
        </el-form-item>

        <el-form-item label="简介" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="一句话说明这个服务能做什么，例如：获取当前会话的历史消息"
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
          <div class="field-hint">标签用于列表筛选，也可以给 Agent / Skill 共用。</div>
        </el-form-item>

        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" />
          <span class="inline-hint">
            {{ form.status === 1 ? '启用：Agent 编排页可选择挂载该服务' : '禁用：Agent 编排页将不再显示该服务' }}
          </span>
        </el-form-item>
      </div>

      <div class="panel form-card">
        <div class="card-title">
          <span class="card-index">02</span>
          连接配置
          <span class="card-title-hint">连接配置只在这里保存一份，服务下的工具共享它</span>
        </div>

        <el-form-item label="传输方式" prop="transportType">
          <el-radio-group v-model="form.transportType" @change="onTransportChange">
            <el-radio-button value="STDIO">STDIO（本地进程）</el-radio-button>
            <el-radio-button value="STREAMABLE_HTTP">STREAMABLE_HTTP</el-radio-button>
            <el-radio-button value="SSE">SSE</el-radio-button>
          </el-radio-group>
          <div class="field-hint">
            STDIO：由后端启动本地子进程，通过标准输入输出通信；STREAMABLE_HTTP / SSE：连接远程 HTTP 服务。
          </div>
        </el-form-item>

        <!-- STDIO 连接配置 -->
        <template v-if="form.transportType === 'STDIO'">
          <el-form-item label="启动命令" prop="command">
            <el-input
              v-model="form.command"
              placeholder="例如：node 或 C:\Program Files\nodejs\node.exe"
            />
            <div class="field-hint">后端用这个命令启动 MCP 服务子进程；后端所在环境的 PATH 需能找到该命令。</div>
          </el-form-item>

          <el-form-item label="启动参数 args">
            <div class="kv-list">
              <div v-for="(_, index) in form.args" :key="index" class="kv-row">
                <el-input
                  v-model="form.args[index]"
                  placeholder="例如：E:/cuit/校内实习/tool-agent-platform/tools/mcp-demo/server.js"
                />
                <el-button
                  :icon="Delete"
                  circle
                  plain
                  type="danger"
                  title="删除该参数"
                  @click="form.args.splice(index, 1)"
                />
              </div>
              <div>
                <el-button plain size="small" :icon="Plus" @click="form.args.push('')">
                  添加参数
                </el-button>
              </div>
            </div>
            <div class="field-hint">每个参数一行，按顺序传给启动命令。</div>
          </el-form-item>

          <el-form-item label="环境变量 env">
            <div class="kv-list">
              <div v-for="(row, index) in form.envRows" :key="index" class="kv-row env-row">
                <el-input v-model="row.key" placeholder="变量名" />
                <el-input v-model="row.value" placeholder="变量值" />
                <el-button
                  :icon="Delete"
                  circle
                  plain
                  type="danger"
                  title="删除该环境变量"
                  @click="form.envRows.splice(index, 1)"
                />
              </div>
              <div>
                <el-button plain size="small" :icon="Plus" @click="form.envRows.push({ key: '', value: '' })">
                  添加环境变量
                </el-button>
              </div>
            </div>
            <div class="field-hint">可选；敏感凭证不要写死在参数里，可在这里用环境变量传入。</div>
          </el-form-item>
        </template>

        <!-- HTTP / SSE 连接配置 -->
        <template v-else>
          <el-form-item label="服务地址" prop="url">
            <el-input
              v-model="form.url"
              :placeholder="
                form.transportType === 'SSE'
                  ? '例如：http://127.0.0.1:9000/sse'
                  : '例如：http://127.0.0.1:9000/mcp'
              "
            />
            <div class="field-hint">
              {{
                form.transportType === 'SSE'
                  ? 'MCP SSE 端点；只填到主机端口（如 http://127.0.0.1:9000）时默认使用 /sse。'
                  : 'MCP Streamable HTTP 端点；只填到主机端口（如 http://127.0.0.1:9000）时默认使用 /mcp。'
              }}
            </div>
          </el-form-item>
        </template>

        <el-form-item label="超时秒数" prop="timeoutSeconds">
          <el-input-number
            v-model="form.timeoutSeconds"
            :min="1"
            :max="600"
            :step="5"
            controls-position="right"
            style="width: 160px"
          />
          <span class="inline-hint">连接与 tools/list 调用的超时时间，默认 30 秒</span>
        </el-form-item>
      </div>

      <!-- 编辑已有服务时：获取工具清单、核对并发布版本（对应原型「获取 → 核对并发布」） -->
      <div v-if="isEdit" class="panel form-card">
        <div class="card-title">
          <span class="card-index">03</span>
          工具清单与发布
          <span class="card-title-hint">先获取工具清单并核对，再发布版本（发布后列表会显示版本号）</span>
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
              获取工具清单
            </el-button>
            <el-button type="primary" :loading="publishing" @click="onPublish">发布版本</el-button>
          </div>
        </div>

        <div v-loading="toolsLoading" class="edit-tools">
          <el-empty
            v-if="!toolsLoading && tools.length === 0"
            :image-size="70"
            description="还没有工具：点击「获取工具清单」从 MCP 服务拉取 tools/list"
          />
          <div v-for="tool in tools" :key="tool.id" class="edit-tool-item">
            <div class="edit-tool-head">
              <span class="tool-name mono">{{ tool.name }}</span>
              <el-tag
                size="small"
                disable-transitions
                :type="tool.status === 1 ? 'success' : 'info'"
                effect="plain"
              >
                {{ tool.status === 1 ? '启用' : '禁用' }}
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

      <div class="form-footer">
        <el-button @click="goBack">取消</el-button>
        <el-button v-if="isEdit" :loading="testing" @click="onTest">测试连接</el-button>
        <el-button type="primary" :loading="saving" @click="onSubmit">
          {{ isEdit ? '保存修改' : '创建服务' }}
        </el-button>
      </div>
    </el-form>

    <!-- 从 MCP 配置 JSON 导入弹窗（新建页） -->
    <el-dialog v-model="importDialogVisible" title="从 MCP 配置 JSON 导入" width="700px" destroy-on-close>
      <div class="import-body">
        <p class="import-desc">
          支持粘贴 <span class="mono">mcpServers</span> 格式的配置，或选择本地
          <span class="mono">.json</span> 文件：支持 <span class="mono">command / args / env</span>（STDIO）与
          <span class="mono">url / type</span>（HTTP / SSE），可一次导入多个服务。导入后归属当前身份（我的 MCP）。
        </p>
        <el-input
          v-model="importText"
          type="textarea"
          :rows="10"
          class="mono"
          resize="vertical"
          placeholder='{"mcpServers":{"我的查询服务":{"command":"node","args":["E:/.../server.js"],"env":{"KEY":"value"}},"我的知识库服务":{"url":"http://127.0.0.1:9000/mcp","type":"streamableHttp"}}}'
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
  max-width: 940px;
}

.back-link {
  padding: 0;
  margin-bottom: 10px;
  font-size: 13px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  padding-top: 24px;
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
  color: #4f6ef7;
  background: #eef2ff;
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

.kv-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.kv-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.env-row :deep(.el-input) {
  flex: 1;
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
  border: 1px solid #e8ebf2;
  border-radius: 10px;
  padding: 11px 14px;
  background: #fbfcfe;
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
  color: #1f2937;
}

.edit-tool-desc {
  color: #6b7280;
  font-size: 12px;
  line-height: 1.5;
}

.tool-schema-details {
  margin-top: 8px;
}

.tool-schema-details summary {
  cursor: pointer;
  color: #4f6ef7;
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

.form-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 4px 0 24px;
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
