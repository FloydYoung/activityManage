import request from '@/utils/request'

export const getWorkspace = () => request.get('/dashboard/workspace')

/** 首页真实统计（ADMIN 全院 / ACTIVITY_OWNER 仅本人创建） */
export function getDashboardStats(params = {}) {
  return request.get('/dashboard/stats', { params })
}

/** 导出当前统计结果（数据范围与统计接口一致） */
export function exportDashboardStats(params = {}) {
  return request.get('/dashboard/export', {
    params,
    responseType: 'blob',
    timeout: 60000
  })
}
