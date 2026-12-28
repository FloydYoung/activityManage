/**
 * 站内通知接口（所有已登录角色，后端仅返回当前用户自己的通知）
 *
 *   GET /api/notice/page           分页（readStatus: null=全部, 0=未读, 1=已读）
 *   GET /api/notice/unread-count   未读数
 *   PUT /api/notice/{id}/read      标记单条已读（后端校验接收人）
 *   PUT /api/notice/read-all       全部已读
 */

const request = require('../utils/request')

function page(params) {
  return request.get('/api/notice/page', params || {}, { showError: false })
}

function unreadCount() {
  return request.get('/api/notice/unread-count', {}, { showError: false })
}

/**
 * 标记单条已读。
 * @param {Number} id 通知 ID
 * @param {Object} options request 选项；详情页用 { showError: false } 自行展示错误
 */
function markRead(id, options) {
  return request.put(
    '/api/notice/' + id + '/read',
    {},
    Object.assign({ showError: true }, options || {})
  )
}

function markAllRead() {
  return request.put('/api/notice/read-all', {})
}

module.exports = { page, unreadCount, markRead, markAllRead }
