import { clearAuthSession, getToken, redirectToLoginIfNeeded } from '@/utils/auth'

export interface ApiResult<T> {
  code: string
  msg: string
  content: T
}

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
  pages?: number
}

export interface ConversationVO {
  id: number
  agentId: number
  userId: number
  title: string | null
  status: number
  createdAt?: string
  updatedAt?: string
}

export interface ActiveSkillVO {
  skillId: number
  name: string
  description?: string | null
  version?: string
  enabled?: number
  sortOrder?: number
}

export interface ActiveToolVO {
  toolId: number
  toolCode?: string
  name: string
  description?: string | null
  toolType?: string
  mcpServerId?: number | null
  status?: number
  enabled?: number
}

export interface ConversationDetailVO extends ConversationVO {
  agentName?: string | null
  agentAvatar?: string | null
  openingMessage?: string | null
  suggestedQuestions?: string[]
  activeSkills?: ActiveSkillVO[]
  activeTools?: ActiveToolVO[]
}

export interface MessageVO {
  id: number | string
  conversationId: number
  sequence?: number
  role: 'system' | 'user' | 'assistant' | 'tool'
  messageType: 'TEXT' | 'TOOL_CALL' | 'TOOL_RESULT'
  content: string | null
  toolCallId?: string | null
  toolId?: number | null
  toolName?: string | null
  toolArguments?: Record<string, unknown> | null
  toolStatus?: number | null
  errorMessage?: string | null
  durationMs?: number | null
  promptTokens?: number
  completionTokens?: number
  tokenUsage?: number
  feedback?: 1 | -1 | null
  createdAt?: string
  streaming?: boolean
}

export interface ConversationCreatePayload {
  agentId: number
  title?: string
}

export interface ConversationListParams {
  page?: number
  size?: number
  agentId?: number
  status?: number
  keyword?: string
}

export interface MessageListParams {
  page?: number
  size?: number
  includeTool?: boolean
}

export interface StreamHandlers {
  onStart?: (payload: {
    conversationId?: number
    userMessageId?: number
    activeSkills?: ActiveSkillVO[]
    activeTools?: ActiveToolVO[]
  }) => void
  onTitle?: (payload: { conversationId?: number; title?: string }) => void
  onToolCall?: (payload: MessageVO) => void
  onToolResult?: (payload: MessageVO) => void
  onDelta?: (payload: { content?: string }) => void
  onDone?: (payload: {
    conversationId?: number
    messageId?: number
    content?: string
    promptTokens?: number
    completionTokens?: number
    tokenUsage?: number
  }) => void
  onStopped?: (payload: {
    conversationId?: number
    messageId?: number
    content?: string
    stopped?: boolean
  }) => void
  onError?: (payload: { conversationId?: number; message?: string }) => void
  signal?: AbortSignal
}

const API_PREFIX = '/apiaem'
const BASE_PATH = '/api/v2/conversation'

function applyAuthHeaders(headers: Headers) {
  const token = getToken()
  if (token) headers.set('Authorization', `Bearer ${token}`)
}

function handleUnauthorized(code: string) {
  if (code !== '401') return
  clearAuthSession()
  redirectToLoginIfNeeded()
}

function buildQuery(params: Record<string, unknown>): string {
  const sp = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      sp.append(key, String(value))
    }
  })
  const qs = sp.toString()
  return qs ? `?${qs}` : ''
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (options.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json;charset=UTF-8')
  }
  applyAuthHeaders(headers)

  const res = await fetch(`${API_PREFIX}${path}`, {
    ...options,
    headers,
    credentials: 'include',
  })

  if (!res.ok) {
    if (res.status === 401) {
      clearAuthSession()
      redirectToLoginIfNeeded()
    }
    throw new Error(`HTTP 请求失败（${res.status}）`)
  }

  const json = (await res.json()) as ApiResult<T>
  if (String(json.code) !== '200') {
    handleUnauthorized(String(json.code))
    throw new Error(json.code ? `[${json.code}] ${json.msg || '请求失败'}` : json.msg || '请求失败')
  }
  return json.content
}

