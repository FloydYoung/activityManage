/**
 * 活动负责人报名管理页面测试（Node 运行，不依赖微信开发者工具）
 *
 * 仅验证小程序页面的状态管理、筛选参数、操作防重和错误展示；
 * 后端真实权限/业务规则由现有 Spring Boot 测试覆盖，这里不声称真实联调。
 *
 * 运行：node miniprogram/tests/owner-registration.test.js
 */

const assert = require('assert')
const fs = require('fs')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const PAGE_ROUTE = 'pages/owner/registration/index'

// ---------- 可控的接口 Mock ----------

const apiState = {
  activityRows: [],
  activityError: null,
  listRows: [],
  listTotal: null,
  listError: null,
  listCalls: [],
  listImpl: null,
  statsData: { total: 0, registered: 0, pending: 0, cancelled: 0 },
  statsError: null,
  statsCalls: 0,
  confirmError: null,
  confirmCalls: [],
  cancelError: null,
  cancelCalls: [],
  cancelValidError: null,
  cancelValidCalls: []
}

const activityApiMock = {
  pageActivities(params) {
    if (apiState.activityError) {
      return Promise.reject(apiState.activityError)
    }
    return Promise.resolve({
      rows: apiState.activityRows,
      total: apiState.activityRows.length,
      _params: params
    })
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
  stats() {
    apiState.statsCalls++
    if (apiState.statsError) {
      return Promise.reject(apiState.statsError)
    }
    return Promise.resolve(apiState.statsData)
  },
  confirmPending(activityId, registrationId) {
    apiState.confirmCalls.push({ activityId: activityId, registrationId: registrationId })
    if (apiState.confirmError) {
      return Promise.reject(apiState.confirmError)
    }
    return Promise.resolve()
  },
  cancelPending(activityId, registrationId, reason) {
    apiState.cancelCalls.push({ activityId: activityId, registrationId: registrationId, reason: reason })
    if (apiState.cancelError) {
      return Promise.reject(apiState.cancelError)
    }
    return Promise.resolve()
  },
  cancelByManager(activityId, registrationId, reason) {
    apiState.cancelValidCalls.push({
      activityId: activityId,
      registrationId: registrationId,
      reason: reason
    })
    if (apiState.cancelValidError) {
      return Promise.reject(apiState.cancelValidError)
    }
    return Promise.resolve()
  },
  register() { return Promise.resolve() },
  cancel() { return Promise.resolve() },
  confirm() { return Promise.resolve() },
  my() { return Promise.resolve({}) },
  conflict() { return Promise.resolve({}) }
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

// ---------- wx / Page 运行环境 ----------

const storageState = { am_token: 'test-token', am_user: null }
const toasts = []
const navigations = []
let modalConfirm = true
let modalContent = ''
const modalContents = []

global.wx = {
  getStorageSync(key) {
    return storageState[key] === undefined ? '' : storageState[key]
  },
  setStorageSync(key, value) {
    storageState[key] = value
  },
  removeStorageSync(key) {
    delete storageState[key]
  },
  showToast(options) {
    toasts.push(options.title)
  },
  showModal(options) {
    modalContent = options.content || ''
    modalContents.push({ title: options.title || '', content: options.content || '' })
    const res = { confirm: modalConfirm, cancel: !modalConfirm }
    if (options.success) {
      options.success(res)
    }
    if (options.complete) {
      options.complete(res)
    }
  },
  navigateBack(options) {
    navigations.push('back')
    if (options && options.fail && false) {
      options.fail()
    }
  },
  reLaunch(options) {
    navigations.push(options.url)
  },
  stopPullDownRefresh() {},
  getWindowInfo() {
    return { statusBarHeight: 0 }
  }
}

global.getCurrentPages = function () {
  return [{ route: PAGE_ROUTE }]
}

const userStore = require(path.join(ROOT, 'store', 'user'))
const storage = require(path.join(ROOT, 'utils', 'storage'))

const OWNER = {
  userId: 5,
  username: 'owner',
  realName: '负责人',
  roles: ['ACTIVITY_OWNER'],
  mustChangePassword: false
}
const STUDENT = {
  userId: 9,
  username: 'student',
  realName: '学生',
  roles: ['STUDENT'],
  mustChangePassword: false
}

function useUser(user) {
  storage.setToken('test-token')
  userStore.setUser(user)
}

let capturedPage = null
global.Page = function (options) {
  capturedPage = options
}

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
    if (callback) {
      callback()
    }
  }
  return page
}

function settle() {
  return new Promise(function (resolve) {
    setTimeout(resolve, 12)
  })
}

