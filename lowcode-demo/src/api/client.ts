import type { ComponentSchema } from '../schema/components'

// 默认连接本地 Spring Boot；启动 Vite 前可用 VITE_API_BASE_URL 覆盖。
export const BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api').replace(/\/$/, '')
export interface PageMeta { id: string; name: string; description: string; createdAt: string; updatedAt: string; version: number }
export interface PageDetail extends PageMeta { schema: ComponentSchema[] }
export interface VersionMeta { id: string; version: number; createdAt: string }
export interface VersionDetail extends VersionMeta { pageId: string; schema: ComponentSchema[] }
export interface ApiResponse<T> { success: boolean; data?: T; message?: string }
export class ApiError extends Error {
  status: number
  constructor(message: string, status: number) { super(message); this.name = 'ApiError'; this.status = status }
}

async function request<T>(path: string, options: RequestInit = {}): Promise<ApiResponse<T>> {
  const response = await fetch(BASE_URL + path, {
    ...options, headers: { 'Content-Type': 'application/json', ...options.headers },
  })
  let result: ApiResponse<T>
  try { result = await response.json() } catch { throw new ApiError('后端返回非 JSON 数据，请检查 API 地址和后端服务是否已启动', response.status) }
  if (!response.ok || !result.success) throw new ApiError(result.message || '请求失败：' + response.status, response.status)
  return result
}

export const api = {
  pages: {
    list: () => request<PageMeta[]>('/pages'),
    get: (id: string) => request<PageDetail>('/pages/' + encodeURIComponent(id)),
    create: (data: { name: string; description?: string; schema: ComponentSchema[] }) => request<PageDetail>('/pages', { method: 'POST', body: JSON.stringify(data) }),
    // 【新增】发送读取页面时的版本，不临时取最新版本来覆盖旧编辑。
    update: (id: string, data: { name?: string; description?: string; schema?: ComponentSchema[]; expectedVersion: number }) => request<PageDetail>('/pages/' + encodeURIComponent(id), { method: 'PUT', body: JSON.stringify(data) }),
    delete: (id: string, expectedVersion: number) => request<never>('/pages/' + encodeURIComponent(id) + '?expectedVersion=' + expectedVersion, { method: 'DELETE' }),
    // ID 放进路径，新名称放进 JSON 请求体。
    rename: (id: string, name: string) =>
      request<string>('/pages/' + encodeURIComponent(id) + '/name', {
        method: 'PATCH',
        body: JSON.stringify({ name }),
      }),
  },
  versions: {
    // 后端会核对页面当前版本，再返回已删除的旧快照数量。
    clearOlder: (pageId: string, expectedVersion: number) =>
      request<number>('/versions/page/' + encodeURIComponent(pageId) + '?expectedVersion=' + expectedVersion, { method: 'DELETE' }),
    list: (pageId: string) => request<VersionMeta[]>('/versions/page/' + encodeURIComponent(pageId)),
    get: (pageId: string, version: number) => request<VersionDetail>('/versions/page/' + encodeURIComponent(pageId) + '/' + version),
    restore: (pageId: string, version: number, expectedVersion: number) => request<PageDetail>('/versions/page/' + encodeURIComponent(pageId) + '/' + version + '/restore', { method: 'POST', body: JSON.stringify({ expectedVersion }) }),
  },
}
