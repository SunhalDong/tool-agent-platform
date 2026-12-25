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
  env: Record<string, string>
  timeoutSeconds: number
  status: number
  healthStatus: 'ok' | 'fail' | null
  lastCheckedAt: string | null
  toolsSyncedAt: string | null
  publishedVersion: string | null
  publishedAt: string | null
  tags: string[]
  toolCount: number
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
  env: Record<string, string> | null
  timeoutSeconds: number
  status: number
  tags: string[]
}

export interface McpServerQuery {
  page: number
  size: number
  keyword?: string
  tag?: string
  status?: number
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
    url: '/mcp-server/page',
    method: 'GET',
    params: query,
  })
}

export function getMcpServer(id: number) {
  return request<McpServer>({ url: `/mcp-server/${id}`, method: 'GET' })
}

export function createMcpServer(data: McpServerSave) {
  return request<number>({ url: '/mcp-server', method: 'POST', data })
}

export function updateMcpServer(id: number, data: McpServerSave) {
  return request<void>({ url: `/mcp-server/${id}`, method: 'PUT', data })
}

export function deleteMcpServer(id: number) {
  return request<void>({ url: `/mcp-server/${id}`, method: 'DELETE' })
}

export function updateMcpServerStatus(id: number, status: number) {
  return request<void>({ url: `/mcp-server/${id}/status`, method: 'PUT', params: { status } })
}

/** 发布 MCP 服务版本：返回新版本号（需先获取工具清单） */
export function publishMcpServer(id: number) {
  return request<string>({ url: `/mcp-server/${id}/publish`, method: 'POST' })
}

/** 测试连接：返回结果对象（ok=false 也不会抛错） */
export function testMcpConnection(id: number) {
  return request<TestResult>({ url: `/mcp-server/${id}/test`, method: 'POST' })
}

/** 调用 MCP 服务的 tools/list，把工具写入 tool 表并返回最新清单 */
export function syncMcpTools(id: number) {
  return request<ToolItem[]>({ url: `/mcp-server/${id}/sync-tools`, method: 'POST', timeout: 120_000 })
}

export function listMcpTools(id: number) {
  return request<ToolItem[]>({ url: `/mcp-server/${id}/tools`, method: 'GET' })
}

export function listMcpTags() {
  return request<TagItem[]>({ url: '/mcp-server/tags', method: 'GET' })
}

/** 供 Agent 编排页挂载使用：启用中的服务 + 启用中的工具 */
export function listMcpOptions() {
  return request<McpServerOption[]>({ url: '/mcp-server/options', method: 'GET' })
}
