import { apiRequest } from './client'

export type ChatRole = 'USER' | 'ASSISTANT'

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
  refused?: boolean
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
