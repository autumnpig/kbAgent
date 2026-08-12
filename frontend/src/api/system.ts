import { apiRequest } from './client'

export interface SystemStatus {
  service: string
  version: string
  status: 'UP' | 'DOWN'
  serverTime: string
}

export async function fetchSystemStatus(signal?: AbortSignal): Promise<SystemStatus> {
  return apiRequest<SystemStatus>('/api/v1/system/status', { signal })
}
