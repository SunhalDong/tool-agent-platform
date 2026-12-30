<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import { ArrowDown, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  deleteMcpServer,
  listMcpTags,
  listMcpTools,
  pageMcpServers,
  syncMcpTools,
  testMcpConnection,
  updateMcpServerPublic,
  updateMcpServerStatus,
  type McpServer,
  type TagItem,
  type ToolItem,
} from '@/api/mcp'
import {
  CONFIG_TYPE,
  ENABLE_STATUS,
  HEALTH,
  HEALTH_FILTER,
  SERVER_STATUS,
  TRANSPORT,
  VISIBILITY,
  errMsg,
  formatTime,
  healthMeta,
  nowLocalString,
  transportLabel,
  type HealthFilter,
} from '@/utils/mcp'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

const loading = ref(false)
const list = ref<McpServer[]>([])
const total = ref(0)
const tags = ref<TagItem[]>([])

const healthyCount = computed(() => list.value.filter((item) => item.healthStatus === HEALTH.OK).length)
const totalToolsCount = computed(() => list.value.reduce((acc, item) => acc + (item.toolCount || 0), 0))
const publicMcpCount = computed(() => list.value.filter((item) => item.isPublic === VISIBILITY.PUBLIC).length)

function setHealthFilter(val: HealthFilter) {
  query.health = val
  onSearch()
}

function healthDotClass(row: McpServer): string {
  if (testingId.value === row.id || syncingId.value === row.id) return 'warning'
  if (row.healthStatus === HEALTH.OK) return 'online'
  if (row.healthStatus === HEALTH.FAIL) return 'error'
  return 'draft'
}

/** 仅拥有者可编辑 / 启停 / 公开私密 / 测试 / 同步 / 发布 / 删除；公开的他人服务只读可见 */
function isOwner(row: McpServer): boolean {
  return auth.user?.id === row.userId
}

const query = reactive<{
  page: number
  size: number
  keyword: string
  tag: string
  health: HealthFilter
}>({
  page: 1,
  size: 9,
  keyword: '',
  tag: '',
  health: '',
})

// 行内操作 loading 状态（同时用于「处理中」状态展示）
const togglingId = ref<number | null>(null)
const testingId = ref<number | null>(null)
const syncingId = ref<number | null>(null)
const publicChangingId = ref<number | null>(null)

// 工具清单抽屉
const drawerVisible = ref(false)
const drawerServer = ref<McpServer | null>(null)
const currentTools = ref<ToolItem[]>([])
const toolsLoading = ref(false)
const drawerSyncing = ref(false)

// 服务使用（接入说明）弹窗
const usageVisible = ref(false)
const usageServer = ref<McpServer | null>(null)

const usageConfigText = computed(() => {
  const row = usageServer.value
  if (!row) return ''
  const entry: Record<string, unknown> = {}
  if (row.transportType === TRANSPORT.STDIO) {
    entry.command = row.command || ''
    if (row.args?.length) entry.args = row.args
    if (row.cwd) entry.cwd = row.cwd
    if (row.env && Object.keys(row.env).length) entry.env = row.env
  } else {
    entry.url = row.url || ''
    entry.type = row.transportType === TRANSPORT.SSE ? CONFIG_TYPE.SSE : CONFIG_TYPE.STREAMABLE_HTTP
  }
  return JSON.stringify({ mcpServers: { [row.name]: entry } }, null, 2)
})

/** PRD 状态：处理中 / 可用 / 异常（未测试显示待检测） */
function statusMeta(row: McpServer): { label: string; type: 'success' | 'danger' | 'warning' | 'info' } {
  if (testingId.value === row.id || syncingId.value === row.id) {
    return { label: '处理中', type: 'warning' }
  }
  return healthMeta(row.healthStatus)
}

async function loadList() {
  loading.value = true
  try {
    const data = await pageMcpServers({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      tag: query.tag || undefined,
      health: query.health || undefined,
    })
    list.value = data.records
    total.value = data.total
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    loading.value = false
  }
}

