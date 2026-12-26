import axios from 'axios'
import type { AxiosError, InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'

interface ResultBody<T = unknown> {
  code: string
  msg: string
  content: T
}

const http = axios.create({
  baseURL: '/api',
  timeout: 20000,
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  // 开发期尚未接入登录模块，后端 CurrentUserSupport 统一读取 X-User-Id；后续可在此替换 token。
  const devUserId = window.localStorage.getItem('devUserId') || '1'
  config.headers.set('X-User-Id', devUserId)
  return config
})

http.interceptors.response.use(
  (response) => {
    const body = response.data as ResultBody
    if (body && typeof body === 'object' && 'code' in body) {
      if (String(body.code) === '200') {
        return body.content as never
      }
      const message = body.msg || '操作失败'
      ElMessage.error(message)
      return Promise.reject(new Error(message))
    }
    return response.data as never
  },
  (error: AxiosError<ResultBody>) => {
    const message = error.response?.data?.msg || error.message || '网络请求失败'
    ElMessage.error(message)
    return Promise.reject(error)
  },
)

export function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  return http.get(url, { params }) as unknown as Promise<T>
}

export function post<T>(url: string, data?: unknown): Promise<T> {
  return http.post(url, data) as unknown as Promise<T>
}

export function put<T>(url: string, data?: unknown): Promise<T> {
  return http.put(url, data) as unknown as Promise<T>
}

export function del<T>(url: string): Promise<T> {
  return http.delete(url) as unknown as Promise<T>
}

export default http
