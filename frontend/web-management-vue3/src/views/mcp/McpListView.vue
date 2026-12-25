<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  deleteMcpServer,
  listMcpTags,
  listMcpTools,
  pageMcpServers,
  syncMcpTools,
  testMcpConnection,
  updateMcpServerStatus,
  type McpServer,
  type TagItem,
  type ToolItem,
  type TransportType,
} from '@/api/mcp'

const router = useRouter()

const loading = ref(false)
const list = ref<McpServer[]>([])
const total = ref(0)
const tags = ref<TagItem[]>([])

const query = reactive<{
  page: number
  size: number
  keyword: string
  tag: string
  status: number | ''
  scope: 'all' | 'mine' | 'builtin'
}>({
  page: 1,
  size: 10,
  keyword: '',
  tag: '',
  status: '',
  scope: 'all',
})

// 行内操作 loading 状态
const togglingId = ref<number | null>(null)
const testingId = ref<number | null>(null)
const syncingId = ref<number | null>(null)

// 工具清单抽屉
const drawerVisible = ref(false)
const drawerServer = ref<McpServer | null>(null)
const currentTools = ref<ToolItem[]>([])
const toolsLoading = ref(false)
const drawerSyncing = ref(false)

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

function transportLabel(type: TransportType): string {
  if (type === 'STREAMABLE_HTTP') return 'HTTP'
  if (type === 'SSE') return 'SSE'
  return 'STDIO'
}

function transportTagType(type: TransportType): 'primary' | 'success' | 'warning' {
  if (type === 'STREAMABLE_HTTP') return 'success'
  if (type === 'SSE') return 'warning'
  return 'primary'
}

function healthMeta(health: string | null): { label: string; type: 'success' | 'danger' | 'info' } {
  if (health === 'ok') return { label: '连接正常', type: 'success' }
  if (health === 'fail') return { label: '连接异常', type: 'danger' }
  return { label: '未测试', type: 'info' }
}

