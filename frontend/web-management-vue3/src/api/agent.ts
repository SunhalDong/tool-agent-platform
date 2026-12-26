import { del, get, post, put } from './http'

export interface TagVO {
  id: number
  name: string
}

export interface AgentListVO {
  id: number
  name: string
  description: string | null
  avatar: string | null
  tags: TagVO[]
  status: number
  editMode: string
  agentType: string
  modelName: string | null
  ownerId: number
  ownerName: string | null
  updatedBy: number | null
  updatedByName: string | null
  createdAt: string
  updatedAt: string
  publishedVersion: string | null
  publishedAt: string | null
  published: boolean
  isPublic: number
}

export interface AgentMcpBindingVO {
  id: number
  name: string
  description: string | null
  status: number
}

export interface AgentToolBindingVO {
  toolId: number
  toolCode: string
  name: string
  description: string | null
  toolType: 'MCP' | 'BUILTIN' | 'CUSTOM' | string
  mcpServerId: number | null
  status: number
  enabled: number
}

export interface AgentSkillBindingVO {
  skillId: number
  name: string
  description: string | null
  version: string
  enabled: number
  sortOrder: number
}

export interface AgentDetailVO extends AgentListVO {
  systemPrompt: string | null
  modelProvider: string | null
  temperature: number
  topP: number
  maxTokens: number
  historyRounds: number
  outputFormat: string
  openingMessage: string | null
  suggestedQuestions: string[]
  deepThinking: number
  mcpServers: AgentMcpBindingVO[]
  tools: AgentToolBindingVO[]
  skills: AgentSkillBindingVO[]
}

export interface AgentSaveRequest {
  name: string
  description: string | null
  avatar: string | null
  systemPrompt: string | null
  modelProvider: string | null
  modelName: string | null
  temperature: number
  topP: number
  maxTokens: number
  historyRounds: number
  outputFormat: string
  openingMessage: string | null
  suggestedQuestions: string[]
  deepThinking: number
  agentType: string
  editMode: string
  tagIds: number[]
  isPublic?: number
}

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
  pages?: number
}

export interface ToolOptionVO {
  id: number
  toolCode: string
  name: string
  description: string | null
  toolType: string
  mcpServerId: number | null
  inputSchema: string | null
  status: number
}

export interface McpOptionVO {
  id: number
  name: string
  description: string | null
  transportType: string
  status: number
  tools: ToolOptionVO[]
}

export interface SkillOptionVO {
  id: number
  name: string
  description: string | null
  version: string
  sourceType: string
  status: number
}

export interface ModelOptionVO {
  id: string
  name: string
}

export interface ModelProviderVO {
  code: string
  name: string
  defaultModel: string
  apiBaseUrl: string
  apiKeyEnv: string
  apiKeyConfigured: boolean
  models: ModelOptionVO[]
}

export interface AgentOptionsVO {
  mcpServers: McpOptionVO[]
  standaloneTools: ToolOptionVO[]
  skills: SkillOptionVO[]
  tags: TagVO[]
  modelProviders: ModelProviderVO[]
  defaultModelProvider: string | null
  defaultModelName: string | null
}

export interface AgentPublishVO {
  publishedVersion: string
  publishedAt: string
  status: number
}

export interface AgentRecentVO {
  id: number
  agentId: number
  name: string
  description: string | null
  avatar: string | null
  status: number
  pinned: number
  lastUsedAt: string
}

export interface AgentPageQuery {
  page: number
  size: number
  keyword?: string
  status?: number
  isPublic?: number
  tagId?: number
}

export interface SkillBindingRequest {
  skillId: number
  enabled?: number
  sortOrder?: number
}

export function getAgentPage(params: AgentPageQuery) {
  return get<PageResult<AgentListVO>>('/v5/agent/page', params as unknown as Record<string, unknown>)
}

export function getAgentDetail(id: number) {
  return get<AgentDetailVO>(`/v5/agent/${id}`)
}

export function createAgent(data: AgentSaveRequest) {
  return post<number>('/v5/agent', data)
}

export function updateAgent(id: number, data: AgentSaveRequest) {
  return put<void>(`/v5/agent/${id}`, data)
}

export function deleteAgent(id: number) {
  return del<void>(`/v5/agent/${id}`)
}

export function updateAgentVisibility(id: number, isPublic: number) {
  return put<void>(`/v5/agent/${id}/visibility`, { isPublic })
}

export function uploadAgentAvatar(file: File) {
  const formData = new FormData()
  formData.append('file', file)
  return post<string>('/v5/agent/avatar', formData)
}

export function createAgentTag(name: string) {
  return post<TagVO>('/v5/agent/tag', { name })
}

export function bindAgentMcp(id: number, mcpServerIds: number[]) {
  return put<void>(`/v5/agent/${id}/mcp`, { mcpServerIds })
}

export function bindAgentTools(id: number, toolIds: number[]) {
  return put<void>(`/v5/agent/${id}/tool`, { toolIds })
}

export function bindAgentSkills(id: number, skills: SkillBindingRequest[]) {
  return put<void>(`/v5/agent/${id}/skill`, { skills })
}

export function getAgentOptions() {
  return get<AgentOptionsVO>('/v5/agent/options')
}

export function publishAgent(id: number) {
  return post<AgentPublishVO>(`/v5/agent/${id}/publish`)
}

export function getRecentAgents() {
  return get<AgentRecentVO[]>('/v5/agent/recent')
}

export function touchRecent(data: { agentId: number; pinned?: number }) {
  return put<void>('/v5/agent/recent', data)
}

export function removeRecent(id: number) {
  return del<void>(`/v5/agent/recent/${id}`)
}
