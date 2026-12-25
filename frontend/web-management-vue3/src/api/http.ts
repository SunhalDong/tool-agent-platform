import axios, { type AxiosError, type AxiosRequestConfig } from 'axios'

/** 后端统一响应体：{ code, msg, content }，code === '200' 表示成功 */
export interface ApiResult<T> {
  code: string
  msg: string
  content: T
}

const http = axios.create({
  // 接口规范里的路径自带 /api 前缀（如 /api/v4/mcp-server/page），这里不再额外加前缀；
  // 开发环境由 vite.config.ts 的 /api 代理转发到后端 8080。
  baseURL: '',
  timeout: 60_000,
})

// 演示身份（登录模块接入前的过渡）：localStorage 里存当前演示用户 ID，
// 每次请求统一带请求头 X-User-Id（1=平台管理员，2=演示用户小王）。
http.interceptors.request.use((config) => {
  const demoUserId = localStorage.getItem('demoUserId') || '1'
  config.headers.set('X-User-Id', demoUserId)
  return config
})

/**
 * 统一请求方法：成功返回 content，失败抛出带中文提示的 Error。
 * 业务失败（code !== '200'）用后端 msg 提示；网络错误给出可操作的提示。
 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  let response
  try {
    response = await http.request<ApiResult<T>>(config)
  } catch (error) {
    const axiosError = error as AxiosError
    if (axiosError.response) {
      throw new Error(`请求失败（HTTP ${axiosError.response.status}），请查看后端控制台日志`)
    }
    throw new Error('无法连接后端服务，请确认后端已在 http://localhost:8080 启动')
  }
  const body = response.data
  if (!body || typeof body !== 'object') {
    throw new Error('后端返回数据格式不正确')
  }
  if (body.code !== '200') {
    throw new Error(body.msg || '请求失败')
  }
  return body.content
}

export default http
