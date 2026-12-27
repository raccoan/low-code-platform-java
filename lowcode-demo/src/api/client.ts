import type { ComponentSchema } from '../schema/components'

// 【登录接入】默认使用同源 /api，开发时由 Vite、部署时由 Nginx 转发给 Spring Boot。
export const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/$/, '')
export interface PageMeta { id: string; name: string; description: string; createdAt: string; updatedAt: string; version: number }
export interface PageDetail extends PageMeta { schema: ComponentSchema[] }
export interface VersionMeta { id: string; version: number; createdAt: string }
export interface VersionDetail extends VersionMeta { pageId: string; schema: ComponentSchema[] }
export interface ApiResponse<T> { success: boolean; data?: T; message?: string }
// 【登录接入】当前用户仅包含后端确认的用户 ID 和用户名。
export interface CurrentUser { id: number; username: string }
interface CsrfToken { headerName: string; token: string }
export class ApiError extends Error {
  status: number
  constructor(message: string, status: number) { super(message); this.name = 'ApiError'; this.status = status }
}

// 统一发送 API 请求并解析成功数据；HTTP 错误保留状态码供页面处理。
async function request<T>(path: string, options: RequestInit = {}): Promise<ApiResponse<T>> {
  const response = await fetch(BASE_URL + path, {
    ...options, headers: { 'Content-Type': 'application/json', ...options.headers },
  })
  let result: ApiResponse<T>
  try { result = await response.json() } catch { throw new ApiError('后端返回非 JSON 数据，请检查 API 地址和后端服务是否已启动', response.status) }
  if (!response.ok || !result.success) throw new ApiError(result.message || '请求失败：' + response.status, response.status)
  return result
}

// 【登录接入】获取当前 Session 的 CSRF Token，用于下一次需要防护的请求。
async function getCsrfToken(): Promise<CsrfToken> {
  const response = await fetch(BASE_URL + '/auth/csrf', { credentials: 'same-origin' })
  if (!response.ok) throw new ApiError('无法获取登录验证信息', response.status)
  return response.json()
}

export const api = {
  // 【登录接入】认证接口由 Spring Security 过滤器和 AuthController 共同提供。
  auth: {
    // 【注册接入】注册沿用 CSRF 防护，JSON 交给 AuthController；成功后由用户登录。
    async register(username: string, password: string): Promise<void> {
      const csrf = await getCsrfToken()
      await request<never>('/auth/register', {
        method: 'POST', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
        body: JSON.stringify({ username, password }),
      })
    },
    // 用浏览器携带的 Session Cookie 查询身份，401 表示匿名状态。
    async me(): Promise<CurrentUser | null> {
      const response = await fetch(BASE_URL + '/auth/me', { credentials: 'same-origin' })
      if (response.status === 401) return null
      if (!response.ok) throw new ApiError('无法获取当前用户', response.status)
      const result: ApiResponse<CurrentUser> = await response.json()
      if (!result.success || !result.data) throw new ApiError('当前用户数据不完整', response.status)
      return result.data
    },
    // 使用表单格式提交账号密码，登录完成后再次请求 me 获得后端确认的身份。
    async login(username: string, password: string): Promise<CurrentUser> {
      const csrf = await getCsrfToken()
      const response = await fetch(BASE_URL + '/auth/login', {
        method: 'POST', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
        body: new URLSearchParams({ username, password }),
      })
      if (response.status === 401) throw new ApiError('用户名或密码错误', 401)
      if (!response.ok) throw new ApiError('登录失败，请重试', response.status)
      const user = await api.auth.me()
      if (!user) throw new ApiError('登录状态未建立，请检查 Cookie', 401)
      return user
    },
    // 登录成功会清除旧的 CSRF Token，因此退出前重新获取，再由后端销毁 Session。
    async logout(): Promise<void> {
      const csrf = await getCsrfToken()
      const response = await fetch(BASE_URL + '/auth/logout', {
        method: 'POST', credentials: 'same-origin', headers: { [csrf.headerName]: csrf.token },
      })
      if (!response.ok) throw new ApiError('退出登录失败，请重试', response.status)
    },
  },
  pages: {
    list: () => request<PageMeta[]>('/pages'),
    get: (id: string) => request<PageDetail>('/pages/' + encodeURIComponent(id)),
    // 【页面归属】创建页面前获取当前会话的 CSRF Token，用户 ID 由后端认证信息提供。
    async create(data: { name: string; description?: string; schema: ComponentSchema[] }) {
      const csrf = await getCsrfToken()
      return request<PageDetail>('/pages', {
        method: 'POST', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
        body: JSON.stringify(data),
      })
    },
    // 【写入权限】保存修改携带当前会话的 CSRF Token，旧编辑版本仍由调用方提供。
    async update(id: string, data: { name?: string; description?: string; schema?: ComponentSchema[]; expectedVersion: number }) {
      const csrf = await getCsrfToken()
      return request<PageDetail>('/pages/' + encodeURIComponent(id), {
        method: 'PUT', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
        body: JSON.stringify(data),
      })
    },
    // 【页面权限】删除前获取当前会话的 CSRF Token，保留旧版本检查参数。
    async delete(id: string, expectedVersion: number) {
      const csrf = await getCsrfToken()
      return request<never>('/pages/' + encodeURIComponent(id) + '?expectedVersion=' + expectedVersion, {
        method: 'DELETE', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
      })
    },
    // 【页面权限】改名是写操作，提交当前会话的 Token 和新名称。
    async rename(id: string, name: string) {
      const csrf = await getCsrfToken()
      return request<string>('/pages/' + encodeURIComponent(id) + '/name', {
        method: 'PATCH', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
        body: JSON.stringify({ name }),
      })
    },
  },
  versions: {
    // 【历史权限】清理历史是写操作，先获取当前会话的 CSRF Token，再提交页面 ID 和预期版本。
    async clearOlder(pageId: string, expectedVersion: number) {
      const csrf = await getCsrfToken()
      return request<number>('/versions/page/' + encodeURIComponent(pageId) + '?expectedVersion=' + expectedVersion, {
        method: 'DELETE', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
      })
    },
    list: (pageId: string) => request<VersionMeta[]>('/versions/page/' + encodeURIComponent(pageId)),
    get: (pageId: string, version: number) => request<VersionDetail>('/versions/page/' + encodeURIComponent(pageId) + '/' + version),
    // 【写入权限】恢复历史也要写当前画布，因此同样携带 CSRF Token。
    async restore(pageId: string, version: number, expectedVersion: number) {
      const csrf = await getCsrfToken()
      return request<PageDetail>('/versions/page/' + encodeURIComponent(pageId) + '/' + version + '/restore', {
        method: 'POST', credentials: 'same-origin',
        headers: { [csrf.headerName]: csrf.token },
        body: JSON.stringify({ expectedVersion }),
      })
    },
  },
}
