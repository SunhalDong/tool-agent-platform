<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { Check, Moon, Sunny } from '@element-plus/icons-vue'
import {
  THEME_PRESETS,
  applyTheme,
  currentTheme,
  getThemePreset,
  type ThemeId,
} from '@/utils/theme'

const props = withDefaults(
  defineProps<{
    compact?: boolean
    placement?: 'bottom-right' | 'top-left'
  }>(),
  { compact: false, placement: 'bottom-right' },
)

const open = ref(false)
const rootRef = ref<HTMLElement | null>(null)

const activePreset = computed(() => getThemePreset(currentTheme.value))

function toggle() {
  open.value = !open.value
}

function selectTheme(id: ThemeId) {
  applyTheme(id)
  open.value = false
}

function handleDocumentPointerDown(e: PointerEvent) {
  if (!open.value) return
  const target = e.target as Node | null
  if (rootRef.value && target && !rootRef.value.contains(target)) {
    open.value = false
  }
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && open.value) {
    open.value = false
  }
}

onMounted(() => {
  document.addEventListener('pointerdown', handleDocumentPointerDown)
  document.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', handleDocumentPointerDown)
  document.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div ref="rootRef" class="theme-switcher">
    <button
      type="button"
      class="theme-trigger"
      :class="{ open, compact: props.compact }"
      :aria-expanded="open"
      aria-haspopup="menu"
      aria-label="切换主题配色"
      @click="toggle"
    >
      <span
        class="swatch-dot"
        :style="{
          background: `linear-gradient(135deg, ${activePreset.swatch[0]}, ${activePreset.swatch[1]})`,
        }"
      />
      <span v-if="!props.compact" class="trigger-label">{{ activePreset.name }}</span>
      <el-icon class="trigger-mode-icon">
        <Moon v-if="activePreset.isDark" />
        <Sunny v-else />
      </el-icon>
    </button>

    <div
      class="theme-popover"
      :class="[props.placement, { open }]"
      role="menu"
      aria-label="选择主题颜色"
      :aria-hidden="!open"
    >
      <div class="popover-head">
        <span class="popover-title">主题配色</span>
        <span class="popover-count">{{ THEME_PRESETS.length }} 套</span>
      </div>

      <div class="theme-list">
        <button
          v-for="preset in THEME_PRESETS"
          :key="preset.id"
          type="button"
          role="menuitemradio"
          :aria-checked="preset.id === currentTheme"
          :tabindex="open ? 0 : -1"
          class="theme-option"
          :class="{ active: preset.id === currentTheme }"
          @click="selectTheme(preset.id)"
        >
          <span
            class="option-swatch"
            :style="{
              background: `linear-gradient(135deg, ${preset.swatch[0]} 0%, ${preset.swatch[1]} 100%)`,
            }"
          />
          <span class="option-meta">
            <span class="option-name">
              {{ preset.name }}
              <span v-if="preset.badge" class="dark-badge">{{ preset.badge }}</span>
            </span>
            <span class="option-tagline">{{ preset.tagline }}</span>
          </span>
          <span class="option-check" :class="{ visible: preset.id === currentTheme }">
            <el-icon><Check /></el-icon>
          </span>
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.theme-switcher {
  position: relative;
  display: inline-flex;
  align-items: center;
}

.theme-trigger {
  height: 34px;
  padding: 0 11px 0 9px;
  border-radius: 999px;
  border: 1px solid var(--glass-border);
  background: var(--surface-card);
  backdrop-filter: blur(18px) saturate(175%);
  -webkit-backdrop-filter: blur(18px) saturate(175%);
  box-shadow: 0 2px 10px rgba(var(--brand-rgb), 0.08);
  color: var(--text-body);
  font-size: 12.5px;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  cursor: pointer;
  white-space: nowrap;
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease,
    color var(--duration-fast) ease,
    box-shadow var(--duration-ui) var(--ease-out);
}

.theme-trigger.compact {
  padding: 0 10px;
}

@media (hover: hover) and (pointer: fine) {
  .theme-trigger:hover {
    background: var(--surface-card-strong);
    border-color: var(--brand-border);
    color: var(--text-primary);
  }
}

