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
export function manualSignIn(activityId, registrationId, reason) {
  return request.post(`/activity/${activityId}/attendance/manual`, { registrationId, reason })
}

/** 签到统计（管理员/活动负责人） */
export function getAttendanceStats(activityId) {
  return request.get(`/activity/${activityId}/attendance/stats`)
}

/** 导出真实签到记录（管理员/活动负责人，后端返回 xlsx 文件流） */
export function exportAttendances(activityId) {
  return request.get(`/activity/${activityId}/attendance/roster/export`, {
    params: { arrival: 'YES' },
    responseType: 'blob',
    timeout: 60000
  })
}

/** 授权修正签到（删除签到记录并写入操作日志） */
export function revokeSignIn(activityId, registrationId, reason) {
  return request.delete(`/activity/${activityId}/attendance/${registrationId}`, {
    params: reason ? { reason } : {}
  })
}

export function attendanceBoard(id) {
  const base = '/activity/' + id + '/attendance'
  const session = sid => base + '/sessions/' + sid
  return {
    overview: () => request.get(base + '/board'),
    stats: () => getAttendanceStats(id),
    start: (type, minutes) => request.post(base + '/sessions', { type, minutes }),
    extend: (sid, minutes) => request.post(session(sid) + '/extend', null, { params: { minutes } }),
    close: sid => request.post(session(sid) + '/close'),
    issue: sid => request.post(session(sid) + '/credential'),
    roster: params => request.get(base + '/roster', { params }),
    export: params => request.get(base + '/roster/export', { params, responseType:'blob', timeout:60000 }),
    operations: page => request.get(base + '/operations', { params:{ page } }),
    MANUAL_CHECK_IN: (rid, reason) => manualSignIn(id, rid, reason),
    REVOKE_CHECK_IN: (rid, reason) => revokeSignIn(id, rid, reason),
    MANUAL_CHECK_OUT: (registrationId, reason) => request.post(base + '/manual-out', { registrationId, reason }),
    REVOKE_CHECK_OUT: (rid, reason) => request.delete(base + '/checkout/' + rid, { params:{ reason } })
  }
}
