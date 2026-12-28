/**
 * 公告详情页的页面内数据传递缓存。
 *
 * 后端目前没有面向接收人的“单条通知详情”接口，而通知列表接口已经返回完整
 * title/content/createTime/readStatus 等字段。列表点击公告时把该条通知放入
 * 本缓存，详情页立即展示，不再重复分页查询。
 *
 * 缓存只在内存中保存，不写入本地存储，不保存密码/Token 等认证信息。
 */

let cached = null

function put(item) {
  cached = item ? Object.assign({}, item) : null
  return cached
}

function get(id) {
  if (!cached) {
    return null
  }
  if (id !== undefined && id !== null && String(cached.id) !== String(id)) {
    return null
  }
  return cached
}

function markRead(id) {
  if (cached && String(cached.id) === String(id)) {
    cached = Object.assign({}, cached, { readStatus: 1 })
  }
  return cached
}

function clear() {
  cached = null
}

module.exports = { put, get, markRead, clear }
