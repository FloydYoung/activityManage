import request from '@/utils/request'

// ==================== 报名 ====================

/** 学生报名 */
export function register(activityId) {
  return request.post(`/activity/${activityId}/registration`)
}

/** 取消报名（学生本人） */
export function cancelRegistration(activityId) {
  return request.delete(`/activity/${activityId}/registration`)
}

/** 管理员/当前活动负责人代取消有效报名 */
export function cancelRegistrationByManager(activityId, registrationId, data) {
  return request.put(`/activity/${activityId}/registration/${registrationId}/cancel`, data)
}

/** 管理员/当前活动负责人代确认待确认报名 */
export function confirmRegistrationByManager(activityId, registrationId) {
  return request.post(`/activity/${activityId}/registration/${registrationId}/confirm`)
}

/** 管理员/当前活动负责人代取消待确认报名 */
export function cancelPendingRegistrationByManager(activityId, registrationId, data) {
  return request.put(`/activity/${activityId}/registration/${registrationId}/pending-cancel`, data)
}

/** 活动延期后确认继续参加（学生，status 2 → 1） */
export function confirmRegistration(activityId) {
  return request.post(`/activity/${activityId}/registration/confirm`)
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

/** 报名名单统计：有效 / 待确认 / 已取消（管理员/活动负责人） */
export function getRegistrationStats(activityId) {
  return request.get(`/activity/${activityId}/registration/stats`)
}

/** 导出报名名单（管理员/活动负责人，支持与列表相同的 keyword/status/attendanceStatus） */
export function exportRegistrations(activityId, params) {
  return request.get(`/activity/${activityId}/registration/export`, {
    params,
    responseType: 'blob',
    timeout: 60000
  })
}
