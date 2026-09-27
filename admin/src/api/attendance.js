import request from '@/utils/request'

// ==================== 签到（D1=B：负责人代签到） ====================

/** 查询本人签到状态（学生） */
export function getMyAttendance(activityId) {
  return request.get(`/activity/${activityId}/attendance/my`)
}

/** 代签到候选人列表（管理员/活动负责人）：返回该活动全部已报名学生及签到状态 */
export function listCandidates(activityId, keyword) {
  return request.get(`/activity/${activityId}/attendance/candidates`, { params: { keyword } })
}

/** 代签到（管理员/活动负责人） */
export function manualSignIn(activityId, registrationId) {
  return request.post(`/activity/${activityId}/attendance/manual`, { registrationId })
}

/** 签到统计（管理员/活动负责人） */
export function getAttendanceStats(activityId) {
  return request.get(`/activity/${activityId}/attendance/stats`)
}