function activity(id, name, status) {
  return {
    id: id,
    activityName: name,
    status: status === undefined ? 3 : status,
    typeName: '志愿服务',
    startTime: '2026-11-01 09:00:00',
    endTime: '2026-11-01 12:00:00',
    signupStartTime: '2026-10-01 09:00:00',
    signupEndTime: '2026-10-30 18:00:00'
  }
}

/** 使用未结束活动，专门验证已报名取消入口；不影响其他用例的展示字段 */
function useFutureActivity() {
  apiState.activityRows = [Object.assign(activity(101, '迎新志愿活动', 3), {
    endTime: '2099-12-31 12:00:00'
  })]
}

function registration(id, status, extra) {
  return Object.assign({
    id: id,
    activityId: 101,
    studentId: 1000 + id,
    studentName: '学生' + id,
    studentNo: '2025' + id,
    majorName: '软件工程',
    gradeName: '2025级',
    className: '软件2501',
    status: status,
    registerTime: '2026-10-20 10:00:00',
    confirmTime: null,
    cancelTime: null,
    cancelReason: null,
    checkTime: null,
    attendanceStatus: false
  }, extra || {})
}

function resetState() {
  apiState.activityRows = [activity(101, '迎新志愿活动', 3)]
  apiState.activityError = null
  apiState.listRows = [registration(1, 1), registration(2, 2), registration(3, 0)]
  apiState.listTotal = null
  apiState.listError = null
  apiState.listCalls = []
  apiState.listImpl = null
  apiState.statsData = { total: 3, registered: 1, pending: 1, cancelled: 1 }
  apiState.statsError = null
  apiState.statsCalls = 0
  apiState.confirmError = null
  apiState.confirmCalls = []
  apiState.cancelError = null
  apiState.cancelCalls = []
  apiState.cancelValidError = null
  apiState.cancelValidCalls = []
  modalConfirm = true
  modalContent = ''
  modalContents.length = 0
  toasts.length = 0
  navigations.length = 0
  useUser(OWNER)
}

// ---------- 用例 ----------

async function testOwnerEntry() {
  resetState()
  const mine = instantiate(loadPage('pages/mine/index.js'), 'pages/mine/index')
  mine.render(OWNER)
  const ownerGroup = mine.data.groups.filter(function (group) {
    return group.key === 'owner'
  })[0]
  assert(ownerGroup, '负责人分组应存在')
  const item = ownerGroup.items.filter(function (row) {
    return row.key === 'ownerRegistration'
  })[0]
  assert(item && item.url === '/pages/owner/registration/index', '“我的”页报名管理入口应指向真实页面')

  const home = instantiate(loadPage('pages/home/index.js'), 'pages/home/index')
  home.renderUser(OWNER)
  const entry = home.data.quickEntries.filter(function (row) {
    return row.key === 'registrationManage'
  })[0]
  assert(entry && entry.url === '/pages/owner/registration/index', '首页报名管理快捷入口应指向真实页面')
  console.log('PASS 负责人入口：我的页与首页均指向报名管理')
}

async function testStudentHidden() {
  resetState()
  useUser(STUDENT)
  const mine = instantiate(loadPage('pages/mine/index.js'), 'pages/mine/index')
  mine.render(STUDENT)
  const hasOwner = mine.data.groups.some(function (group) {
    return group.items.some(function (row) {
      return row.key === 'ownerRegistration'
    })
  })
  assert.strictEqual(hasOwner, false, '学生不应看到报名管理入口')

  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.forbidden, true, '学生直达页面应被前端拒绝展示')
  assert(toasts.indexOf('无权访问报名管理') >= 0, '学生直达页面应提示无权限')
  console.log('PASS 学生身份：入口隐藏，直达页面被拒绝')
}

async function testNormalListAndMapping() {
  resetState()
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()

  assert.strictEqual(page.data.activityId, 101)
  assert.strictEqual(page.data.list.length, 3)
  assert.strictEqual(page.data.total, 3)
  assert.strictEqual(page.data.list[0].statusText, '已报名')
  assert.strictEqual(page.data.list[1].statusText, '待确认')
  assert.strictEqual(page.data.list[2].statusText, '已取消')
  assert.strictEqual(page.data.list[0].checkinText, '未签到')
  assert.strictEqual(page.data.list[0].activityName, '迎新志愿活动')
  assert.strictEqual(page.data.list[0].majorClassText, '软件工程 · 软件2501')
  assert.strictEqual(page.data.stats.pending, 1)
  assert.strictEqual(apiState.listCalls[0].params.status, undefined, '全部状态不应传 status')
  console.log('PASS 列表加载与字段映射：状态、签到、活动、专业班级、统计')
}

