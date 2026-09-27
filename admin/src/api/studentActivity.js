import request from '@/utils/request'

// ==================== 学生历史活动记录 ====================

/** 查询当前学生的历史活动记录（分页） */
export function pageStudentActivities(params) {
  return request.get('/student/activity/page', { params })
}
