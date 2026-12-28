// 两个 Tab 共用浏览条件。仅在内存中传递一次，不把筛选条件写进登录态。
const api = require('../api/activity')
const users = require('../store/user')
let nextQuery
let dictionary
const requests = new Map()

function identity() {
  return users.homeRole() + ':' + (users.getUser() || {}).userId
}

function openList(query) {
  const entry = { identity: identity(), query }
  nextQuery = entry
  wx.switchTab({
    url: '/pages/activity/list/index',
    fail() {
      if (nextQuery === entry) nextQuery = null
      wx.showToast({ title: '未能打开活动列表，请重试', icon: 'none' })
    }
  })
}

function takeQuery() {
  const entry = nextQuery
  nextQuery = null
  return entry && entry.identity === identity() ? entry.query : null
}

function recent(keyword) {
  const user = users.getUser()
  if (!user || !user.userId) return []
  const key = 'activity-search:' + user.userId
  try {
    if (keyword === '') {
      wx.removeStorageSync(key)
      return []
    }
    const data = wx.getStorageSync(key)
    const list = Array.isArray(data) ? data : []
    if (!keyword) return list
    const next = [keyword, ...list.filter(word => word !== keyword)].slice(0, 6)
    wx.setStorageSync(key, next)
    return next
  } catch (e) {
    return []
  }
}

function types(refresh) {
  const key = identity()
  if (!dictionary || dictionary.key !== key || (!dictionary.pending && (refresh || dictionary.until < Date.now()))) {
    const entry = { key, pending: true }
    entry.request = api.listTypes().then(res => {
      entry.pending = false
      entry.until = Date.now() + 300000
      return (res.rows || []).map(t => ({ id: t.id, typeName: t.typeName }))
    }).catch(err => {
      if (dictionary === entry) dictionary = null
      throw err
    })
    dictionary = entry
  }
  return dictionary.request
}

// 学生分页含取消记录。翻页按原始行数判断，不能用过滤后的数量对比 total。
async function visiblePage(params, student, current) {
  const query = { ...params }
  while (current()) {
    const key = identity() + JSON.stringify(query)
    if (!requests.has(key)) {
      requests.set(key, api.pageActivities({ ...query }).finally(() => requests.delete(key)))
    }
    const result = await requests.get(key)
    const rows = result.rows || []
    const visible = student ? rows.filter(row => row.status !== 5 && !row.cancelReason) : rows
    const finished = !rows.length || query.pageNum * query.pageSize >= result.total || rows.length < query.pageSize
    if (visible.length || finished) return { rows: visible, pageNum: query.pageNum, finished, total: result.total }
    query.pageNum++
  }
}

module.exports = { openList, takeQuery, recent, types, visiblePage }
