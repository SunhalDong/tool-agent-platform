<template>
  <div class="skill-list-page">
    <div class="page-header">
      <div>
        <h1 class="page-title">Skills 管理</h1>
        <p class="page-subtitle">管理可复用的任务规则与技能包，支持在线编写与 ZIP 导入并挂载到对话 Agent</p>
      </div>
      <div class="actions">
        <el-button @click="goImport">
          <el-icon><Upload /></el-icon>
          导入 Skill 包
        </el-button>
        <el-button type="primary" size="large" @click="goCreate">
          <el-icon><Plus /></el-icon>
          新建 Skill
        </el-button>
      </div>
    </div>

    <div class="kpi-strip">
      <div class="kpi-card">
        <span class="kpi-label">Skills 总数</span>
        <span class="kpi-value">{{ total }}</span>
        <span class="kpi-sub">当前筛选范围内全部技能</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">已启用</span>
        <span class="kpi-value accent">{{ enabledSkillCount }}</span>
        <span class="kpi-sub">本页可动态注入对话提示词</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">公开共享</span>
        <span class="kpi-value">{{ publicSkillCount }}</span>
        <span class="kpi-sub">本页团队可见技能规则</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-label">技能标签</span>
        <span class="kpi-value">{{ tagOptions.length }}</span>
        <span class="kpi-sub">按领域快速分类筛选</span>
      </div>
    </div>

    <div class="panel filter-bar filters">
      <div class="pill-tabs" role="tablist" aria-label="可见性筛选">
        <button
          type="button"
          class="pill-tab"
          :class="{ active: activeTab === 'all' }"
          @click="selectSkillTab('all')"
        >
          全部
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: activeTab === 'public' }"
          @click="selectSkillTab('public')"
        >
          已公开
        </button>
        <button
          type="button"
          class="pill-tab"
          :class="{ active: activeTab === 'private' }"
          @click="selectSkillTab('private')"
        >
          私密
        </button>
      </div>

      <div class="search-tag-group">
        <el-input
          v-model="keyword"
          placeholder="搜索 ID 或名称，回车搜索"
          clearable
          style="width: 240px"
          @keyup.enter="handleSearch"
          @clear="handleSearch"
        >
          <template #append>
            <el-button @click="handleSearch">
              <el-icon><Search /></el-icon>
            </el-button>
          </template>
        </el-input>

        <el-select
          v-model="selectedTag"
          placeholder="选择标签"
          clearable
          filterable
          style="width: 160px"
          @change="handleTagChange"
        >
          <el-option
            v-for="t in tagOptions"
            :key="t"
            :label="t"
            :value="t"
          />
        </el-select>

        <el-radio-group v-model="viewMode" class="view-switch">
          <el-radio-button value="card">
            <el-icon><Grid /></el-icon>
            <span class="view-label">卡片</span>
          </el-radio-button>
          <el-radio-button value="list">
            <el-icon><List /></el-icon>
            <span class="view-label">列表</span>
          </el-radio-button>
        </el-radio-group>
      </div>
    </div>

    <!-- 卡片视图 -->
    <div v-if="viewMode === 'card'" v-loading="loading" class="card-grid">
      <SkillCard
        v-for="item in list"
        :key="item.id"
        :skill="item as unknown as Record<string, unknown>"
        @status-change="handleStatusChange"
        @public-change="handlePublicChange"
        @edit="goEdit"
        @publish="handlePublish"
        @remove="handleDelete"
      />
      <el-empty
        v-if="!loading && list.length === 0"
        description="暂无 Skill"
        style="grid-column: 1 / -1"
      />
    </div>

    <!-- 列表视图 -->
    <div v-else v-loading="loading" class="table-wrapper">
      <el-table
        :data="list"
        row-key="id"
        border
        stripe
        size="small"
        empty-text="暂无 Skill"
        style="width: 100%"
      >
        <el-table-column label="名称 / ID" min-width="200">
          <template #default="{ row }">
            <div class="name-cell">
              <span class="name-text" :title="row.name">{{ row.name || '未命名 Skill' }}</span>
              <el-tag size="small" type="info">ID: {{ row.id }}</el-tag>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="来源" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="isExternal(row) ? 'warning' : 'success'">
              {{ isExternal(row) ? '外部导入' : '内部创建' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="描述" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.description || '暂无描述' }}
          </template>
        </el-table-column>

        <el-table-column label="版本" width="90">
          <template #default="{ row }">
            {{ row.version || '-' }}
          </template>
        </el-table-column>

        <el-table-column label="拥有者 / 更新" width="180">
          <template #default="{ row }">
            <div>拥有者：{{ ownerText(row) }}</div>
            <div class="sub-text">
              更新：{{ formatTime(row.updated_at || row.updatedAt || row.created_at) }}
            </div>
          </template>
        </el-table-column>

        <el-table-column label="标签" min-width="160">
          <template #default="{ row }">
            <div class="tags-cell">
              <template v-if="getTags(row).length">
                <el-tag
                  v-for="t in getTags(row)"
                  :key="t"
                  size="small"
                  type="info"
                >
                  {{ t }}
                </el-tag>
              </template>
              <span v-else class="no-tags">暂无标签</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="发布时间" width="150">
          <template #default="{ row }">
            {{ row.published_at || row.publishedAt ? formatTime(row.published_at || row.publishedAt) : '未发布' }}
          </template>
        </el-table-column>

        <el-table-column label="启用 / 公开" width="150">
          <template #default="{ row }">
            <div class="switch-col">
              <div class="switch-item">
                <span class="switch-label">启用</span>
                <el-switch
                  size="small"
                  :model-value="Number(row.status ?? 1) === 1"
                  @change="(val: string | number | boolean) => handleStatusChange(row, Boolean(val))"
                />
              </div>
              <div class="switch-item">
                <span class="switch-label">公开</span>
                <el-switch
                  size="small"
                  :model-value="isPublicVal(row)"
                  @change="(val: string | number | boolean) => handlePublicChange(row, Boolean(val))"
                />
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <el-button link type="primary" @click="goEdit(row)">编辑</el-button>
              <el-button link type="primary" @click="handlePublish(row)">发布</el-button>
              <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="pagination">
      <el-pagination
        v-model:current-page="pageNum"
        v-model:page-size="pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @size-change="loadList"
        @current-change="loadList"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Plus, Upload, Search, Grid, List } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SkillCard from './SkillCard.vue'
