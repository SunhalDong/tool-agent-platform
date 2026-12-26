export const AGENT_STATUS = {
  DRAFT: 0,
  PUBLISHED: 1,
  OFFLINE: 2,
} as const

export const FLAG = {
  OFF: 0,
  ON: 1,
} as const

export const TOOL_TYPE = {
  MCP: 'MCP',
  BUILTIN: 'BUILTIN',
  CUSTOM: 'CUSTOM',
} as const

export const OUTPUT_FORMAT = {
  TEXT: 'text',
  MARKDOWN: 'markdown',
  JSON: 'json',
} as const

export const AGENT_TYPE = {
  CHAT: 'CHAT',
} as const

export const EDIT_MODE = {
  SINGLE: 'SINGLE',
} as const

export const AGENT_STATUS_META: Record<number, { label: string; type: 'info' | 'success' | 'danger' }> = {
  [AGENT_STATUS.DRAFT]: { label: '草稿', type: 'info' },
  [AGENT_STATUS.PUBLISHED]: { label: '已发布', type: 'success' },
  [AGENT_STATUS.OFFLINE]: { label: '已下线', type: 'danger' },
}

export function agentStatusLabel(status: number) {
  return AGENT_STATUS_META[status]?.label ?? '未知'
}

export function agentStatusTagType(status: number): 'info' | 'success' | 'danger' {
  return AGENT_STATUS_META[status]?.type ?? 'info'
}

export function agentTypeLabel(type?: string | null) {
  return type === AGENT_TYPE.CHAT ? '对话Agent' : type || '对话Agent'
}

export function editModeLabel(mode?: string | null) {
  return mode === EDIT_MODE.SINGLE ? '单人编辑' : mode || '单人编辑'
}

export function publicLabel(isPublic?: number | null) {
  return isPublic === FLAG.ON ? '公开' : '私密'
}
