/**
 * 公告详情页测试（Node 运行，不依赖微信开发者工具）
 *
 * 运行：node miniprogram/tests/notice-detail.test.js
 */

const assert = require('assert')
const fs = require('fs')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const DETAIL_ROUTE = 'pages/notice/detail/index'

const state = {
  pageCalls: [],
  pageError: null,
  pageResult: { rows: [], total: 0 },
  markCalls: [],
  markError: null,
  markImpl: null
}

const noticeApiMock = {
  page(params) {
    state.pageCalls.push(params)
    if (state.pageError) {
      return Promise.reject(state.pageError)
    }
    return Promise.resolve(state.pageResult)
  },
  markRead(id, options) {
    state.markCalls.push({ id: id, options: options })
    if (state.markImpl) {
      return state.markImpl(id)
    }
    if (state.markError) {
      return Promise.reject(state.markError)
    }
    return Promise.resolve()
  },
  unreadCount() { return Promise.resolve(0) },
  markAllRead() { return Promise.resolve() }
}

function installMock(rel, exports) {
  const file = require.resolve(path.join(ROOT, rel))
  require.cache[file] = { id: file, filename: file, loaded: true, children: [], paths: [], exports: exports }
}
installMock('api/notice.js', noticeApiMock)

const storageState = { am_token: 'test-token', am_user: null }
const navigations = []
const reLaunches = []
const toasts = []
let currentRoute = DETAIL_ROUTE
let backFails = false

global.wx = {
  getStorageSync(key) { return storageState[key] === undefined ? '' : storageState[key] },
  setStorageSync(key, value) { storageState[key] = value },
  removeStorageSync(key) { delete storageState[key] },
  showToast(options) { toasts.push(options.title) },
  navigateTo(options) { navigations.push(options.url) },
  navigateBack(options) {
    if (backFails) {
      if (options && options.fail) options.fail()
      return
    }
    if (options && options.success) options.success()
  },
  reLaunch(options) { reLaunches.push(options.url) },
  stopPullDownRefresh() {},
  showModal() {}
}
global.getCurrentPages = function () { return [{ route: currentRoute }] }

const userStore = require(path.join(ROOT, 'store', 'user'))
const storage = require(path.join(ROOT, 'utils', 'storage'))
const noticeDetailCache = require(path.join(ROOT, 'utils', 'notice-detail-cache'))
const STUDENT = { userId: 9, username: 'student', realName: '学生', roles: ['STUDENT'], mustChangePassword: false }

function useStudent() {
  storage.setToken('test-token')
  userStore.setUser(STUDENT)
}

let capturedPage = null
global.Page = function (options) { capturedPage = options }

function loadPage(rel) {
  const file = require.resolve(path.join(ROOT, rel))
  delete require.cache[file]
  capturedPage = null
  require(file)
  assert(capturedPage, '页面未注册：' + rel)
  return capturedPage
}

function instantiate(config, route) {
  const page = Object.assign({}, config)
  page.route = route
  page.data = JSON.parse(JSON.stringify(config.data))
  page.setData = function (patch, cb) {
    Object.assign(this.data, patch)
    if (cb) cb()
  }
  return page
}

function settle() {
  return new Promise(function (resolve) { setTimeout(resolve, 15) })
}

function announcement(overrides) {
  return Object.assign({
    id: 101,
    noticeType: 'ANNOUNCEMENT',
    typeLabel: '公告',
    title: '关于校园活动安排的通知',
    content: '第一段内容。\n第二段内容，包含较长的公告正文。',
    timeText: '2026-11-29 09:00',
    readStatus: 0,
    bizType: 'ANNOUNCEMENT',
    bizId: 501
  }, overrides || {})
}

function resetState() {
  state.pageCalls = []
  state.pageError = null
  state.pageResult = { rows: [], total: 0 }
  state.markCalls = []
  state.markError = null
  state.markImpl = null
  navigations.length = 0
  reLaunches.length = 0
  toasts.length = 0
  backFails = false
  currentRoute = DETAIL_ROUTE
  noticeDetailCache.clear()
  useStudent()
}

function loadDetail(id) {
  const page = instantiate(loadPage('pages/notice/detail/index.js'), DETAIL_ROUTE)
  page.onLoad({ id: String(id) })
  return page
}

async function testListClickOpensDetailAndCachesContent() {
  resetState()
  const item = announcement({ content: '第一行\n第二行\n第三行' })
  const list = instantiate(loadPage('pages/notice/index.js'), 'pages/notice/index')
  list.data.list = [item]

  list.onItemTap({ currentTarget: { dataset: { index: 0 } } })
  assert.deepStrictEqual(navigations, ['/pages/notice/detail/index?id=101'])
  assert.strictEqual(state.markCalls.length, 0, '公告应由详情页处理已读，不在列表提前标记')
  const cached = noticeDetailCache.get(101)
  assert(cached && cached.content === item.content, '列表点击应把完整公告内容传入详情页')
  console.log('PASS 点击公告进入详情并携带完整内容')
}

async function testDetailShowsFullFieldsAndLongText() {
  resetState()
  const longContent = '开头\n' + '长文本'.repeat(120) + '\n结尾'
  noticeDetailCache.put(announcement({
    readStatus: 1,
    content: longContent,
    targetDesc: '2025级学生'
  }))

  const page = loadDetail(101)
  await settle()
  assert.strictEqual(page.data.loading, false)
  assert.strictEqual(page.data.notice.title, '关于校园活动安排的通知')
  assert.strictEqual(page.data.notice.content, longContent)
  assert(page.data.notice.content.indexOf('\n') >= 0, '换行必须保留在详情数据中')
  assert.strictEqual(page.data.notice.timeText, '2026-11-29 09:00')
  assert.strictEqual(page.data.notice.targetText, '2025级学生')
  assert.strictEqual(page.data.readStatus, 1)
  assert.strictEqual(state.markCalls.length, 0, '已读公告不应重复请求标记已读')

  const wxss = fs.readFileSync(path.join(ROOT, 'pages/notice/detail/index.wxss'), 'utf8')
  assert(wxss.indexOf('white-space: pre-wrap') >= 0, '正文样式必须保留换行')
  assert(wxss.indexOf('word-break: break-word') >= 0, '正文样式必须处理长文本换行')
  console.log('PASS 详情页展示完整字段、换行与长文本样式')
}