import {
  deleteSkill,
  getSkillPage,
  getSkillTags,
  publishSkill,
  setSkillPublic,
  setSkillStatus
} from '@/api/skill'
import type { SkillListVO, SkillPageQuery } from '@/types/skill'

const router = useRouter()
const loading = ref(false)
const list = ref<SkillListVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(20)
const activeTab = ref<'all' | 'public' | 'private'>('all')
const keyword = ref('')
const selectedTag = ref('')
const tagOptions = ref<string[]>([])

const enabledSkillCount = computed(
  () => list.value.filter((item) => Number(toRecord(item).status ?? 1) === 1).length,
)
const publicSkillCount = computed(() => list.value.filter((item) => isPublicVal(item)).length)

function selectSkillTab(tab: 'all' | 'public' | 'private') {
  activeTab.value = tab
  handleTabChange()
}

const VIEW_STORAGE_KEY = 'skill_list_view_mode'
const savedView = localStorage.getItem(VIEW_STORAGE_KEY)
const viewMode = ref<'card' | 'list'>(savedView === 'list' ? 'list' : 'card')

watch(viewMode, (val) => {
  localStorage.setItem(VIEW_STORAGE_KEY, val)
})

function toRecord(row: SkillListVO): Record<string, unknown> {
  return row as unknown as Record<string, unknown>
}

