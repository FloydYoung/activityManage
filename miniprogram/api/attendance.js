/**
 * 签到接口
 *
 * 学生端只读：
 *   GET /api/activity/{activityId}/attendance/my
 *   → { activityId, checkTime, signed }
 *
 * 负责人签到管理（ADMIN / 当前活动负责人）：
 *   GET    /api/activity/{activityId}/attendance/stats
 *   POST   /api/activity/{activityId}/attendance/manual
 *   DELETE /api/activity/{activityId}/attendance/{registrationId}?reason=...
 *
 * 撤销签到接口路径中的 ID 是「报名记录 ID」（Registration.id），
 * 不是 attendance 表的签到记录 ID；后端通过 registrationId 查找并删除签到。
 *
 * 签到名单分页不在本模块重复实现：复用报名名单接口
 * GET /api/activity/{id}/registration/page?status=1&attendanceStatus=...
 * 这样能同时拿到有效报名、签到状态、签到时间、专业/班级和分页总数。
 */

const request = require('../utils/request')

/**
 * 本人签到状态。失败静默（调用方按「暂不展示」处理），不阻塞详情页主流程。
 * @param {Number} activityId
 */
function my(activityId) {
  return request.get(
    '/api/activity/' + activityId + '/attendance/my',
    {},
    { showError: false }
  )
}

/** 签到统计（有效报名 / 已签到 / 未签到 / 签到率） */
function stats(activityId) {
  return request.get(
    '/api/activity/' + activityId + '/attendance/stats',
    {},
    { showError: false }
  )
}

/** 负责人代签到：后端校验活动状态、时间、有效报名、重复签到与权限 */
function manualSignIn(activityId, registrationId, reason) {
  return request.post(
    '/api/activity/' + activityId + '/attendance/manual',
    { registrationId, reason },
    { showError: false }
  )
}

/**
 * 撤销签到。
 * @param {Number} activityId
 * @param {Number} registrationId 报名记录 ID（不是签到记录 ID）
 * @param {String} reason 后端要求非空，并写入操作日志
 */
function revokeSignIn(activityId, registrationId, reason) {
  const query = reason ? '?reason=' + encodeURIComponent(reason) : ''
  return request.del(
    '/api/activity/' + activityId + '/attendance/' + registrationId + query,
    {},
    { showError: false }
  )
}

function mine(ids) {
  return request.get('/api/attendance/mine', {ids:ids.join(',')}, {showError:false})
}
function scan(credential, expectedActivityId) {
  const body={credential}
  if(expectedActivityId) body.expectedActivityId=expectedActivityId
  return request.post('/api/attendance/scan',body,{showError:false})
}
module.exports = { my, stats, manualSignIn, revokeSignIn, mine, scan }
