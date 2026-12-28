import axios from 'axios'
import { ElMessage } from 'element-plus'

let generation = 0
export function invalidateRequests() {
  generation++
  for (const key of ['applicationPlan','aiActivityPlanDraft','studentListQueryState']) sessionStorage.removeItem(key)
}
const obsolete = config => config && config.generation !== generation
let lastDenied=0
function denied(config) {
  if(Date.now()-lastDenied<800)return false
  lastDenied=Date.now()
  if (!config.url.startsWith('/auth/')) window.dispatchEvent(new Event('workspace-denied'))
  return true
}

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求拦截器：自动携带 JWT
request.interceptors.request.use(
  (config) => {
    config.generation = generation
    const token = localStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => { throw error }, { synchronous: true }
)

// 响应拦截器：后端统一返回 { code, message, data, timestamp }，
// 且 HTTP 状态恒为 200（401/403 也写在 body.code 中），故按 body.code 判断。
request.interceptors.response.use(
  async (response) => {
    let res = response.data
    if (res instanceof Blob && res.type.includes('json')) {
      try { res = JSON.parse(await res.text()) } catch { /* 保留原始文件 */ }
    }
    if (obsolete(response.config)) throw new axios.CanceledError('工作空间已切换')
    // 非统一结构（如文件流）直接返回
    if (res == null || typeof res !== 'object' || !('code' in res)) {
      return response.data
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
    if (res.code === 403 || (res.code !== 401 && /无权|无访问权限|超出.*权限范围/.test(res.message || ""))) {
      if(denied(response.config)) ElMessage.error(res.message || '无访问权限')
      // 强制改密期间后端会拦截所有业务接口：此时必须回到改密页，
      // 而不是停留在只能看到报错的业务页面。整页跳转可触发守卫重新拉取用户状态。
      if (res.message === '请先修改初始密码' && window.location.pathname !== '/password') {
        window.location.href = '/password'
      }
      return Promise.reject(new Error(res.message))
    }
    // 其它业务错误（600 等）
    ElMessage.error(res.message || '操作失败')
    return Promise.reject(new Error(res.message))
  },
  (error) => {
    if (obsolete(error.config)) return Promise.reject(new axios.CanceledError('工作空间已切换'))
    let message = '网络异常，请稍后重试'
    if (error.response) {
      const status = error.response.status
      if (status === 401) {
        message = '登录已过期，请重新登录'
        localStorage.removeItem('token')
        window.location.href = '/login'
      } else if (status === 403) {
        if(!denied(error.config))return Promise.reject(error)
        message = error.response.data?.message || '当前工作空间无权访问此记录或附件'
      } else if (error.response.data && error.response.data.message) {
        message = error.response.data.message
      }
    }
    ElMessage.error(message)
    return Promise.reject(error)
  }
)

export default request
