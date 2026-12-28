import request from '@/utils/request'

// ==================== 学生综合档案（管理员只读） ====================

/** 学生档案主数据：基本信息/账号/标签/课表/成长画像 + 活动/评价第一页 */
export function getStudentArchive(studentId, params) {
  return request.get(`/system/student/${studentId}/profile`, { params })
}

/** 学生活动参与记录分页 */
export function pageStudentArchiveActivities(studentId, params) {
  return request.get(`/system/student/${studentId}/activities`, { params })
}

/** 学生评价记录分页 */
export function pageStudentArchiveEvaluations(studentId, params) {
  return request.get(`/system/student/${studentId}/evaluations`, { params })
}
