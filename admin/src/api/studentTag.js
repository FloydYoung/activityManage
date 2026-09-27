import request from '@/utils/request'

// ==================== 我的标签（学生自助维护） ====================
// 学生身份由后端从 Token 解析，接口不接收 studentId

/** 查询本人标签（兴趣 + 技能） */
export function getMyTags() {
  return request.get('/student/tag/my')
}

/** 覆盖式更新本人标签 */
export function updateMyTags(data) {
  return request.put('/student/tag/my', data)
}
