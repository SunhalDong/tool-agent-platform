<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ChatDotRound, Delete, EditPen, Plus, Refresh, Search } from '@element-plus/icons-vue'
import TagPicker from '@/components/agent/TagPicker.vue'
import {
  deleteAgent,
  getAgentDetail,
  getAgentOptions,
  getAgentPage,
  touchRecent,
  updateAgent,
  updateAgentVisibility,
} from '@/api/agent'
import type {
  AgentDetailVO,
  AgentListVO,
  AgentOptionsVO,
  AgentSaveRequest,
  TagVO,
} from '@/api/agent'
import {
  AGENT_STATUS,
  FLAG,
  agentStatusLabel,
  agentStatusTagType,
  agentTypeLabel,
  editModeLabel,
  publicLabel,
} from '@/constants/agent'
import { formatAgentDate, getCurrentUserId } from '@/utils/agent'

const router = useRouter()
const currentUserId = getCurrentUserId()
const loading = ref(false)
const list = ref<AgentListVO[]>([])
const total = ref(0)

const publishedCount = computed(
  () => list.value.filter((item) => item.status === AGENT_STATUS.PUBLISHED).length,
)
const publicCount = computed(
  () => list.value.filter((item) => item.isPublic === FLAG.ON).length,
)

function setVisibilityFilter(val: number | undefined) {
  query.visibility = val
  handleSearch()
}
const options = ref<AgentOptionsVO>({
  mcpServers: [],
  standaloneTools: [],
  skills: [],
  tags: [],
  modelProviders: [],
  defaultModelProvider: null,
  defaultModelName: null,
})

const query = reactive({
  page: 1,
  size: 10,
  keyword: '',
  visibility: undefined as number | undefined,
  tagId: undefined as number | undefined,
})

async function loadOptions() {
  try {
    options.value = await getAgentOptions()
  } catch {
    // http 拦截器已经给出错误提示
  }
}

