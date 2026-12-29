<template>
  <el-card
    class="skill-card"
    :class="{ disabled: Number(skill?.status ?? 1) !== 1 }"
    shadow="hover"
  >
    <template #header>
      <div class="card-header">
        <!-- 左侧：名称 + 标签第一行，启用状态放在名称下方第二行 -->
        <div class="title-block">
          <div class="title-row">
            <span class="skill-name" :title="skill?.name">{{ skill?.name || '未命名 Skill' }}</span>
            <el-tag size="small" type="info">ID: {{ skill?.id ?? '-' }}</el-tag>
          </div>

          <div class="status-row">
            <el-tag
              size="small"
              :type="isExternal(skill) ? 'warning' : 'success'"
            >
              {{ isExternal(skill) ? '外部导入' : '内部创建' }}
            </el-tag>
            <el-tag
              size="small"
              :type="Number(skill?.status ?? 1) === 1 ? 'success' : 'danger'"
            >
              {{ Number(skill?.status ?? 1) === 1 ? '已启用' : '已禁用' }}
            </el-tag>
          </div>
        </div>

        <!-- 右侧：启用、公开开关 -->
        <div class="switch-row">
          <span>启用</span>
          <el-switch
            :model-value="Number(skill?.status ?? 1) === 1"
            @change="(val: string | number | boolean) => emit('status-change', skill, Boolean(val))"
          />

          <span class="divider">|</span>

          <span>公开</span>
          <el-switch
            :model-value="isPublic(skill)"
            @change="(val: string | number | boolean) => emit('public-change', skill, Boolean(val))"
          />
        </div>
      </div>
    </template>

    <div class="card-body">
      <p class="desc">{{ skill?.description || '暂无描述' }}</p>

      <div class="meta-row">
        <span>版本：{{ skill?.version || '-' }}</span>
      </div>

      <div class="meta-row">
        <span class="with-icon">
          <el-icon><User /></el-icon>
          拥有者：{{ ownerText(skill) }}
        </span>
        <span class="with-icon">
          <el-icon><Clock /></el-icon>
          更新：{{ formatTime(skill?.updated_at || skill?.updatedAt || skill?.created_at) }}
        </span>
      </div>

      <div class="tags-row">
        <template v-if="getTags(skill).length">
          <el-tag
            v-for="t in getTags(skill)"
            :key="t"
            size="small"
            type="info"
          >
            {{ t }}
          </el-tag>
        </template>
        <span v-else class="no-tags">暂无标签</span>
      </div>
    </div>

    <template #footer>
      <div class="card-footer">
        <span class="publish-time">{{ publishTimeText(skill) }}</span>
        <div class="footer-actions">
          <el-button link type="primary" @click="emit('edit', skill)">编辑</el-button>
          <el-button link type="primary" @click="emit('publish', skill)">发布</el-button>
          <el-button link type="danger" @click="emit('remove', skill)">删除</el-button>
        </div>
      </div>
    </template>
  </el-card>
</template>

<script setup lang="ts">
import { User, Clock } from '@element-plus/icons-vue'

defineProps<{
  skill: any
}>()

const emit = defineEmits([
  'status-change',
  'public-change',
  'edit',
  'publish',
  'mount',
  'remove',
  'delete'
])

function isExternal(s: any) {
  const type = s?.source_type ?? s?.sourceType ?? 'INTERNAL'
  return String(type).toUpperCase() === 'EXTERNAL'
}

function isPublic(s: any) {
  const v = s?.is_public ?? s?.isPublic
  return v === true || v === 1 || v === '1' || v === 'true'
}

function ownerText(s: any) {
  const id = s?.user_id ?? s?.userId
  if (id == null || id === '') return '-'
  const num = Number(id)
  return Number.isNaN(num) ? String(id) : `用户${String(num).padStart(2, '0')}`
}

function getTags(s: any): string[] {
  if (Array.isArray(s?.tags) && s.tags.length) return s.tags
  try {
    const meta = s?.metadata
    if (meta) {
      const obj = typeof meta === 'string' ? JSON.parse(meta) : meta
      if (Array.isArray(obj?.tags)) return obj.tags
    }
  } catch {
    // ignore
  }
  return []
}

function publishTimeText(s: any) {
  const t = s?.published_at ?? s?.publishedAt
  if (!t) return '发布时间：未发布'
  return `已于 ${formatTime(t)} 发布`
}

function formatTime(t: any) {
  if (t == null || t === '') return '-'
  if (Array.isArray(t)) {
    const [y, m, d, h = 0, min = 0] = t
    const pad = (n: number) => String(n).padStart(2, '0')
    return `${y}-${pad(m)}-${pad(d)} ${pad(h)}:${pad(min)}`
  }
  const str = String(t).replace('T', ' ')
  return str.length >= 16 ? str.slice(0, 16) : str
}
</script>

<style scoped>
.skill-card {
  display: flex;
  flex-direction: column;
  height: 100%;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease, opacity 0.2s ease;
}

.skill-card:hover {
  transform: translateY(-2px);
  border-color: var(--brand-border) !important;
  box-shadow: var(--shadow-md) !important;
}

.skill-card.disabled {
  opacity: 0.65;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
}

.title-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
  flex: 1;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  flex-wrap: wrap;
}

.status-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.skill-name {
  font-weight: 600;
  font-size: 15px;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 180px;
}

.switch-row {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: var(--text-secondary);
  white-space: nowrap;
  flex-shrink: 0;
}

.divider {
  color: var(--border-strong);
  margin: 0 2px;
}

.card-body {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.desc {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
  min-height: 40px;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.meta-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 10px;
  border-radius: 9px;
  background: var(--surface-subtle);
  border: 1px solid #edf1f7;
  font-size: 12px;
  color: var(--app-muted);
  gap: 8px;
  flex-wrap: wrap;
}

.with-icon {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.tags-row {
  display: flex;
  gap: 5px;
  flex-wrap: wrap;
  min-height: 24px;
}

.no-tags {
  font-size: 12px;
  color: var(--text-faint);
}

.card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.publish-time {
  font-size: 12px;
  color: var(--text-faint);
}

.footer-actions {
  display: flex;
  gap: 6px;
}
</style>
