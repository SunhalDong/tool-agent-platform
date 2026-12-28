<template>
  <div class="skill-list-page">
    <div class="header">
      <h2>Skills</h2>
      <div class="actions">
        <el-button type="primary" @click="goCreate">
          <el-icon><Plus /></el-icon>
          新建 Skill
        </el-button>
        <el-button @click="goImport">
          <el-icon><Upload /></el-icon>
          导入 Skill 包
        </el-button>
      </div>
    </div>

    <div class="filters">
      <el-radio-group v-model="activeTab" @change="handleTabChange">
        <el-radio-button value="all">全部</el-radio-button>
        <el-radio-button value="public">已公开</el-radio-button>
        <el-radio-button value="private">私密</el-radio-button>
      </el-radio-group>

      <div class="search-tag-group">
        <el-input
          v-model="keyword"
          placeholder="搜索 ID 或名称，回车搜索"
          clearable
          style="width: 280px"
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
          style="width: 180px"
          @change="handleTagChange"
        >
          <el-option
            v-for="t in tagOptions"
            :key="t"
            :label="t"
            :value="t"
          />
        </el-select>
      </div>
    </div>

    <div v-loading="loading" class="card-grid">
      <SkillCard
        v-for="item in list"
        :key="item.id"
        :skill="item"
        @public-change="handlePublicChange"
        @status-change="handleStatusChange"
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
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Plus, Upload, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import SkillCard from './SkillCard.vue'
import { deleteSkill, getSkillPage, getSkillTags, publishSkill, setSkillPublic, setSkillStatus } from '@/api/skill'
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

function goEdit(skill: SkillListVO) {
  const s: any = skill
  const id = s?.id ?? s?.skillId ?? s?.skill_id
  if (id == null) {
    ElMessage.warning('缺少 Skill ID')
    return
  }
  router.push(`/skill/${id}/edit`)
}

async function handlePublicChange(skill: SkillListVO, val: boolean) {
  const s: any = skill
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
    await setSkillPublic(id, val)
    ElMessage.success(val ? '已设为公开' : '已设为不公开')
  } catch (e) {
    s.is_public = oldSnake
    s.isPublic = oldIsPublic
    list.value = [...list.value]
    console.error('切换公开状态失败:', e)
  }
}

async function handleStatusChange(skill: SkillListVO, val: boolean) {
  const s: any = skill
  const id = s?.id ?? s?.skillId ?? s?.skill_id
  if (id == null) {
    ElMessage.warning('缺少 Skill ID')
    return
  }

  const oldEnabled = s.enabled
  const oldSnake = s.status

  s.status = val ? 1 : 0
  s.enabled = val
  list.value = [...list.value]

  try {
    await setSkillStatus(id, val)
    ElMessage.success(val ? '已启用' : '已禁用')
  } catch (e) {
    s.status = oldSnake
    s.enabled = oldEnabled
    list.value = [...list.value]
    console.error('切换状态失败:', e)
  }
}

async function handlePublish(skill: SkillListVO) {
  try {
    await ElMessageBox.confirm(`确认发布 Skill「${skill.name}」？`, '发布确认', {
      type: 'warning'
    })
  } catch {
    return
  }

  try {
    const s: any = skill
    const id = s?.id ?? s?.skillId ?? s?.skill_id
    if (id == null) {
      ElMessage.warning('缺少 Skill ID')
      return
    }
    await publishSkill(id)
    ElMessage.success('发布成功')
    await loadList()
  } catch (e) {
    console.error('发布失败:', e)
  }
}

async function handleDelete(skill: SkillListVO) {
  try {
    await ElMessageBox.confirm(
      `确认删除 Skill「${skill.name || ''}」？删除后不可恢复。`,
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
    const s: any = skill
    const id = s?.id ?? s?.skillId ?? s?.skill_id
    if (id == null) {
      ElMessage.warning('缺少 Skill ID')
      return
    }

    await deleteSkill(id)
    ElMessage.success('删除成功')

    if (list.value.length === 1 && pageNum.value > 1) {
      pageNum.value -= 1
    }
    await loadList()
    await loadTags()
  } catch (e) {
    console.error('删除失败:', e)
  }
}

onMounted(async () => {
  await loadTags()
  await loadList()
})
</script>

<style scoped>
.skill-list-page { padding: 20px; max-width: 1400px; margin: 0 auto; }
.header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; }
.header h2 { margin: 0; }
.actions { display: flex; gap: 8px; }
.filters { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; gap: 16px; flex-wrap: wrap; }
.search-tag-group { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.card-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(340px, 1fr)); gap: 16px; min-height: 200px; }
.pagination { display: flex; justify-content: flex-end; margin-top: 20px; }
</style>