async function loadTags() {
  try {
    tags.value = await listMcpTags()
  } catch {
    // 标签加载失败不阻断列表
  }
}

function onSearch() {
  query.page = 1
  loadList()
}

function onReset() {
  query.keyword = ''
  query.tag = ''
  query.health = ''
  query.page = 1
  loadList()
}

function onPageChange(page: number) {
  query.page = page
  loadList()
}

function onSizeChange(size: number) {
  query.size = size
  query.page = 1
  loadList()
}

function goCreate() {
  router.push('/mcp/new')
}

function goEdit(row: McpServer) {
  router.push(`/mcp/${row.id}/edit`)
}

async function onToggleStatus(row: McpServer) {
  const next = row.status === SERVER_STATUS.ENABLED ? SERVER_STATUS.DISABLED : SERVER_STATUS.ENABLED
  togglingId.value = row.id
  try {
    await updateMcpServerStatus(row.id, next)
    row.status = next
    ElMessage.success(next === SERVER_STATUS.ENABLED ? `已启用「${row.name}」` : `已禁用「${row.name}」`)
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    togglingId.value = null
  }
}

async function onTogglePublic(row: McpServer) {
  const next = row.isPublic === VISIBILITY.PUBLIC ? VISIBILITY.PRIVATE : VISIBILITY.PUBLIC
  publicChangingId.value = row.id
  try {
    await updateMcpServerPublic(row.id, next)
    row.isPublic = next
    ElMessage.success(next === VISIBILITY.PUBLIC ? `「${row.name}」已设为公开` : `「${row.name}」已设为私密`)
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    publicChangingId.value = null
  }
}

async function onTest(row: McpServer) {
  testingId.value = row.id
  try {
    const result = await testMcpConnection(row.id)
    row.healthStatus = HEALTH.OK
    row.lastCheckedAt = result.checkedAt
    ElNotification({
      type: 'success',
      title: '连接成功',
      message: `${result.message}（耗时 ${result.latencyMs} ms）`,
    })
  } catch (e) {
    // 规范：连接失败返回业务码 1006，request 会抛出带 msg 的 Error
    row.healthStatus = HEALTH.FAIL
    row.lastCheckedAt = nowLocalString()
    ElNotification({
      type: 'error',
      title: '连接失败',
      message: errMsg(e) || '请检查连接配置',
      duration: 7000,
    })
  } finally {
    testingId.value = null
  }
}

async function onSync(row: McpServer) {
  syncingId.value = row.id
  try {
    const tools = await syncMcpTools(row.id)
    row.toolCount = tools.length
    row.healthStatus = HEALTH.OK
    ElMessage.success(`「${row.name}」获取工具成功，共 ${tools.length} 个工具`)
    drawerServer.value = row
    currentTools.value = tools
    drawerVisible.value = true
  } catch (e) {
    row.healthStatus = HEALTH.FAIL
    ElMessage.error(errMsg(e))
  } finally {
    syncingId.value = null
  }
}

async function onOpenTools(row: McpServer) {
  drawerServer.value = row
  drawerVisible.value = true
  toolsLoading.value = true
  try {
    currentTools.value = await listMcpTools(row.id)
  } catch (e) {
    currentTools.value = []
    ElMessage.error(errMsg(e))
  } finally {
    toolsLoading.value = false
  }
}

async function onDrawerSync() {
  const server = drawerServer.value
  if (!server) return
  drawerSyncing.value = true
  try {
    const tools = await syncMcpTools(server.id)
    currentTools.value = tools
    server.toolCount = tools.length
    server.healthStatus = HEALTH.OK
    ElMessage.success(`获取工具成功，共 ${tools.length} 个工具`)
  } catch (e) {
    server.healthStatus = HEALTH.FAIL
    ElMessage.error(errMsg(e))
  } finally {
    drawerSyncing.value = false
  }
}