function isPublicVal(row: SkillListVO): boolean {
  const r = toRecord(row)
  const v = r.is_public ?? r.isPublic
  return v === true || v === 1 || v === '1' || v === 'true'
}

function isExternal(row: SkillListVO): boolean {
  const r = toRecord(row)
  const t = r.source_type ?? r.sourceType ?? 'INTERNAL'
  return String(t).toUpperCase() === 'EXTERNAL'
}

function ownerText(row: SkillListVO): string {
  const r = toRecord(row)
  const id = r.user_id ?? r.userId
  if (id == null || id === '') return '-'
  const num = Number(id)
  return Number.isNaN(num) ? String(id) : `用户${String(num).padStart(2, '0')}`
}

function getTags(row: SkillListVO): string[] {
  const r = toRecord(row)
  if (Array.isArray(r.tags) && r.tags.length) {
    return (r.tags as unknown[]).map((x) => String(x))
  }
  try {
    const meta = r.metadata
    if (meta) {
      const obj = typeof meta === 'string' ? JSON.parse(meta) : meta
      const tags = (obj as Record<string, unknown>)?.tags
      if (Array.isArray(tags)) {
        return tags.map((x) => String(x))
      }
    }
  } catch {
    // ignore
  }
  return []
}

function buildParams(): SkillPageQuery {
  return {
    pageNum: pageNum.value,
    pageSize: pageSize.value,
    keyword: keyword.value?.trim() || undefined,
    tag: selectedTag.value || undefined,
    filterType: activeTab.value
  }
}

async function loadTags() {
  try {
    const tags = await getSkillTags()
    tagOptions.value = Array.isArray(tags) ? tags : []
  } catch (e) {
    console.error('加载标签失败:', e)
  }
}

async function loadList() {
  loading.value = true
  try {
    const data = await getSkillPage(buildParams())
    list.value = data?.records || []
    total.value = data?.total || 0
  } catch (e) {
    console.error(e)
  } finally {
    loading.value = false
  }
}

function handleTabChange() {
  pageNum.value = 1
  loadList()
}

function handleSearch() {
  pageNum.value = 1
  loadList()
}

function handleTagChange() {
  pageNum.value = 1
  loadList()
}

function goCreate() {
  router.push('/skill/create')
}

function goImport() {
  router.push('/skill/import')
}

function goEdit(row: SkillListVO) {
  const s = toRecord(row)
  const id = s?.id ?? s?.skillId ?? s?.skill_id
  if (id == null) {
    ElMessage.warning('缺少 Skill ID')
    return
  }
  sessionStorage.setItem(`skill_edit_cache_${id}`, JSON.stringify(row))
  router.push(`/skill/${id}/edit`)
}

async function handlePublicChange(row: SkillListVO, val: boolean) {
  const s = toRecord(row)
  const id = s?.id ?? s?.skillId ?? s?.skill_id
  if (id == null) {
    ElMessage.warning('缺少 Skill ID')
    return
  }

  const oldIsPublic = s.isPublic
  const oldSnake = s.is_public

  s.is_public = val ? 1 : 0
  s.isPublic = val
  list.value = [...list.value]

  try {
    await setSkillPublic(id as number | string, val)
    ElMessage.success(val ? '已设为公开' : '已设为不公开')
  } catch (e: unknown) {
    s.is_public = oldSnake
    s.isPublic = oldIsPublic
    list.value = [...list.value]
    const err = e as { response?: { data?: { message?: string } }; message?: string }
    ElMessage.error(err?.response?.data?.message || err?.message || '切换公开状态失败')
  }
}

