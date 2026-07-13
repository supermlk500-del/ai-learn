import axios from 'axios'
import {
  authScopeFromPath,
  clearAuthSession,
  getAccessToken,
  getRefreshToken,
  updateAccessToken,
  type AuthScope
} from './authStorage'

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  timeout: 30000
})

const refreshPromises: Partial<Record<AuthScope, Promise<string>>> = {}

request.interceptors.request.use((config) => {
  const token = getAccessToken(authScopeFromPath())
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config as any
    const scope = authScopeFromPath()
    const refreshToken = getRefreshToken(scope)
    const canRefresh = refreshToken
      && !original?._retry
      && !String(original?.url || '').includes('/api/auth/refresh')
      && error.response?.status === 401
    if (!canRefresh) {
      if (error.response?.status === 403) {
        error.message = error.response?.data?.message || '当前账号没有权限执行此操作，请从正确入口登录'
      }
      throw error
    }

    original._retry = true
    try {
      if (!refreshPromises[scope]) {
        refreshPromises[scope] = axios.post('/api/auth/refresh', { refreshToken })
          .then((response) => {
            const accessToken = response.data?.data?.accessToken
            if (!accessToken) throw new Error('登录状态刷新失败')
            updateAccessToken(scope, accessToken)
            return accessToken
          })
          .finally(() => {
            delete refreshPromises[scope]
          })
      }
      const accessToken = await refreshPromises[scope]
      original.headers = original.headers || {}
      original.headers.Authorization = `Bearer ${accessToken}`
      return request(original)
    } catch (refreshError) {
      clearAuthSession(scope)
      throw refreshError
    }
  }
)

function unwrap<T>(response: any): T {
  if (response.data.code !== 0) {
    throw new Error(response.data.message || '接口请求失败')
  }
  return response.data.data
}

export async function apiGet<T>(url: string): Promise<T> {
  return unwrap<T>(await request.get(url))
}

export async function apiPost<T>(url: string, data?: unknown): Promise<T> {
  return unwrap<T>(await request.post(url, data || {}))
}

export async function apiPut<T>(url: string, data?: unknown): Promise<T> {
  return unwrap<T>(await request.put(url, data || {}))
}

export async function apiDelete<T>(url: string): Promise<T> {
  return unwrap<T>(await request.delete(url))
}

export async function apiUpload<T>(url: string, data: FormData): Promise<T> {
  return unwrap<T>(await request.post(url, data, {
    headers: { 'Content-Type': 'multipart/form-data' }
  }))
}

export async function apiDownload(url: string): Promise<Blob> {
  const response = await request.get(url, { responseType: 'blob' })
  return response.data
}
