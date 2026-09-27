import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求拦截器：自动携带 JWT
request.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

// 响应拦截器：后端统一返回 { code, message, data, timestamp }，
// 且 HTTP 状态恒为 200（401/403 也写在 body.code 中），故按 body.code 判断。
request.interceptors.response.use(
  (response) => {
    const res = response.data
    // 非统一结构（如文件流）直接返回
    if (res == null || typeof res !== 'object' || !('code' in res)) {
      return res
    }
    if (res.code === 200) {
      return res.data
    }
    if (res.code === 401) {
      localStorage.removeItem('token')
      ElMessage.error(res.message || '登录已过期，请重新登录')
      window.location.href = '/login'
      return Promise.reject(new Error(res.message))
    }
    if (res.code === 403) {
      ElMessage.error(res.message || '无访问权限')
      return Promise.reject(new Error(res.message))
    }
    // 其它业务错误（600 等）
    ElMessage.error(res.message || '操作失败')
    return Promise.reject(new Error(res.message))
  },
  (error) => {
    let message = '网络异常，请稍后重试'
    if (error.response) {
      const status = error.response.status
      if (status === 401) {
        message = '登录已过期，请重新登录'
        localStorage.removeItem('token')
        window.location.href = '/login'
      } else if (error.response.data && error.response.data.message) {
        message = error.response.data.message
      }
    }
    ElMessage.error(message)
    return Promise.reject(error)
  }
)

export default request
