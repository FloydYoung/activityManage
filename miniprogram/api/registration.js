/**
 * 活动报名接口（全部为后端现有接口）
 *
 * 学生端契约（实读 RegistrationController / RegistrationServiceImpl）：
 *   POST   /api/activity/{id}/registration           报名（无请求体，不接收 studentId）
 *   DELETE /api/activity/{id}/registration           取消报名（无请求体）
 *   GET    /api/activity/{id}/registration/my        本人报名状态
 *   GET    /api/activity/{id}/registration/conflict  报名前时间冲突预检
 *
 * 负责人报名管理契约（ADMIN / 当前活动负责人）：
 *   GET    /api/activity/{id}/registration/page      报名名单分页（keyword/status/attendanceStatus）
 *   GET    /api/activity/{id}/registration/stats     报名状态统计
 *   PUT    /api/activity/{id}/registration/{rid}/cancel          有效报名 → 已取消（原因必填）
 *   POST   /api/activity/{id}/registration/{rid}/confirm
 *   PUT    /api/activity/{id}/registration/{rid}/pending-cancel
 *
 * 所有成功/失败、状态流转、资格/容量/时间冲突规则均由后端判定；
 * 小程序只负责调用接口、展示后端 message，不在前端复刻业务规则。
 */

const request = require('../utils/request')

/**
 * 报名。失败时由 request.js 按业务码 600 原样 toast 后端 message。
 * @param {Number} activityId
 */
function register(activityId) {
  return request.post('/api/activity/' + activityId + '/registration', {})
}

/** 取消报名。是否允许取消同样由后端判定，前端不自定义取消规则。 */
function cancel(activityId) {
  return request.del('/api/activity/' + activityId + '/registration', {})
}

/**
 * 活动延期后确认继续参加（status 2 → 1）。
 * 人数上限、活动状态、重复报名、资格与冲突均由后端重新校验，前端不复刻规则。
 */
function confirm(activityId) {
  return request.post('/api/activity/' + activityId + '/registration/confirm', {})
}

/**
 * 本人报名状态（后端是唯一事实来源，前端不缓存判断）。
 * @returns MyRegistrationVO { activityId, status, registerTime, cancelTime, statusName }
 *          status = null 未报名 / 1 已报名 / 0 已取消
 */
function my(activityId) {
  return request.get('/api/activity/' + activityId + '/registration/my', {}, { showError: false })
}

/**
 * 报名前时间冲突预检。
 * @returns ConflictCheckVO { hasSchedule, conflicts: [{ type, name, detail, message }] }
 *          hasSchedule=false 表示尚未导入课表，与「已导入且无冲突」是两种状态。
 *          这只是一次预检，最终仍以 POST 报名的后端校验为准。
 */
function conflict(activityId) {
  return request.get('/api/activity/' + activityId + '/registration/conflict', {}, { showError: false })
}

// ==================== 活动负责人报名管理 ====================

/**
 * 报名名单分页（仅当前负责人自己的活动；越权由后端拒绝）
 * @param {Number} activityId
 * @param {Object} params { pageNum, pageSize, keyword, status, attendanceStatus }
 * @returns PageResult<RegistrationVO>
 */
function pageRegistrations(activityId, params) {
  return request.get('/api/activity/' + activityId + '/registration/page', params || {}, { showError: false })
}

/** 报名状态统计（有效报名 / 待确认 / 已取消） */
function stats(activityId) {
  return request.get('/api/activity/' + activityId + '/registration/stats', {}, { showError: false })
}

/** 负责人代取消有效报名（status=1 → 0），原因必填（后端限制 500 字） */
function cancelByManager(activityId, registrationId, reason) {
  return request.put(
    '/api/activity/' + activityId + '/registration/' + registrationId + '/cancel',
    { reason: reason },
    { showError: false }
  )
}

/** 负责人代确认待确认报名（status=2 → 1），后端重新校验资格/容量/冲突 */
function confirmPending(activityId, registrationId) {
  return request.post(
    '/api/activity/' + activityId + '/registration/' + registrationId + '/confirm',
    {},
    { showError: false }
  )
}

/** 负责人代取消待确认报名（status=2 → 0），原因必填（后端限制 500 字） */
function cancelPending(activityId, registrationId, reason) {
  return request.put(
    '/api/activity/' + activityId + '/registration/' + registrationId + '/pending-cancel',
    { reason: reason },
    { showError: false }
  )
}

module.exports = {
  register,
  cancel,
  confirm,
  my,
  conflict,
  pageRegistrations,
  stats,
  cancelByManager,
  confirmPending,
  cancelPending
}
