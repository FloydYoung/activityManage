import request from '@/utils/request'

// ==================== 公告管理（ADMIN） ====================

export function pageAnnouncements(params) {
  return request.get('/system/announcement/page', { params })
}

export function getAnnouncement(id) {
  return request.get(`/system/announcement/${id}`)
}

export function createAnnouncement(data) {
  return request.post('/system/announcement', data)
}

export function updateAnnouncement(id, data) {
  return request.put(`/system/announcement/${id}`, data)
}

export function deleteAnnouncement(id) {
  return request.delete(`/system/announcement/${id}`)
}

export function previewAnnouncement(data) {
  return request.post('/system/announcement/preview', data)
}

export function sendAnnouncement(id) {
  return request.post(`/system/announcement/${id}/send`)
}
