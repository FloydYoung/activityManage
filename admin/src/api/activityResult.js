import request from '@/utils/request'

// ==================== 活动成果照片 ====================

/** 上传成果照片（multipart/form-data） */
export function uploadActivityResult(activityId, formData) {
  return request.post(`/activity/${activityId}/result`, formData)
}

/** 查询成果照片列表 */
export function listActivityResults(activityId) {
  return request.get(`/activity/${activityId}/result/list`)
}

/** 删除成果照片 */
export function deleteActivityResult(id) {
  return request.delete(`/activity/result/${id}`)
}
