import { ref } from 'vue'

export type ThemeId = 'workbuddy' | 'ocean' | 'obsidian' | 'ink' | 'claude'

export interface ThemePreset {
  id: ThemeId
  name: string
  tagline: string
  isDark: boolean
  /** 特色标签（如 清淡 / 暗夜 / 雅致 / Claude） */
  badge?: string
  swatch: [string, string]
  /** 供登录页 Canvas 粒子网络动态读取的 RGB 色板 */
  canvasPalette: string[]
  canvasLinkRgb: string
}

export const THEME_PRESETS: ThemePreset[] = [
  {
    id: 'workbuddy',
    name: '轻盈雾白',
    tagline: '清淡极简 · WorkBuddy 工作台风',
    isDark: false,
    badge: '清淡',
    swatch: ['#f2f4f7', '#4f6ef7'],
    canvasPalette: ['79, 110, 247', '129, 140, 248', '100, 116, 139', '56, 189, 248', '148, 163, 184'],
    canvasLinkRgb: '148, 163, 184',
  },
  {
    id: 'ocean',
    name: '晴空海洋',
    tagline: '苹果冰蓝 · 经典磨砂通透感',
    isDark: false,
    swatch: ['#2563eb', '#38bdf8'],
    canvasPalette: ['37, 99, 235', '59, 130, 246', '56, 189, 248', '99, 102, 241', '14, 165, 233'],
    canvasLinkRgb: '37, 99, 235',
  },
  {
    id: 'obsidian',
    name: '曜石暗夜',
    tagline: '深邃极客 · 暗黑玻璃风',
    isDark: true,
    badge: '暗夜',
    swatch: ['#0f172a', '#2dd4bf'],
    canvasPalette: ['45, 212, 191', '56, 189, 248', '52, 211, 153', '129, 140, 248', '251, 191, 36'],
    canvasLinkRgb: '45, 212, 191',
  },
  {
    id: 'ink',
    name: '宣纸墨韵',
    tagline: '衬线书卷 · 纸感朱砂印',
    isDark: false,
    badge: '雅致',
    swatch: ['#1c1917', '#b93a2b'],
    canvasPalette: ['28, 25, 23', '87, 83, 78', '185, 58, 43', '63, 98, 84', '161, 136, 102'],
    canvasLinkRgb: '68, 64, 60',
  },
  {
    id: 'claude',
    name: '克劳德暖笺',
    tagline: '人文阅读 · 暖白衬线对话',
    isDark: false,
    badge: 'Claude',
    swatch: ['#f0eee6', '#c96442'],
    canvasPalette: ['201, 100, 66', '168, 138, 112', '122, 114, 104', '217, 119, 87', '92, 87, 82'],
    canvasLinkRgb: '168, 138, 112',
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
  return 'workbuddy'
}

export const currentTheme = ref<ThemeId>(readSavedTheme())

export function getThemePreset(id: ThemeId = currentTheme.value): ThemePreset {
  return THEME_PRESETS.find((t) => t.id === id) ?? THEME_PRESETS[0]!
}

export function applyTheme(id: ThemeId) {
  const safeId: ThemeId = VALID_IDS.has(id) ? id : 'workbuddy'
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