async function testActivitySwitch() {
  resetState()
  apiState.activityRows = [
    activity(101, '迎新志愿活动', 3),
    activity(202, '程序设计竞赛', 2)
  ]
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.activityId, 101)

  page.onActivityChange({ detail: { value: '1' } })
  await settle()
  assert.strictEqual(page.data.activityId, 202)
  assert.strictEqual(page.data.activityName, '程序设计竞赛')
  const last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.activityId, 202, '切换活动后只查询新活动')
  assert.strictEqual(page.data.list[0].activityName, '程序设计竞赛')
  console.log('PASS 活动切换：只查询负责人所选活动')
}

async function testStatusAndKeywordFilters() {
  resetState()
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()

  page.onStatusTap({ currentTarget: { dataset: { key: '2' } } })
  await settle()
  let last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.status, 2)

  page.onStatusTap({ currentTarget: { dataset: { key: '0' } } })
  await settle()
  last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.status, 0)

  page.onStatusTap({ currentTarget: { dataset: { key: '1' } } })
  await settle()
  last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.status, 1)

  page.setData({ keyword: '2025001' })
  page.onKeywordConfirm()
  await settle()
  last = apiState.listCalls[apiState.listCalls.length - 1]
  assert.strictEqual(last.params.keyword, '2025001')
  assert.strictEqual(page.data.pageNum, 1)
  console.log('PASS 状态筛选（待确认/已取消/已报名）与关键词搜索参数')
}

async function testEmptyAndErrorRetry() {
  resetState()
  apiState.listRows = []
  apiState.listTotal = 0
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.list.length, 0)
  assert.strictEqual(page.data.firstLoaded, true)

  resetState()
  apiState.listError = new Error('报名名单加载失败')
  const errorPage = instantiate(loadPage('pages/owner/registration/index.js'))
  errorPage.onLoad({})
  await settle()
  assert.strictEqual(errorPage.data.errorMessage, '报名名单加载失败')

  apiState.listError = null
  errorPage.onRetry()
  await settle()
  assert.strictEqual(errorPage.data.errorMessage, '')
  assert.strictEqual(errorPage.data.list.length, 3)
  console.log('PASS 空数据展示、接口失败提示与重新加载')
}

async function testPagination() {
  resetState()
  const firstPage = []
  for (let i = 1; i <= 10; i++) {
    firstPage.push(registration(i, 1))
  }
  const secondPage = [registration(11, 1), registration(12, 1)]
  apiState.listImpl = function (activityId, params) {
    if (params.pageNum === 1) {
      return Promise.resolve({ rows: firstPage, total: 12 })
    }
    return Promise.resolve({ rows: secondPage, total: 12 })
  }
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.list.length, 10)
  assert.strictEqual(page.data.finished, false)

  page.onReachBottom()
  await settle()
  assert.strictEqual(page.data.list.length, 12)
  assert.strictEqual(page.data.finished, true)
  console.log('PASS 触底分页加载与 finished 判断')
}

async function testDetail() {
  resetState()
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()

  page.onRecordTap({ currentTarget: { dataset: { id: 2 } } })
  assert.strictEqual(page.data.detailVisible, true)
  assert.strictEqual(page.data.detail.studentName, '学生2')
  assert.strictEqual(page.data.detail.statusText, '待确认')
  assert.strictEqual(page.data.detail.majorName, '软件工程')
  assert.strictEqual(page.data.detail.className, '软件2501')
  assert.strictEqual(page.data.detail.pending, true)
  console.log('PASS 报名详情展示真实字段与待确认操作状态')
}

async function testConfirmSuccessAndDuplicateGuard() {
  resetState()
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  page.onRecordTap({ currentTarget: { dataset: { id: 2 } } })
  const callsBefore = apiState.listCalls.length

  page.onConfirmPending()
  page.onConfirmPending() // 同步连点：第二次必须被 actionLoading 拦截
  await settle()

  assert.strictEqual(apiState.confirmCalls.length, 1, '确认接口只能调用一次')
  assert.strictEqual(modalContent.indexOf('学生2') >= 0, true)
  assert.strictEqual(page.data.detailVisible, false)
  assert.strictEqual(page.data.actionLoading, false)
  assert(apiState.listCalls.length > callsBefore, '操作成功后应刷新列表')
  assert(toasts.indexOf('已确认参加') >= 0)
  console.log('PASS 待确认报名确认成功、按钮防重与成功后刷新')
}

