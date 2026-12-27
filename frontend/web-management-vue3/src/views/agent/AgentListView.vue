<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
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
        <h1>Agent 管理</h1>
        <p>创建并编排智能体：配置提示词、模型参数，挂载 MCP 服务与 Skill，发布后可进入对话。</p>
      </div>
      <el-button type="primary" size="large" :icon="Plus" @click="router.push('/agents/new')">
        新建 Agent
      </el-button>
    </div>

    <div class="panel filter-panel">
      <el-input
        v-model="query.keyword"
        class="keyword-input"
        placeholder="搜索 Agent 名称或描述"
        clearable
        :prefix-icon="Search"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-select v-model="query.visibility" clearable placeholder="可见性：全部" class="status-select">
        <el-option label="已公开" :value="FLAG.ON" />
        <el-option label="私密" :value="FLAG.OFF" />
      </el-select>
      <el-select v-model="query.tagId" clearable placeholder="选择标签" class="tag-select">
        <el-option v-for="tag in options.tags" :key="tag.id" :label="tag.name" :value="tag.id" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">搜索</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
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
                <h3 :title="row.name">{{ row.name }}</h3>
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

          <div class="card-status-row">
            <el-tag :type="agentStatusTagType(row.status)" effect="light" round>
              {{ agentStatusLabel(row.status) }}
            </el-tag>
            <span class="publish-time">
              {{ row.publishedAt ? `发布于 ${formatAgentDate(row.publishedAt)}` : '尚未发布' }}
            </span>
          </div>

          <p class="card-desc" :title="row.description || ''">{{ row.description || '暂无简介' }}</p>

          <div class="card-tags">
            <el-tag v-for="tag in row.tags" :key="tag.id" size="small" effect="plain" type="info">
              {{ tag.name }}
            </el-tag>
            <span v-if="!row.tags || row.tags.length === 0" class="muted">暂无标签</span>
          </div>

          <div class="card-meta">
            <div><span class="meta-label">拥有人</span><span>{{ row.ownerName || '-' }}</span></div>
            <div><span class="meta-label">更新时间</span><span>{{ formatAgentDate(row.updatedAt) }}</span></div>
          </div>

          <div class="card-footer">
            <div class="version-info">
              <el-tag v-if="row.publishedVersion" type="success" effect="plain">{{ row.publishedVersion }}</el-tag>
              <span v-else class="muted">未发布</span>
            </div>
            <div class="card-actions">
              <el-button
                type="primary"
                size="small"
                round
                :icon="ChatDotRound"
                :disabled="!canChat(row)"
                :title="canChat(row) ? '进入对话' : '请先发布版本'"
                @click="goChat(row)"
              >
                对话
              </el-button>
              <el-dropdown
                v-if="row.ownerId === currentUserId"
                trigger="click"
                @command="handleMore($event, row)"
              >
                <el-button text type="primary" size="small">更多操作</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="info" :icon="EditPen">编辑信息</el-dropdown-item>
                    <el-dropdown-item command="edit" :icon="EditPen">编辑/编排</el-dropdown-item>
                    <el-dropdown-item command="delete" :icon="Delete" divided>删除</el-dropdown-item>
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
  gap: 16px;
  padding: 6px 2px 0;
}

.page-heading h1 {
  font-size: 26px;
  font-weight: 700;
  color: #111827;
  letter-spacing: -0.3px;
}

.page-heading p {
  margin-top: 6px;
  color: #6b7280;
  font-size: 13px;
}

.panel {
  background: #ffffff;
  border: 1px solid #e9ecf5;
  border-radius: 14px;
  box-shadow: 0 4px 20px rgba(24, 39, 75, 0.035);
}

.filter-panel {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding: 16px 18px;
}

.keyword-input {
  width: 280px;
}

.status-select {
  width: 150px;
}

.tag-select {
  width: 160px;
}

.agent-card-wrap {
  min-height: 180px;
}

.empty-panel {
  padding: 40px 0;
}

.agent-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 18px;
}

.agent-card {
  padding: 20px 20px 16px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.agent-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 26px rgba(24, 39, 75, 0.09);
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
  gap: 11px;
  min-width: 0;
}

.agent-avatar {
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  border-radius: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #4f46e5;
  background: linear-gradient(135deg, #eef2ff, #e9e7ff);
  font-weight: 700;
  font-size: 16px;
}

.agent-avatar-img {
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  border-radius: 12px;
  object-fit: cover;
  background: #f3f4f8;
}

.card-title {
  min-width: 0;
}

.card-title h3 {
  font-size: 16px;
  color: #172033;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.agent-type {
  display: block;
  margin-top: 3px;
  color: #96a0b5;
  font-size: 11px;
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
  color: #9aa3b5;
  font-size: 11px;
}

.card-desc {
  min-height: 42px;
  color: #5f6b80;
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
  padding-top: 10px;
  border-top: 1px solid #f0f2f8;
  display: flex;
  flex-direction: column;
  gap: 5px;
  color: #59657a;
  font-size: 12px;
}

.card-meta > div {
  display: flex;
  justify-content: space-between;
  gap: 10px;
}

.meta-label {
  color: #99a3b7;
}

.card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 4px;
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
  color: #a0a8b8;
}
</style>
