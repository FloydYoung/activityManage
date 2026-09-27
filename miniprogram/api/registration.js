/**
 * 活动报名接口（全部为后端现有接口，学生身份一律取自 JWT）
 *
 * 后端契约（实读 RegistrationController / RegistrationServiceImpl）：
 *   POST   /api/activity/{id}/registration           报名（无请求体，不接收 studentId）
 *   DELETE /api/activity/{id}/registration           取消报名（无请求体）
 *   GET    /api/activity/{id}/registration/my        本人报名状态
 *   GET    /api/activity/{id}/registration/conflict  报名前时间冲突预检
 *
 * 全部为 STUDENT 专属；负责人/管理员调用会得到 403。
 *
 * 报名是否成功、为什么失败（资格不符 / 报名时间已过 / 人数已满 / 课程冲突 /
 * 已报名 / 活动状态不允许）一律由后端判定，前端只负责原样展示后端的 message，
 * 不在前端复制任何一条报名规则。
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

module.exports = { register, cancel, my, conflict }
