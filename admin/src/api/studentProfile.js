import request from '@/utils/request'

// ==================== 我的画像（实时聚合，只读） ====================

/** 查询本人画像；学生身份由后端从 Token 解析 */
export function getMyProfile() {
  return request.get('/student/profile')
}
