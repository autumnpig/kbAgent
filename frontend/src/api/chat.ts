import { apiRequest } from './client'
import { parseSseStream } from './sse'

export type ChatRole = 'USER' | 'ASSISTANT'
export type ChatMessageStatus = 'PENDING' | 'RETRIEVING' | 'GENERATING' | 'COMPLETED' | 'FAILED' | 'CANCELLED'

export interface TokenUsage {
  promptTokens: number
  completionTokens: number
  totalTokens: number
}

export interface ChatTimings {
  retrievalMs: number | null
  firstTokenMs: number | null
  generationMs: number | null
  totalMs: number | null
}

export interface ChatCitation {
  sourceType: string
  documentId: string
  fileName: string
  pageNumber: number | null
  chunkId: string
  chunkIndex: number
  quote: string
  score: number
}

export interface ChatMessage {
  id: string
  role: ChatRole
  content: string
  status: ChatMessageStatus
  refused?: boolean
  model?: string | null
  usage?: TokenUsage | null
  timings?: ChatTimings | null
  metrics?: StreamMetrics | null
  citations: ChatCitation[]
  createdAt: string
}

export interface ChatSessionSummary {
  id: string
  knowledgeBaseId: string
  title: string
  createdAt: string
  updatedAt: string
}

export interface ChatSession extends ChatSessionSummary {
  messages: ChatMessage[]
}

interface SessionDetailResponse {
  session: ChatSessionSummary
  messages: ChatMessage[]
}

export interface QuestionAnswer {
  userMessage: ChatMessage
  assistantMessage: ChatMessage
  refused: boolean
}

export interface StreamEnvelope {
  type?: ChatStreamEvent['type']
  requestId?: string
  sessionId?: string
  userMessageId?: string
  assistantMessageId?: string
  sequence?: number
  timestamp?: string
  userMessage?: ChatMessage
  assistantMessage?: ChatMessage
  delta?: string
  citations?: ChatCitation[]
  status?: string
  model?: string
  refused?: boolean
  metrics?: StreamMetrics
  message?: string
  errorCode?: number | string
  errorMessage?: string
}

export interface ChatStreamEvent {
  type: 'start' | 'status' | 'delta' | 'citations' | 'done' | 'error' | 'cancelled'
  data: StreamEnvelope
}

export interface StreamMetrics {
  promptTokens: number
  completionTokens: number
  totalTokens: number
  totalDurationMs: number
  firstTokenDurationMs: number | null
  modelAttempts: number
}

export interface CancelAnswerResult {
  assistantMessageId: string
  status: ChatMessageStatus
  cancelled: boolean
}

export function listChatSessions(knowledgeBaseId: string, signal?: AbortSignal) {
  return apiRequest<ChatSessionSummary[]>(`/api/v1/knowledge-bases/${knowledgeBaseId}/sessions`, {
    signal,
  })
}

export async function createChatSession(knowledgeBaseId: string): Promise<ChatSession> {
  const session = await apiRequest<ChatSessionSummary>(`/api/v1/knowledge-bases/${knowledgeBaseId}/sessions`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({}),
  })
  return { ...session, messages: [] }
}

export async function getChatSession(sessionId: string, signal?: AbortSignal): Promise<ChatSession> {
  const detail = await apiRequest<SessionDetailResponse>(`/api/v1/sessions/${sessionId}`, { signal })
  return { ...detail.session, messages: detail.messages || [] }
}

export function askQuestion(sessionId: string, question: string, clientRequestId = crypto.randomUUID()) {
  return apiRequest<QuestionAnswer>(`/api/v1/sessions/${sessionId}/questions`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ question, clientRequestId }),
  })
}

export async function streamQuestion(
  sessionId: string,
  question: string,
  options: { signal: AbortSignal; clientRequestId?: string; onEvent: (event: ChatStreamEvent) => void },
) {
  const response = await fetch(`/api/v1/sessions/${sessionId}/questions/stream`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Accept: 'text/event-stream' },
    body: JSON.stringify({ question, clientRequestId: options.clientRequestId || crypto.randomUUID() }),
    signal: options.signal,
  })
  if (!response.ok || !response.body) {
    const body = await response.json().catch(() => null) as { message?: string } | null
    throw new Error(body?.message || `服务返回 ${response.status}`)
  }
  let lastSequence = -1
  await parseSseStream(response.body, (frame) => {
    const data = JSON.parse(frame.data) as StreamEnvelope
    const sequence = typeof data.sequence === 'number' ? data.sequence : Number(frame.id)
    if (Number.isFinite(sequence)) {
      if (sequence <= lastSequence) return
      lastSequence = sequence
    }
    options.onEvent({ type: (data.type || frame.event) as ChatStreamEvent['type'], data })
  })
}

export function cancelAnswer(assistantMessageId: string) {
  return apiRequest<CancelAnswerResult>(`/api/v1/messages/${assistantMessageId}/cancel`, { method: 'POST' })
}

export function deleteChatSession(sessionId: string) {
  return apiRequest<void>(`/api/v1/sessions/${sessionId}`, { method: 'DELETE' })
}