async function testConfirmFailureShowsBackendMessage() {
  resetState()
  apiState.confirmError = new Error('活动已结束，无法确认参加')
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  page.onRecordTap({ currentTarget: { dataset: { id: 2 } } })

  page.onConfirmPending()
  await settle()
  assert.strictEqual(page.data.actionLoading, false)
  assert.strictEqual(page.data.detailVisible, true)
  assert(modalContents.some(function (item) {
    return item.title === '操作失败' && item.content === '活动已结束，无法确认参加'
  }), '必须展示后端真实错误')
  console.log('PASS 待确认确认失败：展示后端真实错误并保持详情')
}

async function testCancelPending() {
  resetState()
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  page.onRecordTap({ currentTarget: { dataset: { id: 2 } } })

  page.openCancelPending()
  assert.strictEqual(page.data.cancelVisible, true)
  page.setData({ cancelReason: ' 学生申请退出 ' })
  page.submitCancelPending()
  await settle()
  assert.strictEqual(apiState.cancelCalls.length, 1)
  assert.strictEqual(apiState.cancelCalls[0].reason, '学生申请退出')
  assert.strictEqual(page.data.cancelVisible, false)
  assert.strictEqual(page.data.detailVisible, false)
  assert(toasts.indexOf('已取消报名') >= 0)

  resetState()
  const emptyPage = instantiate(loadPage('pages/owner/registration/index.js'))
  emptyPage.onLoad({})
  await settle()
  emptyPage.onRecordTap({ currentTarget: { dataset: { id: 2 } } })
  emptyPage.openCancelPending()
  emptyPage.submitCancelPending()
  await settle()
  assert.strictEqual(apiState.cancelCalls.length, 0, '原因为空不能调用接口')
  assert(toasts.indexOf('请填写取消原因') >= 0)

  resetState()
  apiState.cancelError = new Error('活动已取消，无法代取消待确认报名')
  const failPage = instantiate(loadPage('pages/owner/registration/index.js'))
  failPage.onLoad({})
  await settle()
  failPage.onRecordTap({ currentTarget: { dataset: { id: 2 } } })
  failPage.openCancelPending()
  failPage.setData({ cancelReason: '学生退出' })
  failPage.submitCancelPending()
  await settle()
  assert.strictEqual(failPage.data.actionLoading, false)
  assert.strictEqual(failPage.data.cancelVisible, true, '失败时保留取消弹窗以便修正/重试')
  assert(modalContents.some(function (item) {
    return item.title === '操作失败' && item.content === '活动已取消，无法代取消待确认报名'
  }))
  console.log('PASS 取消待确认：原因必填、成功刷新、失败展示后端错误')
}

async function testValidCancelEntryVisibility() {
  resetState()
  useFutureActivity()
  apiState.listRows = [
    registration(1, 1),
    registration(2, 2),
    registration(3, 0),
    registration(4, 1, { attendanceStatus: true, checkTime: '2026-11-01 09:30:00' })
  ]
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()

  const byId = {}
  page.data.list.forEach(function (row) { byId[row.id] = row })
  assert.strictEqual(byId[1].canCancel, true, '已确认未签到应显示取消入口')
  assert.strictEqual(byId[2].canCancel, false, '待确认不应显示已报名取消入口')
  assert.strictEqual(byId[3].canCancel, false, '已取消不应显示取消入口')
  assert.strictEqual(byId[4].canCancel, false, '已签到不应显示取消入口')
  assert(byId[4].cancelBlockedText.indexOf('已签到') >= 0)

  page.onRecordTap({ currentTarget: { dataset: { id: 1 } } })
  assert.strictEqual(page.data.detail.canCancel, true)
  page.closeDetail()
  page.onRecordTap({ currentTarget: { dataset: { id: 4 } } })
  assert.strictEqual(page.data.detail.canCancel, false)
  assert(page.data.detail.cancelBlockedText.indexOf('已签到') >= 0)

  // 活动结束后同样不显示入口
  resetState()
  apiState.activityRows = [Object.assign(activity(101, '已结束活动', 4), {
    endTime: '2026-11-01 12:00:00'
  })]
  apiState.listRows = [registration(1, 1)]
  const endedPage = instantiate(loadPage('pages/owner/registration/index.js'))
  endedPage.onLoad({})
  await settle()
  assert.strictEqual(endedPage.data.list[0].canCancel, false)
  assert(endedPage.data.list[0].cancelBlockedText.indexOf('已结束') >= 0)
  console.log('PASS 已确认报名显示取消入口，待确认/已取消/已签到/已结束不显示')
}

