import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api/v3',
  timeout: 30000
})

request.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && typeof body === 'object' && 'code' in body) {
      const ok = [0, 200, '0', '200'].includes(body.code as any)
      if (ok) {
        return 'content' in body ? body.content : body
      }
      ElMessage.error(body.msg || body.message || '请求失败')
      return Promise.reject(body)
    }
    return body
  },
  (err) => {
    ElMessage.error(
      err?.response?.data?.msg ||
      err?.response?.data?.message ||
      err.message ||
      '请求失败'
    )
    return Promise.reject(err)
  }
)

export default request
