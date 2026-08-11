export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  requestId: string
  timestamp: string
}

export interface SystemStatus {
  service: string
  version: string
  status: 'UP' | 'DOWN'
  serverTime: string
}

export async function fetchSystemStatus(signal?: AbortSignal): Promise<SystemStatus> {
  const response = await fetch('/api/v1/system/status', { signal })
  if (!response.ok) {
    throw new Error(`服务返回 ${response.status}`)
  }
  const body = (await response.json()) as ApiResponse<SystemStatus>
  if (body.code !== 0) {
    throw new Error(body.message)
  }
  return body.data
}