async function loadList() {
  loading.value = true
  try {
    const data = await pageMcpServers({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      tag: query.tag || undefined,
      status: query.status === '' ? undefined : Number(query.status),
      scope: query.scope,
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

function onScopeChange() {
  query.page = 1
  loadList()
}

function onReset() {
  query.keyword = ''
  query.tag = ''
  query.status = ''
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
  const next = row.status === 1 ? 0 : 1
  togglingId.value = row.id
  try {
    await updateMcpServerStatus(row.id, next)
    row.status = next
    ElMessage.success(next === 1 ? `已启用「${row.name}」` : `已禁用「${row.name}」`)
  } catch (e) {
    ElMessage.error(errMsg(e))
  } finally {
    togglingId.value = null
  }
}

async function onTest(row: McpServer) {
  testingId.value = row.id
  try {
    const result = await testMcpConnection(row.id)
    row.healthStatus = 'ok'
    row.lastCheckedAt = result.checkedAt
    ElNotification({
      type: 'success',
      title: '连接成功',
      message: `${result.message}（耗时 ${result.latencyMs} ms）`,
    })
  } catch (e) {
    // 规范：连接失败返回业务码 1006，request 会抛出带 msg 的 Error
    row.healthStatus = 'fail'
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
    row.healthStatus = 'ok'
    ElMessage.success(`「${row.name}」同步成功，共 ${tools.length} 个工具`)
    drawerServer.value = row
    currentTools.value = tools
    drawerVisible.value = true
  } catch (e) {
    row.healthStatus = 'fail'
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
    server.healthStatus = 'ok'
    ElMessage.success(`同步成功，共 ${tools.length} 个工具`)
  } catch (e) {
    server.healthStatus = 'fail'
    ElMessage.error(errMsg(e))
  } finally {
    drawerSyncing.value = false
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
          登记按 MCP 协议提供工具包的外部服务，测试连接并获取工具清单，供 Agent 挂载使用。
        </p>
      </div>
      <el-button type="primary" :icon="Plus" size="large" @click="goCreate">新建 MCP 服务</el-button>
    </div>

    <!-- 筛选区 -->
    <div class="panel filter-bar">
      <el-radio-group v-model="query.scope" class="scope-switch" @change="onScopeChange">
        <el-radio-button value="all">全部</el-radio-button>
        <el-radio-button value="mine">我的 MCP</el-radio-button>
        <el-radio-button value="builtin">平台内置</el-radio-button>
      </el-radio-group>
      <el-input
        v-model="query.keyword"
        placeholder="搜索服务名称 / 简介"
        clearable
        style="width: 250px"
        :prefix-icon="Search"
        @keyup.enter="onSearch"
        @clear="onSearch"
      />
      <el-select v-model="query.tag" placeholder="全部标签" style="width: 160px" @change="onSearch">
        <el-option label="全部标签" value="" />
        <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.name" />
      </el-select>
      <el-select v-model="query.status" placeholder="全部状态" style="width: 140px" @change="onSearch">
        <el-option label="全部状态" value="" />
        <el-option label="已启用" :value="1" />
        <el-option label="已禁用" :value="0" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="onSearch">查询</el-button>
      <el-button :icon="Refresh" @click="onReset">重置</el-button>
      <div class="filter-count">共 {{ total }} 个服务</div>
    </div>

    <!-- 表格 -->
    <div class="panel table-panel">
      <el-table v-loading="loading" :data="list" row-key="id" class="mcp-table">
        <el-table-column label="服务名称" min-width="210">
          <template #default="{ row }">
            <div class="name-cell">
              <div class="server-name">
                <span>{{ row.name }}</span>
                <el-tag
                  v-if="row.builtin"
                  size="small"
                  type="warning"
                  effect="light"
                  round
                  disable-transitions
                >
                  平台内置
                </el-tag>
                <el-tag
                  v-else
                  size="small"
                  type="primary"
                  effect="plain"
                  round
                  disable-transitions
                >
                  我的
                </el-tag>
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
              <div class="server-desc">{{ row.description || '暂无简介' }}</div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="传输方式" width="96" align="center">
          <template #default="{ row }">
            <el-tag size="small" disable-transitions :type="transportTagType(row.transportType)" effect="light">
              {{ transportLabel(row.transportType) }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="标签" min-width="130">
          <template #default="{ row }">
            <div class="tag-cell">
              <el-tag v-for="t in row.tags" :key="t" size="small" disable-transitions type="info" effect="plain" round>
                {{ t }}
              </el-tag>
              <span v-if="!row.tags.length" class="muted">—</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="工具数" width="76" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="onOpenTools(row)">{{ row.toolCount }} 个</el-button>
          </template>
        </el-table-column>

        <el-table-column label="连接状态" width="106" align="center">
          <template #default="{ row }">
            <el-tooltip
              :content="row.lastCheckedAt ? `最近检查：${formatTime(row.lastCheckedAt)}` : '尚未测试连接'"
              placement="top"
            >
              <el-tag size="small" disable-transitions :type="healthMeta(row.healthStatus).type" effect="light" round>
                {{ healthMeta(row.healthStatus).label }}
              </el-tag>
            </el-tooltip>
          </template>
        </el-table-column>

        <el-table-column label="启用" width="72" align="center">
          <template #default="{ row }">
            <el-switch
              :model-value="row.status === 1"
              :loading="togglingId === row.id"
              @change="onToggleStatus(row)"
            />
          </template>
        </el-table-column>

        <el-table-column label="最近更新" width="150">
          <template #default="{ row }">
            <span class="time-cell">{{ formatTime(row.updatedAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="214" fixed="right">
          <template #default="{ row }">
            <div class="op-cell">
              <template v-if="row.editable">
                <el-button link type="primary" @click="goEdit(row)">编辑</el-button>
                <el-button link type="primary" :loading="testingId === row.id" @click="onTest(row)">测试</el-button>
                <el-button link type="primary" :loading="syncingId === row.id" @click="onSync(row)">同步工具</el-button>
                <el-button link type="danger" @click="onDelete(row)">删除</el-button>
              </template>
              <template v-else>
                <span class="readonly-tip">平台内置 · 只读</span>
                <el-button link type="primary" @click="onOpenTools(row)">查看工具</el-button>
              </template>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无 MCP 服务，点击右上角「新建 MCP 服务」开始">
            <el-button type="primary" :icon="Plus" @click="goCreate">新建 MCP 服务</el-button>
          </el-empty>
        </template>
      </el-table>

      <div class="pager">
        <el-pagination
          :current-page="query.page"
          :page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </div>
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
            <el-tag size="small" disable-transitions :type="transportTagType(drawerServer.transportType)" effect="light">
              {{ transportLabel(drawerServer.transportType) }}
            </el-tag>
            <span class="mono drawer-conn-text">
              {{ drawerServer.transportType === 'STDIO' ? drawerServer.command : drawerServer.url }}
            </span>
          </div>
          <el-button type="primary" :icon="Refresh" :loading="drawerSyncing" @click="onDrawerSync">
            重新同步
          </el-button>
        </div>
        <div class="drawer-hint">
          工具清单来自 MCP 服务的 <span class="mono">tools/list</span>；最近同步：
          {{ formatTime(drawerServer.toolsSyncedAt) }}
        </div>

        <div v-loading="toolsLoading" class="tool-list">
          <el-empty
            v-if="!toolsLoading && currentTools.length === 0"
            description="还没有工具，点击「重新同步」从 MCP 服务获取工具清单"
          />
          <div v-for="tool in currentTools" :key="tool.id" class="tool-card">
            <div class="tool-head">
              <div class="tool-title">
                <span class="tool-name mono">{{ tool.name }}</span>
                <el-tag size="small" disable-transitions :type="tool.status === 1 ? 'success' : 'info'" effect="plain">
                  {{ tool.status === 1 ? '启用' : '禁用' }}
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
  </div>
</template>

<style scoped>
.filter-count {
  margin-left: auto;
  color: #9ca3af;
  font-size: 12px;
}

.scope-switch {
  margin-right: 4px;
}

.readonly-tip {
  color: #9ca3af;
  font-size: 12px;
  white-space: nowrap;
}

.name-cell {
  padding: 4px 0;
}

.server-name {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-weight: 600;
  color: #111827;
  font-size: 14px;
  line-height: 1.4;
}

.server-desc {
  margin-top: 3px;
  color: #6b7280;
  font-size: 12px;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.tag-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.muted {
  color: #c0c4cc;
}

.time-cell {
  color: #4b5563;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.op-cell {
  display: flex;
  align-items: center;
  flex-wrap: nowrap;
  gap: 2px;
}

.op-cell :deep(.el-button + .el-button) {
  margin-left: 4px;
}

.mcp-table :deep(.el-table__cell) {
  padding: 11px 0;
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
  color: #4b5563;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.drawer-hint {
  color: #9ca3af;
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
  color: #1f2937;
}

.tool-code {
  color: #9ca3af;
  font-size: 11px;
  padding-top: 2px;
}

.tool-desc {
  margin: 8px 0 10px;
  color: #4b5563;
  font-size: 13px;
  line-height: 1.55;
}

.tool-schema-label {
  font-size: 11px;
  color: #9ca3af;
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
</style>