async function testValidCancelSuccessAndRefresh() {
  resetState()
  useFutureActivity()
  apiState.listRows = [registration(1, 1), registration(2, 2)]
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()

  page.openCancelValid({ currentTarget: { dataset: { id: 1 } } })
  assert.strictEqual(page.data.validCancelVisible, true)
  assert.strictEqual(page.data.validCancelTarget.id, 1)

  const wxml = fs.readFileSync(path.join(ROOT, 'pages/owner/registration/index.wxml'), 'utf8')
  assert(wxml.indexOf('取消后将释放活动名额') >= 0, '二次确认必须提示取消后果')

  page.setData({ validCancelReason: ' 学生申请退出 ' })
  const statsBefore = apiState.statsCalls
  const listBefore = apiState.listCalls.length
  page.submitCancelValid()
  page.submitCancelValid() // 同步连点必须被 validCancelLoading 拦截
  await settle()

  assert.strictEqual(apiState.cancelValidCalls.length, 1, '取消接口只能调用一次')
  assert.deepStrictEqual(apiState.cancelValidCalls[0], {
    activityId: 101,
    registrationId: 1,
    reason: '学生申请退出'
  })
  assert.strictEqual(page.data.validCancelVisible, false)
  assert.strictEqual(page.data.validCancelTarget, null)
  assert.strictEqual(page.data.validCancelReason, '')
  assert.strictEqual(page.data.detailVisible, false)
  assert(apiState.statsCalls > statsBefore, '成功后应刷新统计')
  assert(apiState.listCalls.length > listBefore, '成功后应刷新列表')
  assert(toasts.indexOf('已取消报名') >= 0)
  console.log('PASS 已确认报名取消成功，参数正确并刷新列表与统计')
}

async function testValidCancelFailureKeepsState() {
  resetState()
  useFutureActivity()
  apiState.listRows = [registration(1, 1)]
  apiState.cancelValidError = new Error('该学生已签到，请先撤销签到')
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  const listBefore = apiState.listCalls.length

  page.openCancelValid({ currentTarget: { dataset: { id: 1 } } })
  page.setData({ validCancelReason: '学生退出' })
  page.submitCancelValid()
  await settle()

  assert.strictEqual(page.data.validCancelVisible, true, '失败时保留取消弹窗')
  assert.strictEqual(page.data.validCancelTarget.id, 1)
  assert.strictEqual(page.data.validCancelReason, '学生退出')
  assert.strictEqual(page.data.validCancelLoading, false)
  assert.strictEqual(page.data.list[0].status, 1, '失败时不得把记录提前标记为已取消')
  assert.strictEqual(apiState.listCalls.length, listBefore, '失败时不应刷新列表为已取消')
  assert(modalContents.some(function (item) {
    return item.title === '操作失败' && item.content === '该学生已签到，请先撤销签到'
  }), '必须展示后端真实错误')
  console.log('PASS 取消失败保留原报名状态、弹窗与原因')
}

async function testValidCancelReasonValidation() {
  resetState()
  useFutureActivity()
  apiState.listRows = [registration(1, 1)]
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  page.openCancelValid({ currentTarget: { dataset: { id: 1 } } })

  page.submitCancelValid()
  await settle()
  assert.strictEqual(apiState.cancelValidCalls.length, 0, '原因为空不能调用接口')
  assert(toasts.indexOf('请填写取消原因') >= 0)

  page.setData({ validCancelReason: '原'.repeat(501) })
  page.submitCancelValid()
  await settle()
  assert.strictEqual(apiState.cancelValidCalls.length, 0, '原因超过500字不能调用接口')
  assert(toasts.indexOf('取消原因不能超过500字') >= 0)
  console.log('PASS 已确认报名取消原因必填且限制500字')
}

async function testShowRefresh() {
  resetState()
  const page = instantiate(loadPage('pages/owner/registration/index.js'))
  page.onLoad({})
  await settle()
  const before = apiState.listCalls.length
  page.onShow()
  await settle()
  assert(apiState.listCalls.length > before, '页面返回/再显示后应刷新报名列表')
  console.log('PASS 页面再显示刷新')
}

async function main() {
  await testOwnerEntry()
  await testStudentHidden()
  await testNormalListAndMapping()
  await testActivitySwitch()
  await testStatusAndKeywordFilters()
  await testEmptyAndErrorRetry()
  await testPagination()
  await testDetail()
  await testConfirmSuccessAndDuplicateGuard()
  await testConfirmFailureShowsBackendMessage()
  await testCancelPending()
  await testValidCancelEntryVisibility()
  await testValidCancelSuccessAndRefresh()
  await testValidCancelFailureKeepsState()
  await testValidCancelReasonValidation()
  await testShowRefresh()
  console.log('全部负责人报名管理页面测试通过')
}

main().catch(function (err) {
  console.error('FAIL', err)
  process.exit(1)
})