/** 创建会话：POST /api/v2/conversation */
export function createConversation(payload: ConversationCreatePayload): Promise<ConversationVO> {
  return request<ConversationVO>(BASE_PATH, {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

/** 查询会话列表：GET /api/v2/conversation */
export function listConversations(
  params: ConversationListParams = {},
): Promise<PageResult<ConversationVO>> {
  return request<PageResult<ConversationVO>>(
    `${BASE_PATH}${buildQuery(params as Record<string, unknown>)}`,
  )
}

/** 获取会话详情：GET /api/v2/conversation/{id} */
export function getConversationDetail(id: number): Promise<ConversationDetailVO> {
  return request<ConversationDetailVO>(`${BASE_PATH}/${id}`)
}

/** 修改会话标题：PUT /api/v2/conversation/{id} */
export function updateConversationTitle(id: number, title: string): Promise<void> {
  return request<void>(`${BASE_PATH}/${id}`, {
    method: 'PUT',
    body: JSON.stringify({ title }),
  })
}

/** 删除会话：DELETE /api/v2/conversation/{id} */
export function deleteConversation(id: number): Promise<boolean> {
  return request<boolean>(`${BASE_PATH}/${id}`, {
    method: 'DELETE',
  })
}

/** 获取历史消息：GET /api/v2/conversation/{id}/message */
export function listMessages(
  id: number,
  params: MessageListParams = {},
): Promise<PageResult<MessageVO>> {
  return request<PageResult<MessageVO>>(
    `${BASE_PATH}/${id}/message${buildQuery(params as Record<string, unknown>)}`,
  )
}

/** 中止正在生成的对话：POST /api/v2/conversation/{id}/stop */
export function stopGeneration(id: number): Promise<boolean> {
  return request<boolean>(`${BASE_PATH}/${id}/stop`, {
    method: 'POST',
  })
}

/** 对消息点赞 / 点踩 / 取消：PUT /api/v2/message/{messageId}/feedback */
export function updateMessageFeedback(messageId: number, feedback: 1 | -1 | null): Promise<void> {
  return request<void>(`/api/v2/message/${messageId}/feedback`, {
    method: 'PUT',
    body: JSON.stringify({ feedback }),
  })
}

/** 发送消息并流式返回（SSE）：POST /api/v2/conversation/{id}/chat */
export async function streamChat(
  id: number,
  content: string,
  handlers: StreamHandlers = {},
): Promise<void> {
  const response = await fetch(`${API_PREFIX}${BASE_PATH}/${id}/chat`, {
    method: 'POST',
    headers: (() => {
      const headers = new Headers()
      headers.set('Content-Type', 'application/json;charset=UTF-8')
      headers.set('Accept', 'text/event-stream, application/json')
      applyAuthHeaders(headers)
      return headers
    })(),
    credentials: 'include',
    body: JSON.stringify({ content }),
    signal: handlers.signal,
  })

  const contentType = response.headers.get('content-type') || ''

  // 建立 SSE 前后端抛出的业务异常会返回 JSON（Result 结构）
  if (!response.ok || contentType.includes('application/json')) {
    const text = await response.text()
    let message = `请求失败（${response.status}）`
    try {
      const json = JSON.parse(text) as Partial<ApiResult<unknown>>
      handleUnauthorized(String(json.code ?? ''))
      if (json.msg) {
        message = json.code ? `[${json.code}] ${json.msg}` : json.msg
      }
    } catch {
      if (text) message = text
    }
    throw new Error(message)
  }

  if (!response.body) {
    throw new Error('浏览器不支持流式响应读取')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  const dispatchEvent = (rawBlock: string) => {
    const lines = rawBlock.split(/\r?\n/)
    let eventName = 'message'
    const dataLines: string[] = []

    for (const line of lines) {
      if (!line || line.startsWith(':')) continue
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trim())
      }
    }

    if (dataLines.length === 0) return
    const rawData = dataLines.join('\n')
    let payload: unknown = rawData
    try {
      payload = JSON.parse(rawData)
    } catch {
      // 保留原始文本
    }

    if (eventName === 'start') handlers.onStart?.(payload as Parameters<NonNullable<StreamHandlers['onStart']>>[0])
    else if (eventName === 'title') handlers.onTitle?.(payload as Parameters<NonNullable<StreamHandlers['onTitle']>>[0])
    else if (eventName === 'tool_call') handlers.onToolCall?.(payload as MessageVO)
    else if (eventName === 'tool_result') handlers.onToolResult?.(payload as MessageVO)
    else if (eventName === 'delta') handlers.onDelta?.(payload as Parameters<NonNullable<StreamHandlers['onDelta']>>[0])
    else if (eventName === 'done') handlers.onDone?.(payload as Parameters<NonNullable<StreamHandlers['onDone']>>[0])
    else if (eventName === 'stopped') handlers.onStopped?.(payload as Parameters<NonNullable<StreamHandlers['onStopped']>>[0])
    else if (eventName === 'error') handlers.onError?.(payload as Parameters<NonNullable<StreamHandlers['onError']>>[0])
  }

  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })

    let match = buffer.match(/\r?\n\r?\n/)
    while (match && match.index !== undefined) {
      const block = buffer.slice(0, match.index)
      buffer = buffer.slice(match.index + match[0].length)
      if (block.trim()) {
        dispatchEvent(block)
      }
      match = buffer.match(/\r?\n\r?\n/)
    }
  }

  if (buffer.trim()) {
    dispatchEvent(buffer)
  }
}
