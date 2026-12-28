/**
 * 学生个人数据接口（后端现有接口，学生身份一律取自 JWT）
 *
 * 后端契约（实读 StudentActivityController / StudentProfileController /
 * StudentTagController / TagController）：
 *   GET /api/student/activity/page   我的活动记录（报名 + 签到 + 评价汇总）
 *   GET /api/student/profile         活动画像（实时聚合）
 *   GET /api/student/growth/profile  校园综合发展画像（年度六维统计）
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
 * @param {Object} params { pageNum, pageSize, keyword, activityTypeId, status, upcoming }
 *        status 省略 = 全部报名记录；1 = 仅已报名（「我的报名」入口使用）
 *        activityTypeId = 服务端按活动类型筛选（与类型字典同源）
 *        upcoming = true 时只返回本人已成功报名、活动尚未开始且未取消/结束/归档的记录，
 *        按开始时间升序（首页「我报名的即将开始的活动」使用）
 * @returns PageResult<StudentActivityVO>
 */
function myActivities(params) {
  return request.get('/api/student/activity/page', params || {}, { showError: false })
}

/** 活动画像（后端实时聚合，前端不做任何统计计算） */
function profile() {
  return request.get('/api/student/profile', {}, { showError: false })
}

/**
 * 校园综合发展画像（后端实时统计，前端只负责展示，不重新计算评分）
 * @param {Number} year 统计年度；后端未传时默认当前自然年
 */
function growthProfile(year) {
  return request.get('/api/student/growth/profile', year ? { year: year } : {}, { showError: false })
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

/** 标签一级分类（自定义标签手动分类使用） */
function listTagCategories(tagType) {
  return request.get('/api/activity/tag/category/list',
    tagType ? { tagType: tagType } : {}, { showError: false })
}

/**
 * AI 识别自定义标签：后端会重新校验 AI 输出，AI 不可用时仍返回默认分类。
 * @param {Object} dto { tagName, tagType, description }
 */
function classifyCustomTag(dto) {
  return request.post('/api/student/tag/custom/classify', {
    tagName: (dto && dto.tagName) || '',
    tagType: dto && dto.tagType,
    description: (dto && dto.description) || ''
  }, { showError: false })
}

/**
 * 保存自定义标签并关联本人。
 * @param {Object} dto { tagName, tagType, categoryId, description, confirmSimilar }
 */
function saveCustomTag(dto) {
  return request.post('/api/student/tag/custom', {
    tagName: (dto && dto.tagName) || '',
    tagType: dto && dto.tagType,
    categoryId: dto && dto.categoryId,
    description: (dto && dto.description) || '',
    confirmSimilar: !!(dto && dto.confirmSimilar)
  })
}

module.exports = {
  myActivities,
  profile,
  growthProfile,
  myTags,
  saveTags,
  listTags,
  listTagCategories,
  classifyCustomTag,
  saveCustomTag
}
