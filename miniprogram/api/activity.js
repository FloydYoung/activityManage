/**
 * 活动相关接口
 *
 * 全部复用后端现有 /api/** 接口，未新增任何小程序专用接口。
 * 服务端已按 JWT 中的角色做数据范围收口：
 *   - 学生     只能看到「已发布及以上」的活动
 *   - 活动负责人 只看到自己创建的活动
 *   - 管理员   全部（小程序不开放给 ADMIN）
 *
 * 报名 / 取消报名 / 报名状态 / 冲突预检见 api/registration.js，
 * 评价见 api/evaluation.js，我的活动记录与画像见 api/student.js。
 */

const request = require('../utils/request')

/**
 * 活动分页查询
 * @param {Object} params { pageNum, pageSize, keyword, typeId }
 */
function pageActivities(params) {
  return request.get('/api/activity/page', params || {}, { showError: false })
}

/** 活动详情（含报名条件与审核记录） */
function getDetail(activityId) {
  return request.get('/api/activity/' + activityId, {}, { showError: false })
}

/** 活动类型字典（用于筛选栏，类型数量以后端实际数据为准） */
function listTypes() {
  return request.get('/api/activity/type/page', { pageNum: 1, pageSize: 100 }, { showError: false })
}

/** 活动成果照片列表 */
function listResults(activityId) {
  return request.get('/api/activity/' + activityId + '/result/list', {}, { showError: false })
}

/** 个性化推荐（仅 STUDENT 可调用），每项含可读的推荐理由 */
function recommend(params) {
  return request.get('/api/student/activity/recommend', params || {}, { showError: false })
}

module.exports = {
  pageActivities,
  getDetail,
  listTypes,
  listResults,
  recommend
}