function onUse(row: McpServer) {
  usageServer.value = row
  usageVisible.value = true
}

async function copyUsageConfig() {
  const text = usageConfigText.value
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制接入脚本')
  } catch {
    try {
      const textarea = document.createElement('textarea')
      textarea.value = text
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
      ElMessage.success('已复制接入脚本')
    } catch {
      ElMessage.error('复制失败，请手动选择文本复制')
    }
  }
}

async function onMore(command: string | number | object, row: McpServer) {
  const cmd = String(command)
  if (cmd === 'test') {
    await onTest(row)
  } else if (cmd === 'sync') {
    await onSync(row)
  } else if (cmd === 'tools') {
    await onOpenTools(row)
  } else if (cmd === 'toggle') {
    await onToggleStatus(row)
  } else if (cmd === 'delete') {
    await onDelete(row)
  }
}

async function onDelete(row: McpServer) {
  try {
    await ElMessageBox.confirm(
      `确定要删除（归档）MCP 服务「${row.name}」吗？归档后该服务将从列表隐藏，其工具停用，并自动解除 Agent 挂载与工具授权；历史记录会保留。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' },
    )
  } catch {
    return // 用户取消
  }
  try {
    await deleteMcpServer(row.id)
    ElMessage.success('已归档')
    if (list.value.length === 1 && query.page > 1) {
      query.page -= 1
    }
    await loadList()
    await loadTags()
  } catch (e) {
    ElMessage.error(errMsg(e))
  }
}

onMounted(() => {
  loadTags()
  loadList()
})
</script>

<template>
  <div class="mcp-list-page">
    <div class="page-header">
      <div>
        <h1 class="page-title">MCP 服务管理</h1>
        <p class="page-subtitle">
          登记外部 MCP 服务（JSON 配置），连接获取工具清单并入库，供 Agent 编排挂载与调用。
        </p>
      </div>
      <el-button type="primary" :icon="Plus" size="large" @click="goCreate">新建 MCP 服务</el-button>
    </div>

    <div class="kpi-strip">
      <div class="kpi-card">
        <span class="kpi-label">MCP 服务总数</span>
        <span class="kpi-value">{{ total }}</span>
        <span class="kpi-sub">已登记的外部工具服务</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">连接可用</span>
        <span class="kpi-value accent">{{ healthyCount }}</span>
        <span class="kpi-sub">本页连通性校验通过</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">已同步工具</span>
        <span class="kpi-value">{{ totalToolsCount }}</span>
        <span class="kpi-sub">本页可授权给 Agent 调用</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">公开共享</span>
        <span class="kpi-value">{{ publicMcpCount }}</span>
        <span class="kpi-sub">本页团队成员可见服务</span>
      </div>
    </div>

    <!-- 筛选区 -->
    <div class="panel filter-bar mcp-filter-bar">
      <div class="pill-tabs" role="tablist" aria-label="健康状态筛选">
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.health === '' }"
          @click="setHealthFilter('')"
        >
          全部
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.health === HEALTH.OK }"
          @click="setHealthFilter(HEALTH.OK)"
        >
          可用
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.health === HEALTH.FAIL }"
          @click="setHealthFilter(HEALTH.FAIL)"
        >
          异常
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.health === HEALTH_FILTER.NONE }"
          @click="setHealthFilter(HEALTH_FILTER.NONE)"
        >
          待检测
        </button>
      </div>

      <div class="mcp-filter-controls">
        <el-input
          v-model="query.keyword"
          placeholder="搜索名称 / 简介"
          clearable
          style="width: 240px"
          :prefix-icon="Search"
          @keyup.enter="onSearch"
          @clear="onSearch"
        />
        <el-select v-model="query.tag" placeholder="全部标签" style="width: 150px" @change="onSearch">
          <el-option label="全部标签" value="" />
          <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.name" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
        <el-button :icon="Refresh" @click="onReset">重置</el-button>
      </div>
    </div>

    <!-- 卡片列表 -->
    <div v-loading="loading" class="mcp-grid">
      <div v-for="row in list" :key="row.id" class="mcp-card">
        <div class="card-top">
          <div class="card-title-row">
            <span class="status-dot" :class="healthDotClass(row)" :title="statusMeta(row).label" />
            <span class="mcp-name" :title="row.name">{{ row.name }}</span>
            <el-tag
              v-if="row.publishedVersion"
              size="small"
              type="success"
              effect="plain"
              round
              disable-transitions
            >
              v{{ row.publishedVersion }}
            </el-tag>
          </div>
          <el-tag size="small" :type="statusMeta(row).type" effect="light" round disable-transitions>
            {{ statusMeta(row).label }}
          </el-tag>
        </div>

        <p class="card-desc">{{ row.description || '暂无简介' }}</p>

        <div class="card-tags">
          <el-tag v-for="t in row.tags" :key="t" size="small" type="info" effect="plain" round disable-transitions>
            {{ t }}
          </el-tag>
          <span v-if="!row.tags.length" class="muted">暂无标签</span>
        </div>

        <div class="card-meta">
          <div class="meta-item">
            <span class="meta-label">拥有者</span>
            <span class="meta-value">{{ row.ownerName || '—' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">外部应用关联</span>
            <span class="meta-value">{{ row.agentCount ?? 0 }} 个</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">工具</span>
            <el-button link type="primary" class="tool-link" @click="onOpenTools(row)">
              {{ row.toolCount }} 个
            </el-button>
          </div>
          <div class="meta-item">
            <span class="meta-label">传输</span>
            <span class="meta-value">{{ transportLabel(row.transportType) }}</span>
          </div>
          <div class="meta-item meta-wide">
            <span class="meta-label">更新时间</span>
            <span class="meta-value">{{ formatTime(row.updatedAt) }}</span>
          </div>
        </div>

        <div class="card-bottom">
          <div
            class="public-switch"
            :title="row.isPublic === VISIBILITY.PUBLIC ? '公开：所有用户可见、可被 Agent 挂载' : '私密：仅自己可见'"
          >
            <template v-if="isOwner(row)">
              <span class="public-label">{{ row.isPublic === VISIBILITY.PUBLIC ? '公开' : '私密' }}</span>
              <el-switch
                :model-value="row.isPublic === VISIBILITY.PUBLIC"
                :loading="publicChangingId === row.id"
                @change="onTogglePublic(row)"
              />
            </template>
            <template v-else>
              <span class="public-label">{{ row.isPublic === VISIBILITY.PUBLIC ? '公开' : '私密' }}</span>
              <span class="readonly-hint">他人创建 · 只读</span>
            </template>
          </div>
          <div class="card-actions">
            <el-button type="primary" plain size="small" @click="onUse(row)">服务使用</el-button>
            <el-button v-if="isOwner(row)" size="small" @click="goEdit(row)">编辑</el-button>
            <el-dropdown v-if="isOwner(row)" trigger="click" @command="onMore($event, row)">
              <el-button size="small" class="more-btn">
                更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="test" :disabled="testingId === row.id">测试连接</el-dropdown-item>
                  <el-dropdown-item command="sync" :disabled="syncingId === row.id">获取工具列表</el-dropdown-item>
                  <el-dropdown-item command="tools">查看工具清单</el-dropdown-item>
                  <el-dropdown-item command="toggle" :disabled="togglingId === row.id">
                    {{ row.status === SERVER_STATUS.ENABLED ? '禁用服务' : '启用服务' }}
                  </el-dropdown-item>
                  <el-dropdown-item command="delete" divided>删除（归档）</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
      </div>

      <div v-if="!loading && list.length === 0" class="empty-wrap panel">
        <el-empty description="暂无 MCP 服务，点击右上角「新建 MCP 服务」开始">
          <el-button type="primary" :icon="Plus" @click="goCreate">新建 MCP 服务</el-button>
        </el-empty>
      </div>
    </div>

    <div class="pager">
      <el-pagination
        :current-page="query.page"
        :page-size="query.size"
        :total="total"
        :page-sizes="[9, 18, 36]"
        layout="total, sizes, prev, pager, next"
        background
        @current-change="onPageChange"
        @size-change="onSizeChange"
      />
    </div>

    <!-- 工具清单抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :title="drawerServer ? `工具清单 · ${drawerServer.name}` : '工具清单'"
      size="660px"
      destroy-on-close
    >
      <div v-if="drawerServer" class="drawer-body">
        <div class="drawer-toolbar">
          <div class="drawer-conn">
            <el-tag size="small" disable-transitions type="primary" effect="light">
              {{ transportLabel(drawerServer.transportType) }}
            </el-tag>
            <span class="mono drawer-conn-text">
              {{ drawerServer.transportType === TRANSPORT.STDIO ? drawerServer.command : drawerServer.url }}
            </span>
          </div>
          <el-button type="primary" :icon="Refresh" :loading="drawerSyncing" @click="onDrawerSync">
            刷新工具列表
          </el-button>
        </div>
        <div class="drawer-hint">
          工具清单来自 MCP 服务的 <span class="mono">tools/list</span>；最近同步：
          {{ formatTime(drawerServer.toolsSyncedAt) }}
        </div>

        <div v-loading="toolsLoading" class="tool-list">
          <el-empty
            v-if="!toolsLoading && currentTools.length === 0"
            description="还没有工具，点击「刷新工具列表」从 MCP 服务获取工具清单"
          />
          <div v-for="tool in currentTools" :key="tool.id" class="tool-card">
            <div class="tool-head">
              <div class="tool-title">
                <span class="tool-name mono">{{ tool.name }}</span>
                <el-tag size="small" disable-transitions :type="tool.status === ENABLE_STATUS.ENABLED ? 'success' : 'info'" effect="plain">
                  {{ tool.status === ENABLE_STATUS.ENABLED ? '启用' : '禁用' }}
                </el-tag>
              </div>
              <div class="tool-code mono">{{ tool.toolCode }}</div>
            </div>
            <p class="tool-desc">{{ tool.description || '暂无工具描述' }}</p>
            <div class="tool-schema">
              <div class="tool-schema-label">输入参数 Schema</div>
              <pre class="mono tool-schema-code">{{
                tool.inputSchema ? JSON.stringify(tool.inputSchema, null, 2) : '无参数定义'
              }}</pre>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>

    <!-- 服务使用（接入说明）弹窗 -->
    <el-dialog
      v-model="usageVisible"
      :title="usageServer ? `服务使用 · ${usageServer.name}` : '服务使用'"
      width="640px"
      destroy-on-close
    >
      <div v-if="usageServer" class="usage-body">
        <p class="usage-desc">
          在 <b>Agent 编排页</b> 选择该 MCP 服务并授权工具后，对话中模型即可调用它的工具；
          外部客户端可复制以下 <span class="mono">mcpServers</span> 配置接入本服务。
        </p>
        <div class="usage-meta">
          <el-tag size="small" effect="light" :type="statusMeta(usageServer).type">
            状态：{{ statusMeta(usageServer).label }}
          </el-tag>
          <el-tag size="small" effect="plain">{{ transportLabel(usageServer.transportType) }}</el-tag>
          <span class="inline-hint">工具 {{ usageServer.toolCount }} 个 · 已发布 {{ usageServer.publishedVersion ? 'v' + usageServer.publishedVersion : '未发布' }}</span>
        </div>
        <div class="usage-code-head">
          <span>接入脚本</span>
          <el-button link type="primary" @click="copyUsageConfig">复制</el-button>
        </div>
        <pre class="mono usage-code">{{ usageConfigText }}</pre>
      </div>
      <template #footer>
        <el-button type="primary" @click="usageVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.filter-count {
  margin-left: auto;
  color: #9ca3af;
  font-size: 12px;
}

.mcp-filter-bar {
  justify-content: space-between;
  gap: 12px;
}

.mcp-filter-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.mcp-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 16px;
  min-height: 180px;
}

.empty-wrap {
  grid-column: 1 / -1;
  padding: 32px 0;
}

.mcp-card {
  display: flex;
  flex-direction: column;
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  padding: 18px 20px 15px;
  box-shadow: var(--shadow-sm);
  animation: mcp-card-enter 260ms var(--ease-out) both;
  transition:
    transform 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    border-color var(--duration-fast) ease;
}

.mcp-card:nth-child(2) { animation-delay: 40ms; }
.mcp-card:nth-child(3) { animation-delay: 75ms; }
.mcp-card:nth-child(4) { animation-delay: 105ms; }
.mcp-card:nth-child(n + 5) { animation-delay: 130ms; }

@keyframes mcp-card-enter {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (hover: hover) and (pointer: fine) {
  .mcp-card:hover {
    transform: translateY(-2px);
    border-color: var(--brand-border);
    box-shadow: var(--shadow-md);
  }
}

@media (prefers-reduced-motion: reduce) {
  .mcp-card {
    animation: none;
  }

  .mcp-card:hover {
    transform: none;
  }
}

.card-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.card-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}

.mcp-name {
  font-weight: 600;
  font-size: 15px;
  color: var(--text-primary);
  line-height: 1.4;
  word-break: break-all;
}

.card-desc {
  margin: 8px 0 10px;
  min-height: 40px;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  min-height: 24px;
  margin-bottom: 10px;
}

.muted {
  color: var(--text-faint);
  font-size: 12px;
}

.card-meta {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--surface-subtle);
  border: 1px solid var(--divider-soft);
  margin-bottom: 12px;
}

.meta-item {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 12px;
}

.meta-wide {
  grid-column: 1 / -1;
}

.meta-label {
  color: var(--text-faint);
  flex-shrink: 0;
}

.meta-value {
  color: var(--text-body);
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tool-link {
  padding: 0;
  height: auto;
  font-size: 12px;
}

.card-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
}

.public-switch {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--app-muted);
}

.public-label {
  color: var(--text-secondary);
  white-space: nowrap;
  flex-shrink: 0;
}

.readonly-hint {
  color: var(--text-faint);
  font-size: 11px;
  white-space: nowrap;
}

.card-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.more-btn {
  margin-left: 0;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.drawer-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
  height: 100%;
}

.drawer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.drawer-conn {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.drawer-conn-text {
  color: var(--text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.drawer-hint {
  color: var(--text-faint);
  font-size: 12px;
  margin-bottom: 4px;
}

.tool-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 160px;
}

.tool-card {
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 14px 16px;
  background: #fbfcfe;
}

.tool-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.tool-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.tool-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.tool-code {
  color: var(--text-faint);
  font-size: 11px;
  padding-top: 2px;
}

.tool-desc {
  margin: 8px 0 10px;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.tool-schema-label {
  font-size: 11px;
  color: var(--text-faint);
  margin-bottom: 5px;
  letter-spacing: 0.3px;
}

.tool-schema-code {
  margin: 0;
  padding: 10px 12px;
  background: #f1f4f9;
  border-radius: 8px;
  color: #374151;
  line-height: 1.55;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-word;
}

.usage-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.usage-desc {
  margin: 0;
  color: #4b5563;
  font-size: 13px;
  line-height: 1.65;
}

.usage-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.usage-code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: #6b7280;
  margin-top: 4px;
}

.usage-code {
  margin: 0;
  padding: 12px 14px;
  background: #f1f4f9;
  border-radius: 10px;
  color: #374151;
  line-height: 1.6;
  overflow-x: auto;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>
