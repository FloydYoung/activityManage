import request from '@/utils/request'

// ==================== 推荐活动（学生本人） ====================

/** 推荐活动分页（按推荐分降序，含推荐原因） */
export function pageRecommendations(params) {
  return request.get('/student/activity/recommend', { params })
}
