export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  requestId: string
  timestamp: string
}

export async function apiRequest<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(path, { credentials: 'include', ...init })
  const body = (await response.json().catch(() => null)) as ApiResponse<T> | null
  if (!response.ok || !body || body.code !== 0) {
    throw new Error(body?.message || `服务返回 ${response.status}`)
  }
  return body.data
}
