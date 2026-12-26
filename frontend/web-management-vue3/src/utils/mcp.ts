import type { TransportType } from '@/api/mcp'

/**
 * MCP 模块公共常量（与后端枚举保持一致），避免状态值/数字裸写在页面各处：
 *  - 后端：enums/Visibility、McpServerStatus、EnableStatus、HealthStatus、TransportType
 */
export const VISIBILITY = {
  PRIVATE: 0,
  PUBLIC: 1,
} as const

/** mcp_server.status：0 禁用，1 启用，2 已归档 */
export const SERVER_STATUS = {
  DISABLED: 0,
  ENABLED: 1,
  ARCHIVED: 2,
} as const

/** tool.status 等启停状态：0 禁用，1 启用 */
export const ENABLE_STATUS = {
  DISABLED: 0,
  ENABLED: 1,
} as const

/** 连接健康状态 */
export const HEALTH = {
  OK: 'ok',
  FAIL: 'fail',
} as const

/** 状态筛选：额外支持 none = 待检测（health_status 为空） */
export const HEALTH_FILTER = {
  ...HEALTH,
  NONE: 'none',
} as const

export type HealthFilter = '' | 'ok' | 'fail' | 'none'

/** 传输方式（与后端 TransportType 枚举一致） */
export const TRANSPORT = {
  STDIO: 'STDIO',
  STREAMABLE_HTTP: 'STREAMABLE_HTTP',
  SSE: 'SSE',
} as const

/** JSON 配置里的 type 写法 */
export const CONFIG_TYPE = {
  SSE: 'sse',
  STREAMABLE_HTTP: 'streamableHttp',
} as const

export function errMsg(e: unknown): string {
  return e instanceof Error ? e.message : String(e)
}

export function formatTime(value: string | null | undefined): string {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 19)
}

export function nowLocalString(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

export function transportLabel(type: TransportType): string {
  if (type === TRANSPORT.STREAMABLE_HTTP) return 'Streamable HTTP'
  if (type === TRANSPORT.SSE) return 'SSE'
  return 'STDIO'
}

/** PRD 状态：可用 / 异常 / 待检测（处理中由页面按 loading 状态叠加） */
export function healthMeta(health: string | null): {
  label: string
  type: 'success' | 'danger' | 'info'
} {
  if (health === HEALTH.OK) return { label: '可用', type: 'success' }
  if (health === HEALTH.FAIL) return { label: '异常', type: 'danger' }
  return { label: '待检测', type: 'info' }
}
