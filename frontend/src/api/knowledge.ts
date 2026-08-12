import { apiRequest } from './client'

export interface KnowledgeBase {
  id: string
  name: string
  description: string | null
  createdAt: string
  updatedAt: string
}

export type DocumentStatus =
  | 'PENDING'
  | 'PROCESSING'
  | 'COMPLETED'
  | 'FAILED'
  | 'DELETING'
  | 'DELETE_FAILED'

export interface KnowledgeDocument {
  id: string
  knowledgeBaseId: string
  fileName: string
  contentType: string
  fileSize: number
  status: DocumentStatus
  processingVersion: number
  progress: number
  chunkCount: number
  errorMessage: string | null
  createdAt: string
  updatedAt: string
}

export function listKnowledgeBases(signal?: AbortSignal) {
  return apiRequest<KnowledgeBase[]>('/api/v1/knowledge-bases', { signal })
}

export function createKnowledgeBase(name: string, description: string) {
  return apiRequest<KnowledgeBase>('/api/v1/knowledge-bases', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, description }),
  })
}

export function deleteKnowledgeBase(id: string) {
  return apiRequest<void>(`/api/v1/knowledge-bases/${id}`, { method: 'DELETE' })
}

export function listDocuments(knowledgeBaseId: string, signal?: AbortSignal) {
  return apiRequest<KnowledgeDocument[]>(`/api/v1/knowledge-bases/${knowledgeBaseId}/documents`, {
    signal,
  })
}

export function uploadDocument(knowledgeBaseId: string, file: File) {
  const form = new FormData()
  form.append('file', file)
  return apiRequest<KnowledgeDocument>(`/api/v1/knowledge-bases/${knowledgeBaseId}/documents`, {
    method: 'POST',
    body: form,
  })
}

export function retryDocument(id: string) {
  return apiRequest<KnowledgeDocument>(`/api/v1/documents/${id}/retry`, { method: 'POST' })
}

export function deleteDocument(id: string) {
  return apiRequest<void>(`/api/v1/documents/${id}`, { method: 'DELETE' })
}
