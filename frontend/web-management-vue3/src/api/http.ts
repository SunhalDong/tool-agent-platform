import axios, { type AxiosError, type AxiosRequestConfig } from 'axios'

/** 后端统一响应体：{ code, msg, content }，code === '200' 表示成功 */
export interface ApiResult<T> {
  code: string
  msg: string
  content: T
}

const http = axios.create({
  baseURL: '/api',
  timeout: 60_000,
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
