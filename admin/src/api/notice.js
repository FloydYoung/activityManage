import request from '@/utils/request'

// ==================== 站内通知（仅当前用户自己的通知） ====================

/** 通知分页：readStatus 为 null 表示全部，0=未读，1=已读 */
export function pageNotices(params) {
  return request.get('/notice/page', { params })
}

/** 未读通知数 */
export function getUnreadCount() {
  return request.get('/notice/unread-count')
}

/** 标记单条通知已读（后端校验接收人） */
export function markNoticeRead(id) {
  return request.put(`/notice/${id}/read`)
}

/** 标记全部通知已读 */
export function markAllNoticesRead() {
  return request.put('/notice/read-all')
}
