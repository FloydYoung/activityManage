/**
 * 活动负责人签到管理页面测试（Node 运行，不依赖微信开发者工具）
 *
 * 验证页面状态、请求参数、签到防重与错误展示；
 * 后端真实签到规则由 Spring Boot AttendanceTest 覆盖。
 *
 * 运行：node miniprogram/tests/owner-attendance.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const PAGE_ROUTE = 'pages/owner/attendance/index'

const apiState = {
  activityRows: [],
  activityError: null,
  listRows: [],
  listTotal: null,
  listError: null,
  listCalls: [],
  listImpl: null,
  statsData: { registered: 0, signed: 0, unsigned: 0, rate: 0 },
  statsError: null,
  statsCalls: 0,
  signError: null,
  signCalls: [],
  revokeError: null,
  revokeCalls: []
}

const activityApiMock = {
  pageActivities() {
    if (apiState.activityError) {
      return Promise.reject(apiState.activityError)
    }
    return Promise.resolve({ rows: apiState.activityRows, total: apiState.activityRows.length })
  },
  getDetail() { return Promise.resolve(null) },
  listTypes() { return Promise.resolve({ rows: [] }) },
  listResults() { return Promise.resolve([]) },
  recommend() { return Promise.resolve({ rows: [] }) }
}

const registrationApiMock = {
  pageRegistrations(activityId, params) {
    apiState.listCalls.push({ activityId: activityId, params: params })
    if (apiState.listImpl) {
      return apiState.listImpl(activityId, params)
    }
    if (apiState.listError) {
      return Promise.reject(apiState.listError)
    }
    const total = apiState.listTotal === null ? apiState.listRows.length : apiState.listTotal
    return Promise.resolve({ rows: apiState.listRows, total: total })
  },
  stats() { return Promise.resolve({}) },
  confirmPending() { return Promise.resolve() },
  cancelPending() { return Promise.resolve() },
  register() { return Promise.resolve() },
  cancel() { return Promise.resolve() },
  confirm() { return Promise.resolve() },
  my() { return Promise.resolve({}) },
  conflict() { return Promise.resolve({}) }
}

const attendanceApiMock = {
  my() { return Promise.resolve({}) },
  stats() {
    apiState.statsCalls++
    if (apiState.statsError) {
      return Promise.reject(apiState.statsError)
    }
    return Promise.resolve(apiState.statsData)
  },
  manualSignIn(activityId, registrationId) {
    apiState.signCalls.push({ activityId: activityId, registrationId: registrationId })
    if (apiState.signError) {
      return Promise.reject(apiState.signError)
    }
    return Promise.resolve()
  },
  revokeSignIn(activityId, registrationId, reason) {
    apiState.revokeCalls.push({
      activityId: activityId,
      registrationId: registrationId,
      reason: reason
    })
    if (apiState.revokeError) {
      return Promise.reject(apiState.revokeError)
    }
    return Promise.resolve()
  }
}

function installMock(relativePath, exports) {
  const file = require.resolve(path.join(ROOT, relativePath))
  require.cache[file] = {
    id: file,
    filename: file,
    loaded: true,
    children: [],
    paths: [],
    exports: exports
  }
}

installMock('api/activity.js', activityApiMock)
installMock('api/registration.js', registrationApiMock)
installMock('api/attendance.js', attendanceApiMock)

const storageState = { am_token: 'test-token', am_user: null }
const toasts = []
const modalContents = []
let modalConfirm = true

global.wx = {
  getStorageSync(key) { return storageState[key] === undefined ? '' : storageState[key] },
  setStorageSync(key, value) { storageState[key] = value },
  removeStorageSync(key) { delete storageState[key] },
  showToast(options) { toasts.push(options.title) },
  showModal(options) {
    modalContents.push({ title: options.title || '', content: options.content || '' })
    const res = { confirm: modalConfirm, cancel: !modalConfirm }
    if (options.success) options.success(res)
    if (options.complete) options.complete(res)
  },
  navigateBack() {},
  reLaunch() {},
  stopPullDownRefresh() {},
  getWindowInfo() { return { statusBarHeight: 0 } }
}
global.getCurrentPages = function () { return [{ route: PAGE_ROUTE }] }

const userStore = require(path.join(ROOT, 'store', 'user'))
const storage = require(path.join(ROOT, 'utils', 'storage'))

const OWNER = { userId: 5, username: 'owner', realName: '负责人', roles: ['ACTIVITY_OWNER'], mustChangePassword: false }
const STUDENT = { userId: 9, username: 'student', realName: '学生', roles: ['STUDENT'], mustChangePassword: false }

function useUser(user) {
  storage.setToken('test-token')
  userStore.setUser(user)
}

let capturedPage = null
global.Page = function (options) { capturedPage = options }

function loadPage(relativePath) {
  capturedPage = null
  const file = require.resolve(path.join(ROOT, relativePath))
  delete require.cache[file]
  require(file)
  assert(capturedPage, '页面未执行 Page 注册：' + relativePath)
  return capturedPage
}

function instantiate(config, route) {
  const page = Object.assign({}, config)
  page.route = route || PAGE_ROUTE
  page.data = JSON.parse(JSON.stringify(config.data))
  page.setData = function (patch, callback) {
    Object.assign(this.data, patch)
    if (callback) callback()
  }
  return page
}
function settle() { return new Promise(r => setTimeout(r, 12)) }

function activity(id, name, status) {
  return {
    id: id,
    activityName: name,
    status: status === undefined ? 3 : status,
    startTime: '2026-11-01 09:00:00',
    endTime: '2026-11-01 12:00:00',
    signupStartTime: '2026-10-01 09:00:00',
    signupEndTime: '2026-10-30 18:00:00'
  }
}
function registration(id, signed, extra) {
  return Object.assign({
    id: id,
    activityId: 101,
    studentId: 1000 + id,
    studentName: '学生' + id,
    studentNo: '2025' + id,
    majorName: '软件工程',
    gradeName: '2025级',
    className: '软件2501',
    status: 1,
    registerTime: '2026-10-20 10:00:00',
    attendanceStatus: signed,
    checkTime: signed ? '2026-11-01 09:10:00' : null
  }, extra || {})
}

function resetState() {
  apiState.activityRows = [activity(101, '签到测试活动', 3)]
  apiState.activityError = null
  apiState.listRows = [
    registration(1, false),
    registration(2, true),
    registration(3, false)
  ]
  apiState.listTotal = null
  apiState.listError = null
  apiState.listCalls = []
  apiState.listImpl = null
  apiState.statsData = { registered: 3, signed: 1, unsigned: 2, rate: 33.3 }
  apiState.statsError = null
  apiState.statsCalls = 0
  apiState.signError = null
  apiState.signCalls = []
  apiState.revokeError = null
  apiState.revokeCalls = []
  modalConfirm = true
  toasts.length = 0
  modalContents.length = 0
  useUser(OWNER)
}

async function testOwnerEntry() {
  resetState()
  const mine = instantiate(loadPage('pages/mine/index.js'), 'pages/mine/index')
  mine.render(OWNER)
  const ownerGroup = mine.data.groups.filter(g => g.key === 'owner')[0]
  const item = ownerGroup.items.filter(i => i.key === 'ownerAttendance')[0]
  assert(item && item.url === '/pages/owner/attendance/index', '“我的”签到管理入口应指向真实页面')

  const home = instantiate(loadPage('pages/home/index.js'), 'pages/home/index')
  home.renderUser(OWNER)
  const entry = home.data.quickEntries.filter(i => i.key === 'attendanceManage')[0]
  assert(entry && entry.url === '/pages/owner/attendance/index', '首页签到管理入口应指向真实页面')
  console.log('PASS 负责人入口：首页与“我的”均指向签到管理')
}

async function testStudentHidden() {
  resetState()
  useUser(STUDENT)
  const mine = instantiate(loadPage('pages/mine/index.js'), 'pages/mine/index')
  mine.render(STUDENT)
  const hasOwner = mine.data.groups.some(g => g.items.some(i => i.key === 'ownerAttendance'))
  assert.strictEqual(hasOwner, false, '学生不应看到签到管理入口')

  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.forbidden, true)
  assert(toasts.indexOf('无权访问签到管理') >= 0)
  console.log('PASS 学生入口隐藏，直达页面被拒绝')
}

async function testLoadAndStats() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.activityId, 101)
  assert.strictEqual(page.data.list.length, 3)
  assert.strictEqual(page.data.list[0].signed, false)
  assert.strictEqual(page.data.list[1].signed, true)
  assert.strictEqual(page.data.list[1].checkinText, '已签到')
  assert.strictEqual(page.data.list[1].checkTimeText.length > 0, true)
  assert.strictEqual(page.data.stats.registered, 3)
  assert.strictEqual(page.data.stats.signed, 1)
  assert.strictEqual(page.data.stats.unsigned, 2)
  assert.strictEqual(page.data.rateText, '33.3%')
  assert.strictEqual(apiState.listCalls[0].params.status, 1, '名单必须只查有效报名')
  assert.strictEqual(page.data.scopeNote.indexOf('活动尚未结束') >= 0, true)
  console.log('PASS 活动/名单/统计加载，签到状态来自后端字段')
}

async function testActivitySwitchAndFilters() {
  resetState()
  apiState.activityRows = [activity(101, '活动A', 3), activity(202, '活动B', 3)]
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  page.onActivityChange({ detail: { value: '1' } })
  await settle()
  assert.strictEqual(page.data.activityId, 202)
  assert.strictEqual(apiState.listCalls[apiState.listCalls.length - 1].activityId, 202)

  page.onAttendanceTab({ currentTarget: { dataset: { key: '0' } } })
  await settle()
  let last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.status, 1)
  assert.strictEqual(last.params.attendanceStatus, 0)

  page.onAttendanceTab({ currentTarget: { dataset: { key: '1' } } })
  await settle()
  last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.attendanceStatus, 1)

  page.onAttendanceTab({ currentTarget: { dataset: { key: 'all' } } })
  await settle()
  last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.attendanceStatus, undefined)
  console.log('PASS 活动切换与全部/未签到/已签到筛选参数')
}

async function testSearchAndEmpty() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()

  page.setData({ keyword: '学生1' })
  page.onKeywordConfirm()
  await settle()
  let last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.keyword, '学生1')

  page.setData({ keyword: '20252' })
  page.onKeywordConfirm()
  await settle()
  last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.keyword, '20252')

  apiState.listRows = []
  apiState.listTotal = 0
  page.onKeywordConfirm()
  await settle()
  assert.strictEqual(page.data.list.length, 0)
  assert.strictEqual(page.data.firstLoaded, true)
  console.log('PASS 姓名/学号搜索与搜索无结果空状态')
}

async function testPaginationAndRefresh() {
  resetState()
  const first = []
  for (let i = 1; i <= 10; i++) first.push(registration(i, false))
  const second = [registration(11, false), registration(12, true)]
  apiState.listImpl = function (activityId, params) {
    if (params.pageNum === 1) return Promise.resolve({ rows: first, total: 12 })
    return Promise.resolve({ rows: second, total: 12 })
  }
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.list.length, 10)

  page.onReachBottom()
  await settle()
  assert.strictEqual(page.data.list.length, 12)
  assert.strictEqual(page.data.finished, true)

  apiState.listImpl = null
  apiState.listRows = [registration(1, false)]
  apiState.listTotal = 1
  page.onPullDownRefresh()
  await settle()
  assert.strictEqual(page.data.pageNum, 1)
  assert.strictEqual(page.data.list.length, 1)
  console.log('PASS 分页加载与下拉刷新')
}

async function testZeroStatsAndEndedNote() {
  resetState()
  apiState.activityRows = [activity(101, '已结束签到活动', 4)]
  apiState.listRows = []
  apiState.listTotal = 0
  apiState.statsData = { registered: 0, signed: 0, unsigned: 0, rate: 0 }
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.rateText, '0%')
  assert.strictEqual(page.data.stats.unsigned, 0)
  assert.strictEqual(page.data.list.length, 0)
  assert(page.data.scopeNote.indexOf('活动已结束') >= 0)
  console.log('PASS 零有效报名显示 0%，已结束活动显示最终统计说明')
}

async function testSignSuccessAndDuplicate() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()

  page.onSignTap({ currentTarget: { dataset: { id: 1 } } })
  page.onSignTap({ currentTarget: { dataset: { id: 1 } } })
  await settle()
  assert.strictEqual(apiState.signCalls.length, 1, '同步连点只能发出一次签到请求')
  assert.strictEqual(page.data.signingId, null)
  assert(toasts.indexOf('签到成功') >= 0)

  // 已签到记录不再触发签到
  page.onSignTap({ currentTarget: { dataset: { id: 2 } } })
  await settle()
  assert.strictEqual(apiState.signCalls.length, 1, '已签到人员不能重复签到')
  console.log('PASS 签到成功、防重复点击、已签到不可再次签到')
}

async function testSignFailure() {
  resetState()
  apiState.signError = new Error('该学生已签到')
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  page.onSignTap({ currentTarget: { dataset: { id: 1 } } })
  await settle()
  assert.strictEqual(page.data.signingId, null)
  assert(modalContents.some(x => x.title === '操作失败' && x.content === '该学生已签到'))
  console.log('PASS 签到失败展示后端真实错误')
}

async function testRevokeEntryVisibility() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.list[0].canRevoke, false, '未签到不显示撤销入口')
  assert.strictEqual(page.data.list[1].canRevoke, true, '已签到且进行中的活动显示撤销入口')

  resetState()
  apiState.activityRows = [activity(101, '已结束签到活动', 4)]
  apiState.listRows = [registration(1, true), registration(2, false)]
  const endedPage = instantiate(loadPage('pages/owner/attendance/index.js'))
  endedPage.onLoad({})
  await settle()
  assert.strictEqual(endedPage.data.list[0].canRevoke, true, '后端允许活动结束后撤销签到')

  resetState()
  apiState.activityRows = [activity(101, '已取消签到活动', 5)]
  apiState.listRows = [registration(1, true)]
  const cancelledPage = instantiate(loadPage('pages/owner/attendance/index.js'))
  cancelledPage.onLoad({})
  await settle()
  assert.strictEqual(cancelledPage.data.list[0].canRevoke, false, '已取消活动不显示撤销入口')
  console.log('PASS 已签到记录显示撤销入口，未签到/已取消活动不显示')
}

async function testRevokeSuccessPreservesFilterAndRefreshes() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  page.setData({ pageNum: 2, activeAttendance: '1', keyword: '学生2' })

  page.openRevokeSignIn({ currentTarget: { dataset: { id: 2 } } })
  assert.strictEqual(page.data.revokeVisible, true)
  assert.strictEqual(page.data.revokeTarget.registrationId, 2)

  page.setData({ revokeReason: ' 误签，现场核实未到场 ' })
  const statsBefore = apiState.statsCalls
  const listBefore = apiState.listCalls.length
  page.submitRevoke()
  page.submitRevoke() // 同步连点必须被 revokeLoading 拦截
  await settle()

  assert.strictEqual(apiState.revokeCalls.length, 1, '撤销接口只能调用一次')
  assert.deepStrictEqual(apiState.revokeCalls[0], {
    activityId: 101,
    registrationId: 2,
    reason: '误签，现场核实未到场'
  })
  assert.strictEqual(page.data.revokeVisible, false)
  assert.strictEqual(page.data.revokeTarget, null)
  assert.strictEqual(page.data.revokeReason, '')
  assert.strictEqual(page.data.revokeLoading, false)
  assert(apiState.statsCalls > statsBefore, '成功后应刷新签到统计')
  assert(apiState.listCalls.length > listBefore, '成功后应刷新当前页列表')
  const last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.pageNum, 2, '应保留当前页码')
  assert.strictEqual(last.params.attendanceStatus, 1, '应保留已签到筛选')
  assert.strictEqual(last.params.keyword, '学生2', '应保留搜索条件')
  assert(toasts.indexOf('已撤销签到') >= 0)
  console.log('PASS 撤销签到成功，使用报名记录 ID，保留筛选/页码并刷新')
}

async function testRevokeFailureKeepsState() {
  resetState()
  apiState.revokeError = new Error('报名记录不存在')
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  const listBefore = apiState.listCalls.length

  page.openRevokeSignIn({ currentTarget: { dataset: { id: 2 } } })
  page.setData({ revokeReason: '误签' })
  page.submitRevoke()
  await settle()

  assert.strictEqual(page.data.revokeVisible, true, '失败时保留撤销弹窗')
  assert.strictEqual(page.data.revokeTarget.registrationId, 2)
  assert.strictEqual(page.data.revokeReason, '误签')
  assert.strictEqual(page.data.revokeLoading, false)
  assert.strictEqual(page.data.list[1].signed, true, '失败时不得提前改成未签到')
  assert.strictEqual(apiState.listCalls.length, listBefore, '失败时不应刷新成未签到列表')
  assert(modalContents.some(function (item) {
    return item.title === '操作失败' && item.content === '报名记录不存在'
  }), '必须展示后端真实错误')
  console.log('PASS 撤销签到失败保留原状态、弹窗与原因')
}

async function testRevokeReasonRequired() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  page.openRevokeSignIn({ currentTarget: { dataset: { id: 2 } } })
  page.setData({ revokeReason: '   ' })
  page.submitRevoke()
  await settle()
  assert.strictEqual(apiState.revokeCalls.length, 0, '原因为空不能调用接口')
  assert(toasts.indexOf('请填写撤销原因') >= 0)
  console.log('PASS 撤销签到原因必填')
}

async function testListErrorAndRetry() {
  resetState()
  apiState.listError = new Error('签到名单加载失败')
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.errorMessage, '签到名单加载失败')
  apiState.listError = null
  page.onRetry()
  await settle()
  assert.strictEqual(page.data.errorMessage, '')
  assert.strictEqual(page.data.list.length, 3)
  console.log('PASS 接口失败提示与重新加载')
}

async function testShowRefresh() {
  resetState()
  const page = instantiate(loadPage('pages/owner/attendance/index.js'))
  page.onLoad({})
  await settle()
  const before = apiState.listCalls.length
  page.onShow()
  await settle()
  assert(apiState.listCalls.length > before)
  console.log('PASS 页面再显示刷新')
}

async function main() {
  await testOwnerEntry()
  await testStudentHidden()
  await testLoadAndStats()
  await testActivitySwitchAndFilters()
  await testSearchAndEmpty()
  await testPaginationAndRefresh()
  await testZeroStatsAndEndedNote()
  await testSignSuccessAndDuplicate()
  await testSignFailure()
  await testRevokeEntryVisibility()
  await testRevokeSuccessPreservesFilterAndRefreshes()
  await testRevokeFailureKeepsState()
  await testRevokeReasonRequired()
  await testListErrorAndRetry()
  await testShowRefresh()
  console.log('全部负责人签到管理页面测试通过')
}

main().catch(e => { console.error('FAIL', e); process.exit(1) })
