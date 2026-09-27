/**
 * 学生课表接口
 *
 * 后端契约（实读 ScheduleController，路径前缀是 /api/student/schedule，
 * 不是 /api/schedule/**）：
 *   GET  /api/student/schedule                        本人标准课程列表
 *   POST /api/student/schedule/import                 multipart 字段名 file
 *   GET  /api/student/schedule/import/{importId}/errors  某次导入的逐单元格错误明细
 *
 * 全部为 STUDENT 专属；后端不接收 studentId，也无法访问他人课表。
 */

const request = require('../utils/request')

/**
 * 本人课表课程
 * @returns List<ScheduleCourse> { courseName, teacherName, classroom, weekday,
 *          startSection, endSection, startWeek, endWeek, weekType(0全/1单/2双) }
 */
function mySchedule() {
  return request.get('/api/student/schedule', {}, { showError: false })
}

/**
 * 导入课表（覆盖式：后端按导入记录整体替换本人课表）
 * @param {String} filePath 本地临时文件路径（wx.chooseMessageFile 取得）
 * @returns ScheduleImportVO { importId, importStatus, totalCount, successCount,
 *          failCount, errorMessage, statusName }
 */
function importSchedule(filePath) {
  return request.upload('/api/student/schedule/import', filePath, { name: 'file' })
}

/** 某次导入的逐单元格错误明细（仅限本人导入记录） */
function importErrors(importId) {
  return request.get('/api/student/schedule/import/' + importId + '/errors', {}, { showError: false })
}

module.exports = { mySchedule, importSchedule, importErrors }
