import axios from 'axios'
import { ElMessage } from 'element-plus'

const http = axios.create({
  baseURL: '/api',
  timeout: 30000
})

export function errorMessage(error, fallback = '操作失败，请稍后重试') {
  return error?.response?.data?.message || error?.message || fallback
}

http.interceptors.response.use(
  (response) => response.data,
  (error) => {
    if (!error.config?.skipErrorToast) {
      const message = error?.response?.data?.message
        || (error.code === 'ECONNABORTED' ? '请求超时，请稍后重试' : '请求失败，请检查后端服务是否正常')
      ElMessage.error(message)
    }
    return Promise.reject(error)
  }
)

export default http
