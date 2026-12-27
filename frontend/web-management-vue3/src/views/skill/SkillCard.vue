<template>
  <el-card class="skill-card" shadow="hover">
    <template #header>
      <div class="card-header">
        <div class="title-row">
          <span class="skill-name" :title="skill.name">{{ skill.name }}</span>
          <el-tag size="small" type="info">ID: {{ skillId ?? '-' }}</el-tag>
          <el-tag size="small" :type="isExternal ? 'warning' : 'success'">
            {{ isExternal ? '外部导入' : '内部创建' }}
          </el-tag>
        </div>
        <div class="switch-row">
          <span>公开</span>
          <el-switch
            :model-value="isPublicBool"
            @change="handleSwitchChange"
          />
        </div>
      </div>
    </template>

    <div class="card-body">
      <p class="desc">{{ skill.description || '暂无描述' }}</p>

      <div class="meta-row">
        <span>版本：{{ skill.version || '-' }}</span>
        <span>发布：{{ publishedVersion || '未发布' }}</span>
      </div>
      <div class="meta-row">
        <span>拥有者：{{ ownerId ? `用户#${ownerId}` : '-' }}</span>
        <span>更新：{{ formatTime(updatedAt) }}</span>
      </div>

      <div class="tags-row">
        <template v-if="tags.length">
          <el-tag v-for="t in tags" :key="t" size="small" type="info">{{ t }}</el-tag>
        </template>
        <span v-else class="no-tags">暂无标签</span>
      </div>
    </div>

    <template #footer>
      <div class="card-footer">
        <span class="publish-time">发布时间：{{ formatTime(publishedAt) }}</span>
        <div class="footer-actions">
          <el-button link type="primary" @click="handleEdit">编辑</el-button>
          <el-button link type="primary" @click="handlePublish">发布</el-button>
          <el-button link type="danger" @click="handleRemove">删除</el-button>
        </div>
      </div>
    </template>
  </el-card>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { SkillListVO } from '@/types/skill'

const props = defineProps<{ skill: SkillListVO }>()
const emit = defineEmits<{
  (e: 'public-change', skill: SkillListVO, val: boolean): void
  (e: 'edit', skill: SkillListVO): void
  (e: 'publish', skill: SkillListVO): void
  (e: 'remove', skill: SkillListVO): void
}>()

const s = computed<any>(() => props.skill as any)

const skillId = computed(() => s.value.id ?? s.value.skillId ?? s.value.skill_id)
const ownerId = computed(() => s.value.user_id ?? s.value.userId)
const updatedAt = computed(() => s.value.updated_at ?? s.value.updatedAt)
const publishedAt = computed(() => s.value.published_at ?? s.value.publishedAt)
const publishedVersion = computed(() => s.value.published_version ?? s.value.publishedVersion)

const isExternal = computed(() => {
  const type = s.value.source_type ?? s.value.sourceType ?? 'INTERNAL'
  return type === 'EXTERNAL'
})

const isPublicBool = computed(() => {
  const v = s.value.isPublic ?? s.value.is_public
  return v === true || v === 1 || v === '1'
})

const tags = computed<string[]>(() => {
  if (Array.isArray(s.value.tags) && s.value.tags.length) return s.value.tags
  try {
    const meta = s.value.metadata
    if (meta) {
      const obj = typeof meta === 'string' ? JSON.parse(meta) : meta
      if (Array.isArray(obj?.tags)) return obj.tags
    }
  } catch { /* ignore */ }
  return []
})

function handleSwitchChange(val: string | number | boolean) {
  emit('public-change', props.skill, Boolean(val))
}

function handleEdit() {
  emit('edit', props.skill)
}

function handlePublish() {
  emit('publish', props.skill)
}

function handleRemove() {
  emit('remove', props.skill)
}

function formatTime(t?: string | null) {
  if (!t) return '-'
  return String(t).replace('T', ' ').slice(0, 16)
}
</script>

<style scoped>
.skill-card { display: flex; flex-direction: column; height: 100%; }
.card-header { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.title-row { display: flex; align-items: center; gap: 6px; min-width: 0; flex-wrap: wrap; }
.skill-name { font-weight: 600; font-size: 15px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 160px; }
.switch-row { display: flex; align-items: center; gap: 4px; font-size: 12px; color: #666; white-space: nowrap; }
.card-body { display: flex; flex-direction: column; gap: 8px; }
.desc { margin: 0; font-size: 13px; color: #555; min-height: 40px; line-height: 1.5; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.meta-row { display: flex; justify-content: space-between; font-size: 12px; color: #888; gap: 8px; }
.tags-row { display: flex; gap: 4px; flex-wrap: wrap; min-height: 22px; }
.no-tags { font-size: 12px; color: #bbb; }
.card-footer { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
.publish-time { font-size: 12px; color: #999; }
.footer-actions { display: flex; gap: 8px; }
</style>
