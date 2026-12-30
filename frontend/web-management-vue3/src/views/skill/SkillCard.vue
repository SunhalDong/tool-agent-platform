<template>
  <article
    class="panel skill-card"
    :class="{ disabled: Number(skill?.status ?? 1) !== 1 }"
  >
    <div class="card-header">
      <div class="title-block">
        <div class="title-row">
          <span
            class="status-dot"
            :class="Number(skill?.status ?? 1) === 1 ? 'online' : 'draft'"
            :title="Number(skill?.status ?? 1) === 1 ? '已启用' : '已禁用'"
          />
          <span class="skill-name" :title="skill?.name">{{ skill?.name || '未命名 Skill' }}</span>
          <el-tag size="small" type="info" effect="plain" round>v{{ skill?.version || '1.0' }}</el-tag>
        </div>

        <div class="status-row">
          <el-tag
            size="small"
            :type="isExternal(skill) ? 'warning' : 'success'"
            effect="light"
            round
          >
            {{ isExternal(skill) ? '外部导入' : '内部创建' }}
          </el-tag>
          <el-tag size="small" type="info" effect="plain" round>
            ID #{{ skill?.id ?? '-' }}
          </el-tag>
        </div>
      </div>

      <div class="switch-row">
        <label class="switch-pair">
          <span>启用</span>
          <el-switch
            size="small"
            :model-value="Number(skill?.status ?? 1) === 1"
            @change="(val: string | number | boolean) => emit('status-change', skill, Boolean(val))"
          />
        </label>
        <label class="switch-pair">
          <span>公开</span>
          <el-switch
            size="small"
            :model-value="isPublic(skill)"
            @change="(val: string | number | boolean) => emit('public-change', skill, Boolean(val))"
          />
        </label>
      </div>
    </div>

    <p class="desc">{{ skill?.description || '暂无描述，点击编辑补充任务规则说明。' }}</p>

    <div class="tags-row">
      <template v-if="getTags(skill).length">
        <el-tag
          v-for="t in getTags(skill)"
          :key="t"
          size="small"
          type="info"
          effect="plain"
          round
        >
          {{ t }}
        </el-tag>
      </template>
      <span v-else class="no-tags">暂无标签</span>
    </div>

    <div class="meta-grid">
      <span class="with-icon">
        <el-icon><User /></el-icon>
        {{ ownerText(skill) }}
      </span>
      <span class="with-icon tabular-nums">
        <el-icon><Clock /></el-icon>
        {{ formatTime(skill?.updated_at || skill?.updatedAt || skill?.created_at) }}
      </span>
    </div>

    <div class="card-footer">
      <span class="publish-time tabular-nums">{{ publishTimeText(skill) }}</span>
      <div class="footer-actions">
        <el-button size="small" @click="emit('edit', skill)">编辑</el-button>
        <el-button size="small" type="primary" plain @click="emit('publish', skill)">发布</el-button>
        <el-button link type="danger" size="small" @click="emit('remove', skill)">删除</el-button>
      </div>
    </div>
  </article>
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
  if (!t) return '未发布'
  return `发布于 ${formatTime(t)}`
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
  gap: 12px;
  padding: 18px 20px 15px;
  animation: skill-card-enter 260ms var(--ease-out) both;
  transition:
    transform 180ms var(--ease-out),
    box-shadow 180ms var(--ease-out),
    border-color var(--duration-fast) ease;
}

.skill-card:nth-child(2) { animation-delay: 40ms; }
.skill-card:nth-child(3) { animation-delay: 75ms; }
.skill-card:nth-child(4) { animation-delay: 105ms; }
.skill-card:nth-child(n + 5) { animation-delay: 130ms; }

@keyframes skill-card-enter {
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
  .skill-card:hover {
    transform: translateY(-2px);
    border-color: var(--brand-border);
    box-shadow: var(--shadow-md);
  }
}

.skill-card.disabled {
  opacity: 0.68;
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
  gap: 7px;
  min-width: 0;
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
}

.switch-row {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 5px;
  font-size: 12px;
  color: var(--text-secondary);
  flex-shrink: 0;
}

.switch-pair {
  display: inline-flex;
  align-items: center;
  gap: 6px;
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

.meta-grid {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 11px;
  border-radius: 10px;
  background: var(--surface-subtle);
  border: 1px solid var(--divider-soft);
  font-size: 12px;
  color: var(--app-muted);
  gap: 8px;
  flex-wrap: wrap;
}

.with-icon {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.card-footer {
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--divider-soft);
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.publish-time {
  font-size: 12px;
  color: var(--text-faint);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.footer-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

@media (prefers-reduced-motion: reduce) {
  .skill-card {
    animation: none;
  }

  .skill-card:hover {
    transform: none;
  }
}
</style>