async function handleStatusChange(row: SkillListVO, val: boolean) {
  const s = toRecord(row)
  const id = s?.id ?? s?.skillId ?? s?.skill_id
  if (id == null) {
    ElMessage.warning('缺少 Skill ID')
    return
  }

  const oldStatus = s.status
  s.status = val ? 1 : 0
  list.value = [...list.value]

  try {
    await setSkillStatus(id as number | string, val)
    ElMessage.success(val ? '已启用' : '已禁用')
  } catch (e: unknown) {
    s.status = oldStatus
    list.value = [...list.value]
    const err = e as { response?: { data?: { message?: string } }; message?: string }
    ElMessage.error(err?.response?.data?.message || err?.message || '切换启用状态失败')
  }
}

async function handlePublish(row: SkillListVO) {
  if (isAlreadyPublished(row)) {
    ElMessage.info('已发布')
    return
  }
  try {
    await ElMessageBox.confirm(`确认发布 Skill「${row.name}」？`, '发布确认', {
      type: 'warning'
    })
  } catch {
    return
  }

  try {
    const s = toRecord(row)
    const id = s.id ?? s.skillId ?? s.skill_id
    await publishSkill(id as number | string)
    ElMessage.success('发布成功')
    await loadList()
  } catch (e: unknown) {
    console.error('发布失败:', e)
    const err = e as { response?: { data?: { message?: string } }; message?: string }
    ElMessage.error(err?.response?.data?.message || err?.message || '发布失败')
  }
}

async function handleDelete(row: SkillListVO) {
  try {
    await ElMessageBox.confirm(
      `确认删除 Skill「${row.name || ''}」？删除后不可恢复。`,
      '删除确认',
      {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--danger'
      }
    )
  } catch {
    return
  }

  try {
    const s = toRecord(row)
    const id = s?.id ?? s?.skillId ?? s?.skill_id
    if (id == null) {
      ElMessage.warning('缺少 Skill ID')
      return
    }

    await deleteSkill(id as number | string)
    ElMessage.success('删除成功')

    if (list.value.length === 1 && pageNum.value > 1) {
      pageNum.value -= 1
    }
    await loadList()
    await loadTags()
  } catch (e: unknown) {
    console.error('删除失败:', e)
    const err = e as { response?: { data?: { message?: string } }; message?: string }
    ElMessage.error(err?.response?.data?.message || err?.message || '删除失败')
  }
}

function isAlreadyPublished(row: SkillListVO): boolean {
  const r = toRecord(row)
  const pubVer = r.published_version ?? r.publishedVersion
  const ver = r.version

  if (pubVer == null || String(pubVer).trim() === '') return false

  // 如果当前 version 和已发布版本一致，说明已发布；如果 version 已改，则允许发布新版本
  if (ver != null && String(ver).trim() !== '') {
    return String(pubVer).trim() === String(ver).trim()
  }
  return true
}

function formatTime(t: unknown): string {
  if (t == null || t === '') return '-'
  if (Array.isArray(t)) {
    const [y, m, d, h = 0, min = 0] = t
    const pad = (n: number) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(min)}`
  }
  const s = String(t).replace('T', ' ')
  return s.length >= 16 ? s.slice(0, 16) : s
}

onMounted(async () => {
  await loadTags()
  await loadList()
})
</script>

<style scoped>
.skill-list-page {
  display: flex;
  flex-direction: column;
}

.actions {
  display: flex;
  gap: 8px;
}

.filters {
  justify-content: space-between;
  gap: 12px;
}

.search-tag-group {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.view-switch :deep(.el-radio-button__inner) {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.view-label {
  font-size: 12px;
}

.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 16px;
  min-height: 180px;
}

.table-wrapper {
  background: var(--surface-card);
  backdrop-filter: var(--glass-blur);
  -webkit-backdrop-filter: var(--glass-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
  padding: 14px;
  min-height: 200px;
}

.name-cell {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.name-text {
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sub-text {
  font-size: 12px;
  color: var(--app-muted);
  margin-top: 2px;
}

.tags-cell {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.no-tags {
  font-size: 12px;
  color: var(--text-faint);
}

.switch-col {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.switch-item {
  display: flex;
  align-items: center;
  gap: 6px;
}

.switch-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.table-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}
</style>
