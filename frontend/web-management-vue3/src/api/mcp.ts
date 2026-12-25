import { request } from './http'

export type TransportType = 'STDIO' | 'STREAMABLE_HTTP' | 'SSE'

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
  pages: number
}

export interface McpServer {
  id: number
  userId: number
  name: string
  description: string | null
  transportType: TransportType
  url: string | null
  command: string | null
  args: string[]
  cwd: string | null
  env: Record<string, string>
  timeoutSeconds: number
  status: number
  /** 公开/私密：0 私密（仅自己可见），1 公开（所有用户可见） */
  isPublic: number
  healthStatus: 'ok' | 'fail' | null
  lastCheckedAt: string | null
  toolsSyncedAt: string | null
  publishedVersion: string | null
  publishedAt: string | null
  tags: string[]
  toolCount: number
  /** 拥有者名称（sys_user.nickname/username） */
  ownerName: string | null
  /** 外部应用关联数：挂载了该 MCP 服务的 Agent 数量 */
  agentCount: number
  createdAt: string
  updatedAt: string
}

export interface McpServerSave {
  name: string
  description: string | null
  transportType: TransportType
  url: string | null
  command: string | null
  args: string[] | null
  cwd: string | null
  env: Record<string, string> | null
  timeoutSeconds: number
  status: number
  isPublic: number
  tags: string[]
}

export interface McpServerQuery {
  page: number
  size: number
  keyword?: string
  tag?: string
  status?: number
  /** 连接状态筛选：ok=可用，fail=异常，none=待检测 */
  health?: 'ok' | 'fail' | 'none'
}

export interface ToolItem {
  id: number
  toolCode: string
  name: string
  description: string | null
  toolType: string
  mcpServerId: number
  inputSchema: unknown
  usageCount: number
  status: number
  createdAt: string
  updatedAt: string
}

export interface TagItem {
  id: number
  name: string
}

export interface TestResult {
  ok: boolean
  message: string
  toolCount?: number
  latencyMs: number
  checkedAt: string
}

export interface McpServerOption {
  id: number
  name: string
  description: string | null
  transportType: TransportType
  tags: string[]
  tools: ToolItem[]
}

/** 分页查询 MCP 服务（关键字 / 标签 / 状态） */
export function pageMcpServers(query: McpServerQuery) {
  return request<PageResult<McpServer>>({
    url: '/api/v4/mcp-server/page',
    method: 'GET',
    params: query,
  })
}

export function getMcpServer(id: number) {
  return request<McpServer>({ url: `/api/v4/mcp-server/${id}`, method: 'GET' })
}

export function createMcpServer(data: McpServerSave) {
  return request<number>({ url: '/api/v4/mcp-server', method: 'POST', data })
}

export function updateMcpServer(id: number, data: McpServerSave) {
  return request<void>({ url: `/api/v4/mcp-server/${id}`, method: 'PUT', data })
}

export function deleteMcpServer(id: number) {
  return request<void>({ url: `/api/v4/mcp-server/${id}`, method: 'DELETE' })
}

export function updateMcpServerStatus(id: number, status: number) {
  return request<void>({ url: `/api/v4/mcp-server/${id}/status`, method: 'PUT', params: { status } })
}

/** 公开 / 私密切换：0 私密，1 公开 */
export function updateMcpServerPublic(id: number, isPublic: number) {
  return request<void>({ url: `/api/v4/mcp-server/${id}/public`, method: 'PUT', params: { isPublic } })
}

/** 发布 MCP 服务版本：返回新版本号（需先获取工具清单） */
export function publishMcpServer(id: number) {
  return request<string>({ url: `/api/v4/mcp-server/${id}/publish`, method: 'POST' })
}

/** 测试连接：成功返回结果对象；失败抛错（业务码 1006，错误信息为 msg） */
export function testMcpConnection(id: number) {
  return request<TestResult>({ url: `/api/v4/mcp-server/${id}/test`, method: 'POST' })
}

/** 获取并同步工具清单（规范接口：GET /{id}/tool/sync）：调用 tools/list，写入 tool 表并返回最新清单 */
export function syncMcpTools(id: number) {
  return request<ToolItem[]>({ url: `/api/v4/mcp-server/${id}/tool/sync`, method: 'GET', timeout: 120_000 })
}

export function listMcpTools(id: number) {
  return request<ToolItem[]>({ url: `/api/v4/mcp-server/${id}/tool`, method: 'GET' })
}

export function listMcpTags() {
  return request<TagItem[]>({ url: '/api/v4/mcp-server/tag', method: 'GET' })
}

/** 供 Agent 编排页挂载使用：启用中的服务 + 启用中的工具 */
export function listMcpOptions() {
  return request<McpServerOption[]>({ url: '/api/v4/mcp-server/option', method: 'GET' })
}
