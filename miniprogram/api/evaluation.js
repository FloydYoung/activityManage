/**
 * 活动评价接口
 *
 * 后端契约（实读 EvaluationController / EvaluationServiceImpl）：
 *   POST /api/activity/{id}/evaluation     提交评价（STUDENT）
 *   GET  /api/activity/{id}/evaluation/my  本人评价（STUDENT）
 *
 * 提交能否成功完全由后端判定，前端不复制任何规则：
 * 需已报名且未取消、活动已过结束时间、已完成签到、且尚未评价过。
 * 失败时由 request.js 原样展示后端 message。
 */

const request = require('../utils/request')

/**
 * 提交评价
 * @param {Number} activityId
 * @param {Object} dto { rating: 1-5, content: 可选，≤500 字 }
 */
function create(activityId, dto) {
  return request.post('/api/activity/' + activityId + '/evaluation', {
    rating: dto && dto.rating,
    content: (dto && dto.content) || ''
  })
}

/**
 * 本人评价
 * @returns MyEvaluationVO { activityId, rating, content, createTime, evaluated }
 *          evaluated=false 表示尚未评价
 */
function my(activityId) {
  return request.get('/api/activity/' + activityId + '/evaluation/my', {}, { showError: false })
}

module.exports = { create, my }
