import request from '@/utils/request'

// ==================== 评价 ====================

/** 学生提交评价 */
export function createEvaluation(activityId, data) {
  return request.post(`/activity/${activityId}/evaluation`, data)
}

/** 查询本人评价 */
export function getMyEvaluation(activityId) {
  return request.get(`/activity/${activityId}/evaluation/my`)
}

/** 评价列表分页（管理员/活动负责人） */
export function pageEvaluations(activityId, params) {
  return request.get(`/activity/${activityId}/evaluation/page`, { params })
}

/** 评价统计：评价人数、综合平均分、1~5 分分布（管理员/活动负责人） */
export function getEvaluationStats(activityId) {
  return request.get(`/activity/${activityId}/evaluation/stats`)
}
