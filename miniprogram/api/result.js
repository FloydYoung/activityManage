/**
 * 活动成果照片接口（复用后端现有能力）
 *
 *   GET    /api/activity/{activityId}/result/list     成果照片列表
 *   POST   /api/activity/{activityId}/result          上传成果照片（multipart，字段名 file）
 *   DELETE /api/activity/result/{id}                  删除成果照片
 *
 * 上传/删除均由后端校验活动归属、活动状态、文件类型和大小；
 * 小程序只负责选择图片、调用接口和展示结果，不复制后端规则。
 */

const request = require('../utils/request')

function list(activityId) {
  return request.get(
    '/api/activity/' + activityId + '/result/list',
    {},
    { showError: false }
  )
}

/**
 * 上传成果照片
 * @param {Number} activityId
 * @param {String} filePath wx.chooseMedia 返回的临时文件路径
 */
function upload(activityId, filePath) {
  return request.upload(
    '/api/activity/' + activityId + '/result',
    filePath,
    { name: 'file', showError: false }
  )
}

function remove(resultId) {
  return request.del(
    '/api/activity/result/' + resultId,
    {},
    { showError: false }
  )
}

module.exports = { list, upload, remove }
