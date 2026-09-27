/**
 * 学生个人数据接口（后端现有接口，学生身份一律取自 JWT）
 *
 * 后端契约（实读 StudentActivityController / StudentProfileController /
 * StudentTagController / TagController）：
 *   GET /api/student/activity/page   我的活动记录（报名 + 签到 + 评价汇总）
 *   GET /api/student/profile         活动画像（实时聚合）
 *   GET /api/student/tag/my          本人兴趣 / 技能标签
 *   PUT /api/student/tag/my          覆盖式更新本人标签
 *   GET /api/activity/tag/list       标签字典（兴趣/技能可选范围）
 *
 * 说明：「我的报名」没有独立接口，用 /api/student/activity/page?status=1 实现
 * （status=1 已报名，0 已取消），不新增后端 API。
 */

const request = require('../utils/request')

/**
 * 我的活动记录分页
 * @param {Object} params { pageNum, pageSize, keyword, activityTypeId, status }
 *        status 省略 = 全部报名记录；1 = 仅已报名（「我的报名」入口使用）
 * @returns PageResult<StudentActivityVO>
 */
function myActivities(params) {
  return request.get('/api/student/activity/page', params || {}, { showError: false })
}

/** 活动画像（后端实时聚合，前端不做任何统计计算） */
function profile() {
  return request.get('/api/student/profile', {}, { showError: false })
}

/** 本人标签 { interestTags: [TagVO], skillTags: [TagVO] } */
function myTags() {
  return request.get('/api/student/tag/my', {}, { showError: false })
}

/**
 * 覆盖式保存本人标签：入参即最终状态，不传或传空数组表示清空该类型。
 * @param {Object} dto { interestTagIds: [Number], skillTagIds: [Number] }
 */
function saveTags(dto) {
  return request.put('/api/student/tag/my', {
    interestTagIds: (dto && dto.interestTagIds) || [],
    skillTagIds: (dto && dto.skillTagIds) || []
  })
}

/**
 * 标签字典（供学生选择）。
 * @param {Number} tagType 1=兴趣 2=技能；不传则返回全部
 */
function listTags(tagType) {
  return request.get('/api/activity/tag/list', tagType ? { tagType: tagType } : {}, { showError: false })
}

module.exports = { myActivities, profile, myTags, saveTags, listTags }
