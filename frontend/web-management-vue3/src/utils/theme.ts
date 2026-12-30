import { ref } from 'vue'

export type ThemeId = 'jade' | 'amber' | 'ocean' | 'rose' | 'obsidian'

export interface ThemePreset {
  id: ThemeId
  name: string
  tagline: string
  isDark: boolean
  swatch: [string, string]
  /** 供登录页 Canvas 粒子网络动态读取的 RGB 色板 */
  canvasPalette: string[]
  canvasLinkRgb: string
}

export const THEME_PRESETS: ThemePreset[] = [
  {
    id: 'jade',
    name: '翡翠青玉',
    tagline: '冰青磨砂 · 冷静科研感',
    isDark: false,
    swatch: ['#0d9488', '#2dd4bf'],
    canvasPalette: ['13, 148, 136', '20, 184, 166', '6, 182, 212', '16, 185, 129', '245, 158, 11'],
    canvasLinkRgb: '13, 148, 136',
  },
  {
    id: 'amber',
    name: '暖陶琥珀',
    tagline: '象牙暖金 · 温润人文风',
    isDark: false,
    swatch: ['#d96b27', '#f59e0b'],
    canvasPalette: ['217, 107, 39', '245, 158, 11', '234, 88, 12', '251, 146, 60', '244, 114, 182'],
    canvasLinkRgb: '217, 107, 39',
  },
  {
    id: 'ocean',
    name: '晴空海洋',
    tagline: '苹果冰蓝 · 经典通透感',
    isDark: false,
    swatch: ['#2563eb', '#38bdf8'],
    canvasPalette: ['37, 99, 235', '59, 130, 246', '56, 189, 248', '99, 102, 241', '244, 114, 182'],
    canvasLinkRgb: '37, 99, 235',
  },
  {
    id: 'rose',
    name: '玫瑰流光',
    tagline: '珠光绯红 · 灵动高级感',
    isDark: false,
    swatch: ['#e11d48', '#fb7185'],
    canvasPalette: ['225, 29, 72', '244, 63, 94', '251, 113, 133', '245, 158, 11', '192, 132, 252'],
    canvasLinkRgb: '225, 29, 72',
  },
  {
    id: 'obsidian',
    name: '曜石暗夜',
    tagline: '深邃极客 · 暗黑玻璃风',
    isDark: true,
    swatch: ['#0f172a', '#2dd4bf'],
    canvasPalette: ['45, 212, 191', '56, 189, 248', '52, 211, 153', '129, 140, 248', '251, 191, 36'],
    canvasLinkRgb: '45, 212, 191',
  },
]

const STORAGE_KEY = 'appTheme'
const VALID_IDS = new Set<ThemeId>(THEME_PRESETS.map((t) => t.id))

function readSavedTheme(): ThemeId {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY) as ThemeId | null
    if (raw && VALID_IDS.has(raw)) return raw
  } catch {
    // 忽略隐私模式存储异常
  }
  return 'jade'
}

export const currentTheme = ref<ThemeId>(readSavedTheme())

export function getThemePreset(id: ThemeId = currentTheme.value): ThemePreset {
  return THEME_PRESETS.find((t) => t.id === id) ?? THEME_PRESETS[0]!
}

export function applyTheme(id: ThemeId) {
  const safeId: ThemeId = VALID_IDS.has(id) ? id : 'jade'
  currentTheme.value = safeId
  const preset = getThemePreset(safeId)
  const root = document.documentElement
  root.setAttribute('data-theme', safeId)
  root.classList.toggle('dark', preset.isDark)
  try {
    window.localStorage.setItem(STORAGE_KEY, safeId)
  } catch {
    // 忽略存储异常
  }
}

export function initTheme() {
  applyTheme(readSavedTheme())
}