async function testUnreadMarksReadOnOpen() {
  resetState()
  noticeDetailCache.put(announcement({ readStatus: 0 }))
  const page = loadDetail(101)
  await settle()

  assert.strictEqual(state.markCalls.length, 1)
  assert.strictEqual(state.markCalls[0].id, 101)
  assert.deepStrictEqual(state.markCalls[0].options, { showError: false })
  assert.strictEqual(page.data.readStatus, 1)
  assert.strictEqual(page.data.markingRead, false)
  assert.strictEqual(page.data.readError, '')
  assert.strictEqual(noticeDetailCache.get(101).readStatus, 1, '已读状态应同步回缓存')
  assert.deepStrictEqual(toasts, [], '详情页不应重复弹出请求层错误')
  console.log('PASS 未读公告打开后调用单条已读接口')
}

async function testMarkReadFailureKeepsUnreadAndSupportsRetry() {
  resetState()
  state.markError = new Error('网络异常，标记失败')
  noticeDetailCache.put(announcement({ readStatus: 0 }))
  const page = loadDetail(101)
  await settle()

  assert.strictEqual(state.markCalls.length, 1)
  assert.strictEqual(page.data.readStatus, 0, '失败不能伪装成已读')
  assert.strictEqual(page.data.markingRead, false)
  assert.strictEqual(page.data.readError, '网络异常，标记失败')
  assert.strictEqual(noticeDetailCache.get(101).readStatus, 0)

  state.markError = null
  page.onRetryMarkRead()
  await settle()
  assert.strictEqual(state.markCalls.length, 2)
  assert.strictEqual(page.data.readStatus, 1)
  assert.strictEqual(page.data.readError, '')
  console.log('PASS 标记已读失败保留未读状态并可重试')
}

async function testFallbackLoadAndLoadFailureRetry() {
  resetState()
  state.pageError = new Error('网络请求失败')
  const failedPage = loadDetail(202)
  await settle()
  assert.strictEqual(failedPage.data.loading, false)
  assert.strictEqual(failedPage.data.notFound, false)
  assert.strictEqual(failedPage.data.errorMessage, '网络请求失败')
  assert.strictEqual(state.pageCalls.length, 1)
  assert.strictEqual(state.pageCalls[0].noticeType, 'ANNOUNCEMENT')

  state.pageError = null
  state.pageResult = { rows: [], total: 0 }
  state.pageResult.rows = [announcement({ id: 202, readStatus: 1 })]
  state.pageResult.total = 1
  failedPage.onRetry()
  await settle()
  assert.strictEqual(state.pageCalls.length, 2)
  assert.strictEqual(failedPage.data.notice.id, 202)
  assert.strictEqual(failedPage.data.notice.content.indexOf('\n') >= 0, true)
  assert.strictEqual(failedPage.data.readStatus, 1)
  console.log('PASS 缓存未命中时分页查找公告，失败可重试')
}

async function testNotFoundState() {
  resetState()
  state.pageResult = { rows: [], total: 0 }
  const page = loadDetail(999)
  await settle()
  assert.strictEqual(page.data.loading, false)
  assert.strictEqual(page.data.notFound, true)
  assert.strictEqual(page.data.errorMessage, '公告不存在或已失效')
  assert.strictEqual(page.data.notice, null)
  console.log('PASS 公告不存在时展示明确空状态')
}

async function testBackToList() {
  resetState()
  noticeDetailCache.put(announcement({ readStatus: 1 }))
  const page = loadDetail(101)
  await settle()
  page.onBack()
  assert.strictEqual(reLaunches.length, 0)

  backFails = true
  page.onBack()
  assert.deepStrictEqual(reLaunches, ['/pages/notice/index'])
  console.log('PASS 返回公告列表，无法返回时回到通知页')
}

async function testActivityNoticeKeepsOldBehavior() {
  resetState()
  state.markError = null
  const list = instantiate(loadPage('pages/notice/index.js'), 'pages/notice/index')
  list.data.list = [{
    id: 303,
    noticeType: 'ACTIVITY_APPROVED',
    typeLabel: '审核通过',
    title: '活动审核通过',
    content: '审核通过',
    timeText: '2026-11-29 09:00',
    readStatus: 0,
    bizType: 'ACTIVITY',
    bizId: 77
  }]
  list.onItemTap({ currentTarget: { dataset: { index: 0 } } })
  await settle()
  assert.strictEqual(state.markCalls.length, 1)
  assert.deepStrictEqual(navigations, ['/pages/activity/detail/index?id=77'])
  console.log('PASS 非公告通知保持原有标记已读与活动详情跳转')
}

async function main() {
  await testListClickOpensDetailAndCachesContent()
  await testDetailShowsFullFieldsAndLongText()
  await testUnreadMarksReadOnOpen()
  await testMarkReadFailureKeepsUnreadAndSupportsRetry()
  await testFallbackLoadAndLoadFailureRetry()
  await testNotFoundState()
  await testBackToList()
  await testActivityNoticeKeepsOldBehavior()
  console.log('全部公告详情测试通过')
}

main().catch(function (err) {
  console.error('FAIL', err)
  process.exit(1)
})
