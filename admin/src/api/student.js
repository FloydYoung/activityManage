import request from '@/utils/request'

export function pageStudent(params) {
  return request.get('/system/student/page', { params })
}

/** 按学生档案ID查询详情（公告编辑时恢复已选学生标签） */
export function getStudent(id) {
  return request.get(`/system/student/${id}`)
}

/** 学生账号/学籍一致性检查（只读，不自动修复） */
export function checkStudentConsistency() {
  return request.get('/system/student/consistency-check')
}

// ==================== 学生名单批量导入 ====================

/** 下载 xlsx 模板 */
export function downloadStudentImportTemplate() {
  return request.get('/system/student/import/template', { responseType: 'blob' })
}

/** 上传名单并校验预览（不写库） */
export function previewStudentImport(formData) {
  return request.post('/system/student/import/preview', formData)
}

/** 确认导入预览批次 */
export function confirmStudentImport(sessionId) {
  return request.post('/system/student/import/confirm', { sessionId })
}

/** 查询导入结果 */
export function getStudentImportResult(sessionId) {
  return request.get(`/system/student/import/result/${sessionId}`)
}

/** 下载新建账号临时密码 */
export function downloadStudentImportCredentials(sessionId) {
  return request.get(`/system/student/import/credentials/${sessionId}`, { responseType: 'blob' })
}

/** 下载失败数据 */
export function downloadStudentImportFailures(sessionId) {
  return request.get(`/system/student/import/failures/${sessionId}`, { responseType: 'blob' })
}

export function addStudent(data) {
  return request.post('/system/student', data)
}

export function updateStudent(id, data) {
  return request.put(`/system/student/${id}`, data)
}

export function deleteStudent(id) {
  return request.delete(`/system/student/${id}`)
}