async function loadList() {
  loading.value = true
  try {
    const result = await getAgentPage({
      page: query.page,
      size: query.size,
      keyword: query.keyword.trim() || undefined,
      isPublic: query.visibility,
      tagId: query.tagId,
    })
    list.value = result.records || []
    total.value = result.total || 0
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  loadList()
}

function handleReset() {
  query.keyword = ''
  query.visibility = undefined
  query.tagId = undefined
  query.page = 1
  loadList()
}

function handleSizeChange() {
  query.page = 1
  loadList()
}

function handleCurrentChange() {
  loadList()
}

function goEdit(row: AgentListVO) {
  router.push({ name: 'agent-edit', params: { id: row.id } })
}

function canChat(row: AgentListVO) {
  if (row.status !== AGENT_STATUS.PUBLISHED) return false
  return row.ownerId === currentUserId || row.isPublic === FLAG.ON
}

async function goChat(row: AgentListVO) {
  if (!canChat(row)) return
  try {
    await touchRecent({ agentId: row.id })
  } catch {
    // 最近使用记录失败不影响进入对话入口
  }
  router.push({ path: '/conversation', query: { agentId: row.id } })
}

async function handleVisibilityChange(row: AgentListVO, value: string | number | boolean) {
  const target = Boolean(value) ? FLAG.ON : FLAG.OFF
  try {
    await updateAgentVisibility(row.id, target)
    row.isPublic = target
    ElMessage.success(target === FLAG.ON ? '已设为公开' : '已设为私密')
    await loadList()
  } catch {
    // http 拦截器已经给出错误提示，开关保持原值
  }
}

function handleMore(command: string | number | object, row: AgentListVO) {
  if (typeof command !== 'string') return
  if (command === 'info') openInfoDialog(row)
  if (command === 'edit') goEdit(row)
  if (command === 'delete') handleDelete(row)
}

async function handleDelete(row: AgentListVO) {
  try {
    await ElMessageBox.confirm(
      `确定删除 Agent「${row.name}」吗？删除后将同时删除该 Agent 下的所有对话及历史消息，且不可恢复。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  }
  try {
    await deleteAgent(row.id)
    ElMessage.success('删除成功')
    if (list.value.length === 1 && query.page > 1) {
      query.page -= 1
    }
    await loadList()
  } catch {
    // http 拦截器已经给出错误提示
  }
}

const infoDialogVisible = ref(false)
const infoSaving = ref(false)
const infoDetail = ref<AgentDetailVO | null>(null)
const infoForm = reactive({
  name: '',
  description: '',
  tagIds: [] as number[],
})

async function openInfoDialog(row: AgentListVO) {
  try {
    const detail = await getAgentDetail(row.id)
    infoDetail.value = detail
    infoForm.name = detail.name || ''
    infoForm.description = detail.description || ''
    infoForm.tagIds = detail.tags ? detail.tags.map((t) => t.id) : []
    infoDialogVisible.value = true
  } catch {
    // http 拦截器已经给出错误提示
  }
}

function onTagCreated(tag: TagVO) {
  if (!options.value.tags.some((item) => item.id === tag.id)) {
    options.value.tags.push(tag)
  }
}

function toSaveRequest(detail: AgentDetailVO): AgentSaveRequest {
  return {
    name: detail.name,
    description: detail.description,
    avatar: detail.avatar,
    systemPrompt: detail.systemPrompt,
    modelProvider: detail.modelProvider,
    modelName: detail.modelName,
    temperature: Number(detail.temperature ?? 0.7),
    topP: Number(detail.topP ?? 1),
    maxTokens: detail.maxTokens ?? 2048,
    historyRounds: detail.historyRounds ?? 10,
    outputFormat: detail.outputFormat || 'markdown',
    openingMessage: detail.openingMessage,
    suggestedQuestions: detail.suggestedQuestions || [],
    deepThinking: detail.deepThinking ?? 0,
    agentType: detail.agentType || 'CHAT',
    editMode: detail.editMode || 'SINGLE',
    tagIds: detail.tags ? detail.tags.map((t) => t.id) : [],
    isPublic: detail.isPublic,
  }
}

async function saveInfo() {
  if (!infoDetail.value) return
  const name = infoForm.name.trim()
  const description = infoForm.description.trim()
  if (!name) {
    ElMessage.warning('请输入 Agent 名称')
    return
  }
  if (name.length > 15) {
    ElMessage.warning('名称不能超过15个字符')
    return
  }
  if (!description) {
    ElMessage.warning('请输入 Agent 简介')
    return
  }
  if (description.length > 60) {
    ElMessage.warning('简介不能超过60个字符')
    return
  }
  infoSaving.value = true
  try {
    const base = toSaveRequest(infoDetail.value)
    await updateAgent(infoDetail.value.id, {
      ...base,
      name,
      description,
      tagIds: [...infoForm.tagIds],
    })
    ElMessage.success('信息已保存')
    infoDialogVisible.value = false
    await loadList()
  } catch {
    // http 拦截器已经给出错误提示
  } finally {
    infoSaving.value = false
  }
}

onMounted(() => {
  loadOptions()
  loadList()
})
</script>

<template>
  <div class="agent-list-page">
    <div class="page-heading">
      <div>
        <h1 class="page-title">Agent 管理</h1>
        <p class="page-subtitle">创建并编排智能体：配置系统提示词、大模型参数，挂载 MCP 工具与 Skills，发布后即可开启流式对话。</p>
      </div>
      <el-button type="primary" size="large" :icon="Plus" @click="router.push('/agents/new')">
        新建 Agent
      </el-button>
    </div>

    <div class="kpi-strip">
      <div class="kpi-card">
        <span class="kpi-label">智能体总数</span>
        <span class="kpi-value">{{ total }}</span>
        <span class="kpi-sub">当前筛选范围内全部 Agent</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">已发布可对话</span>
        <span class="kpi-value accent">{{ publishedCount }}</span>
        <span class="kpi-sub">本页已发布版本数量</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">公开共享</span>
        <span class="kpi-value">{{ publicCount }}</span>
        <span class="kpi-sub">本页对团队可见智能体</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">标签分类</span>
        <span class="kpi-value">{{ options.tags.length }}</span>
        <span class="kpi-sub">可用于按场景快速检索</span>
      </div>
    </div>

    <div class="panel filter-panel">
      <div class="pill-tabs" role="tablist" aria-label="可见性筛选">
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.visibility === undefined }"
          @click="setVisibilityFilter(undefined)"
        >
          全部
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.visibility === FLAG.ON }"
          @click="setVisibilityFilter(FLAG.ON)"
        >
          已公开
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: query.visibility === FLAG.OFF }"
          @click="setVisibilityFilter(FLAG.OFF)"
        >
          私密
        </button>
      </div>

      <div class="filter-controls">
        <el-input
          v-model="query.keyword"
          class="keyword-input"
          placeholder="搜索 Agent 名称或简介"
          clearable
          :prefix-icon="Search"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        />
        <el-select v-model="query.tagId" clearable placeholder="按标签筛选" class="tag-select" @change="handleSearch">
          <el-option v-for="tag in options.tags" :key="tag.id" :label="tag.name" :value="tag.id" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">搜索</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
    </div>

    <div v-loading="loading" class="agent-card-wrap">
      <el-empty
        v-if="!loading && list.length === 0"
        description="暂无 Agent，点击右上角新建 Agent 开始配置"
        class="panel empty-panel"
      />
      <div v-else class="agent-grid">
        <article v-for="row in list" :key="row.id" class="panel agent-card">
          <div class="card-head">
            <div class="card-identity">
              <img v-if="row.avatar" :src="row.avatar" :alt="row.name" class="agent-avatar-img" />
              <span v-else class="agent-avatar">{{ (row.name || 'A').slice(0, 1) }}</span>
              <div class="card-title">
                <div class="card-title-row">
                  <h3 :title="row.name">{{ row.name }}</h3>
                  <span
                    class="status-dot"
                    :class="row.status === AGENT_STATUS.PUBLISHED ? 'online' : 'draft'"
                    :title="agentStatusLabel(row.status)"
                  />
                </div>
                <span class="agent-type">{{ agentTypeLabel(row.agentType) }} · {{ editModeLabel(row.editMode) }}</span>
              </div>
            </div>
            <div class="visibility-control">
              <template v-if="row.ownerId === currentUserId">
                <el-switch
                  :model-value="row.isPublic === FLAG.ON"
                  inline-prompt
                  active-text="公开"
                  inactive-text="私密"
                  @change="handleVisibilityChange(row, $event)"
                />
              </template>
              <el-tag v-else :type="row.isPublic === FLAG.ON ? 'success' : 'info'" effect="plain" round>
                {{ publicLabel(row.isPublic) }}
              </el-tag>
            </div>
          </div>

          <p class="card-desc" :title="row.description || ''">{{ row.description || '暂无简介，点击编排补充人设与提示词。' }}</p>

          <div class="card-tags">
            <el-tag :type="agentStatusTagType(row.status)" size="small" effect="light" round>
              {{ agentStatusLabel(row.status) }}
            </el-tag>
            <el-tag v-if="row.publishedVersion" size="small" type="success" effect="plain" round>
              {{ row.publishedVersion }}
            </el-tag>
            <el-tag v-for="tag in row.tags" :key="tag.id" size="small" effect="plain" type="info" round>
              {{ tag.name }}
            </el-tag>
            <span v-if="!row.tags || row.tags.length === 0" class="muted">无标签</span>
          </div>

          <div class="card-meta">
            <div><span class="meta-label">拥有人</span><span class="meta-val">{{ row.ownerName || '-' }}</span></div>
            <div><span class="meta-label">更新</span><span class="meta-val tabular-nums">{{ formatAgentDate(row.updatedAt) }}</span></div>
          </div>

          <div class="card-footer">
            <span class="publish-time tabular-nums">
              {{ row.publishedAt ? `发布于 ${formatAgentDate(row.publishedAt)}` : '草稿状态' }}
            </span>
            <div class="card-actions">
              <el-button
                v-if="row.ownerId === currentUserId"
                size="small"
                :icon="EditPen"
                @click="goEdit(row)"
              >
                编排
              </el-button>
              <el-button
                type="primary"
                size="small"
                round
                :icon="ChatDotRound"
                :disabled="!canChat(row)"
                :title="canChat(row) ? '进入对话' : '请先发布版本'"
                @click="goChat(row)"
              >
                开启对话
              </el-button>
              <el-dropdown
                v-if="row.ownerId === currentUserId"
                trigger="click"
                @command="handleMore($event, row)"
              >
                <el-button text size="small" class="more-link-btn">更多</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="info" :icon="EditPen">编辑基础信息</el-dropdown-item>
                    <el-dropdown-item command="edit" :icon="EditPen">进入完整编排</el-dropdown-item>
                    <el-dropdown-item command="delete" :icon="Delete" divided>删除 Agent</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>
        </article>
      </div>

      <div v-if="total > 0" class="pagination-wrap">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @size-change="handleSizeChange"
          @current-change="handleCurrentChange"
        />
      </div>
    </div>

    <el-dialog v-model="infoDialogVisible" title="编辑信息" width="540px" destroy-on-close>
      <el-form label-width="72px" label-position="left">
        <el-form-item label="名称" required>
          <el-input v-model="infoForm.name" maxlength="15" show-word-limit placeholder="请输入 Agent 名称" />
        </el-form-item>
        <el-form-item label="简介" required>
          <el-input
            v-model="infoForm.description"
            type="textarea"
            :rows="3"
            maxlength="60"
            show-word-limit
            placeholder="简单介绍这个 Agent 的用途"
          />
        </el-form-item>
        <el-form-item label="标签">
          <TagPicker
            v-model="infoForm.tagIds"
            :tags="options.tags"
            :max="5"
            @tag-created="onTagCreated"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="infoDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="infoSaving" @click="saveInfo">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.agent-list-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.page-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  padding: 2px 2px 0;
}

.page-heading h1 {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.02em;
  line-height: 1.25;
}

.page-heading p {
  margin-top: 6px;
  color: var(--app-muted);
  font-size: 13px;
}

.panel {
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}

.filter-panel {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding: 12px 16px;
}

.filter-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.keyword-input {
  width: 240px;
}

.tag-select {
  width: 156px;
}

.card-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.meta-val {
  color: var(--text-body);
}

.more-link-btn {
  color: var(--app-muted);
}

.agent-card-wrap {
  min-height: 180px;
}

.empty-panel {
  padding: 44px 0;
}

.agent-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(350px, 1fr));
  gap: 16px;
}

.agent-card {
  padding: 18px 20px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  animation: card-enter 260ms var(--ease-out) both;
  transition:
    transform 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    border-color var(--duration-fast) ease;
}

.agent-card:nth-child(2) { animation-delay: 40ms; }
.agent-card:nth-child(3) { animation-delay: 75ms; }
.agent-card:nth-child(4) { animation-delay: 105ms; }
.agent-card:nth-child(n + 5) { animation-delay: 130ms; }

@keyframes card-enter {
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
  .agent-card:hover {
    transform: translateY(-2px);
    border-color: var(--brand-border);
    box-shadow: var(--shadow-md);
  }
}

@media (prefers-reduced-motion: reduce) {
  .agent-card {
    animation: none;
  }

  .agent-card:hover {
    transform: none;
  }
}

.card-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
}

.card-identity {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.agent-avatar {
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  border-radius: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  background: var(--brand-gradient);
  box-shadow: 0 6px 14px rgba(var(--brand-rgb), 0.26);
  font-weight: 700;
  font-size: 16px;
}

.agent-avatar-img {
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  border-radius: 11px;
  object-fit: cover;
  background: var(--surface-muted);
  border: 1px solid var(--app-border);
}

.card-title {
  min-width: 0;
}

.card-title h3 {
  font-size: 15px;
  color: var(--text-primary);
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.agent-type {
  display: block;
  margin-top: 3px;
  color: var(--text-faint);
  font-size: 12px;
}

.visibility-control {
  flex-shrink: 0;
}

.card-status-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.publish-time {
  color: var(--text-faint);
  font-size: 12px;
}

.card-desc {
  min-height: 42px;
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.65;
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
}

.card-meta {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--surface-subtle);
  border: 1px solid #edf1f7;
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: var(--text-body);
  font-size: 12px;
}

.card-meta > div {
  display: flex;
  justify-content: space-between;
  gap: 10px;
}

.meta-label {
  color: var(--app-muted);
}

.card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 4px;
  margin-top: auto;
}

.card-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  padding-top: 18px;
}

.muted {
  color: var(--text-faint);
}
</style>
