import request from '@/utils/request'

// ==================== 报名 ====================

/** 学生报名 */
export function register(activityId) {
  return request.post(`/activity/${activityId}/registration`)
}

/** 取消报名 */
export function cancelRegistration(activityId) {
  return request.delete(`/activity/${activityId}/registration`)
}

/** 查询当前学生报名状态 */
export function getMyRegistration(activityId) {
  return request.get(`/activity/${activityId}/registration/my`)
}

/** 报名前时间冲突预检（当前学生：课表课程 + 已报名活动） */
export function checkConflict(activityId) {
  return request.get(`/activity/${activityId}/registration/conflict`)
}

/** 报名名单分页（管理员/活动负责人） */
export function pageRegistrations(activityId, params) {
  return request.get(`/activity/${activityId}/registration/page`, { params })
}