.theme-trigger:active {
  transform: scale(0.97);
}

.theme-trigger.open {
  background: var(--surface-card-strong);
  border-color: var(--brand-border);
  color: var(--brand);
  box-shadow: 0 0 0 3px rgba(var(--brand-rgb), 0.14);
}

.swatch-dot {
  width: 14px;
  height: 14px;
  flex-shrink: 0;
  border-radius: 50%;
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.5),
    0 1px 4px rgba(0, 0, 0, 0.16);
}

.trigger-label {
  letter-spacing: -0.01em;
}

.trigger-mode-icon {
  font-size: 13px;
  color: var(--app-muted);
}

/* 遵循 Emil Popover 规范：锚定在触发按钮处，scale(0.95) + visibility 隔离关闭态焦点 */
.theme-popover {
  position: absolute;
  width: 248px;
  padding: 10px;
  border-radius: var(--radius-lg);
  background: var(--surface-dialog);
  backdrop-filter: blur(24px) saturate(185%);
  -webkit-backdrop-filter: blur(24px) saturate(185%);
  border: 1px solid var(--glass-border);
  box-shadow: var(--shadow-md);
  z-index: 80;

  opacity: 0;
  visibility: hidden;
  pointer-events: none;
  transition:
    opacity 150ms var(--ease-out),
    transform 150ms var(--ease-out),
    visibility 150ms;
}

.theme-popover.bottom-right {
  top: calc(100% + 8px);
  right: 0;
  transform-origin: top right;
  transform: scale(0.95) translateY(-4px);
}

.theme-popover.top-left {
  bottom: calc(100% + 8px);
  left: 0;
  transform-origin: bottom left;
  transform: scale(0.95) translateY(4px);
}

.theme-popover.open {
  opacity: 1;
  transform: scale(1) translateY(0);
  visibility: visible;
  pointer-events: auto;
  transition:
    opacity 190ms var(--ease-out),
    transform 190ms var(--ease-out),
    visibility 0ms;
}

.popover-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2px 6px 8px;
  margin-bottom: 6px;
  border-bottom: 1px solid var(--divider-soft);
}

.popover-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  letter-spacing: 0.01em;
}

.popover-count {
  font-size: 11px;
  color: var(--app-muted);
  font-variant-numeric: tabular-nums;
}

.theme-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.theme-option {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 9px;
  border-radius: 11px;
  border: 1px solid transparent;
  background: transparent;
  color: var(--text-primary);
  text-align: left;
  cursor: pointer;
  transition:
    transform var(--duration-press) var(--ease-out),
    background-color var(--duration-fast) ease,
    border-color var(--duration-fast) ease;
}

@media (hover: hover) and (pointer: fine) {
  .theme-option:hover {
    background: var(--surface-subtle);
  }
}

.theme-option:active {
  transform: scale(0.98);
}

.theme-option.active {
  background: var(--brand-soft);
  border-color: var(--brand-border);
}

.option-swatch {
  width: 24px;
  height: 24px;
  flex-shrink: 0;
  border-radius: var(--radius-sm);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.35),
    0 2px 6px rgba(0, 0, 0, 0.14);
}

.option-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.option-name {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.3;
}

.dark-badge {
  font-size: 10px;
  font-weight: 600;
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--brand-soft);
  color: var(--brand);
}

.option-tagline {
  font-size: 11.5px;
  color: var(--app-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.option-check {
  width: 18px;
  height: 18px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--brand);
  font-size: 14px;
  opacity: 0;
  transform: scale(0.85);
  transition:
    opacity var(--duration-fast) var(--ease-out),
    transform var(--duration-fast) var(--ease-out);
}

.option-check.visible {
  opacity: 1;
  transform: scale(1);
}

@media (prefers-reduced-motion: reduce) {
  .theme-trigger:active,
  .theme-option:active {
    transform: none;
  }

  .theme-popover,
  .theme-popover.open {
    transform: none;
  }

  .option-check,
  .option-check.visible {
    transform: none;
  }
}
</style>
