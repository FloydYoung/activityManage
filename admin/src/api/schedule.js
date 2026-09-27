import request from '@/utils/request'

// ==================== 课表（学生本人，studentId 由后端从 JWT 取） ====================

/** 导入课表（multipart 字段名 file；后端整体替换旧课表） */
export function importSchedule(formData) {
  return request.post('/student/schedule/import', formData)
}

/** 查询本人课表 */
export function getMySchedule() {
  return request.get('/student/schedule')
}

/** 查询某次导入的逐单元格错误明细（仅限本人导入记录） */
export function listImportErrors(importId) {
  return request.get(`/student/schedule/import/${importId}/errors`)
}
