import { apiRequest } from './client'

export type AgentTaskStatus = 'PENDING' | 'EXECUTING' | 'DONE' | 'FAILED'

export interface AgentTask {
  id: string
  knowledgeBaseId: string
  input: Record<string, unknown>
  status: AgentTaskStatus
  progress: number
  stage: string
  model: string
  promptVersion: string
  knowledgeBaseVersion: string
  resultFileName: string | null
  errorMessage: string | null
  retryOfTaskId: string | null
  createdAt: string
  completedAt: string | null
}

export interface AgentDownload { fileName: string; url: string; expiresAt: string }

const base = '/api/v1/agents/platform-inspection-report'

export function getReportSchema() {
  return apiRequest<Record<string, unknown>>(`${base}/schema`)
}

export function listAgentTasks() {
  return apiRequest<AgentTask[]>(`${base}/tasks`)
}

export function createAgentTask(knowledgeBaseId: string, input: Record<string, unknown>) {
  return apiRequest<AgentTask>(`${base}/tasks`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ knowledgeBaseId, input, clientRequestId: crypto.randomUUID() }),
  })
}

export function retryAgentTask(id: string) {
  return apiRequest<AgentTask>(`${base}/tasks/${id}/retry`, {
    method: 'POST', headers: { 'Idempotency-Key': crypto.randomUUID() },
  })
}

export function getAgentDownload(id: string) {
  return apiRequest<AgentDownload>(`${base}/tasks/${id}/download`)
}
