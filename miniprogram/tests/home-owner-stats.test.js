/**
 * 负责人首页数据概览测试（Node 运行，不依赖微信开发者工具）
 *
 * 运行：node miniprogram/tests/home-owner-stats.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const PAGE_ROUTE = 'pages/home/index'

const state = {
  dashboardCalls: 0,
  dashboardRequests: [],
  dashboardResult: { scope: 'MINE', totalActivities: 7, currentRegistrations: 12, pendingRegistrations: 4 },
  dashboardError: null,
  dashboardImpl: null,
  activityCalls: 0,
  recommendCalls: 0,
  upcomingCalls: 0,
  activityError: null,
  recommendResult: { rows: [], total: 0 }
}

/**
 * 不 Mock api/dashboard.js，而是 Mock utils/request.js，
 * 用来验证页面最终确实通过统一请求层调用 GET /api/dashboard/stats。
 */
const requestMock = {
  get(url, data, options) {
    state.dashboardRequests.push({ url: url, data: data, options: options })
    if (url !== '/api/dashboard/stats') {
      return Promise.reject(new Error('未预期请求：' + url))
    }
    state.dashboardCalls += 1
    if (state.dashboardImpl) {
      return state.dashboardImpl()
    }
    if (state.dashboardError) {
      return Promise.reject(state.dashboardError)
    }
    return Promise.resolve(state.dashboardResult)
  },
  post() { return Promise.reject(new Error('未预期 POST')) },
  put() { return Promise.reject(new Error('未预期 PUT')) },
  del() { return Promise.reject(new Error('未预期 DELETE')) },
  upload() { return Promise.reject(new Error('未预期上传')) }
}

const activityApiMock = {
  pageActivities() {
    state.activityCalls += 1
    if (state.activityError) {
      return Promise.reject(state.activityError)
    }
    return Promise.resolve({ rows: [], total: 0 })
  },
  recommend() {
    state.recommendCalls += 1
    return Promise.resolve(state.recommendResult)
  },
  getDetail() { return Promise.resolve(null) },
  listTypes() { return Promise.resolve({ rows: [] }) },
  listResults() { return Promise.resolve([]) }
}

const studentApiMock = {
  myActivities() {
    state.upcomingCalls += 1
    return Promise.resolve({ rows: [], total: 0 })
  }
}

function installMock(rel, exports) {
  const file = require.resolve(path.join(ROOT, rel))
  require.cache[file] = { id: file, filename: file, loaded: true, children: [], paths: [], exports: exports }
}
installMock('utils/request.js', requestMock)
installMock('api/activity.js', activityApiMock)
installMock('api/student.js', studentApiMock)

const storageState = { am_token: 'test-token', am_user: null }
const toasts = []

global.wx = {
  getStorageSync(key) { return storageState[key] === undefined ? '' : storageState[key] },
  setStorageSync(key, value) { storageState[key] = value },
  removeStorageSync(key) { delete storageState[key] },
  showToast(options) { toasts.push(options.title) },
  reLaunch() {},
  switchTab() {},
  navigateTo() {},
  pageScrollTo() {},
  stopPullDownRefresh() {}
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

function loadHomePage() {
  const file = require.resolve(path.join(ROOT, 'pages/home/index.js'))
  delete require.cache[file]
  capturedPage = null
  require(file)
  assert(capturedPage, '首页未注册')
  return capturedPage
}

function instantiate(config) {
  const page = Object.assign({}, config)
  page.route = PAGE_ROUTE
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

function deferred() {
  let resolve
  let reject
  const promise = new Promise(function (res, rej) {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

function resetState() {
  state.dashboardCalls = 0
  state.dashboardRequests = []
  state.dashboardResult = { scope: 'MINE', totalActivities: 7, currentRegistrations: 12, pendingRegistrations: 4 }
  state.dashboardError = null
  state.dashboardImpl = null
  state.activityCalls = 0
  state.recommendCalls = 0
  state.upcomingCalls = 0
  state.activityError = null
  state.recommendResult = { rows: [], total: 0 }
  toasts.length = 0
}

function statValues(page) {
  return page.data.ownerStats.map(function (item) { return item.value })
}

async function testOwnerUsesRealStatsAndMapsFields() {
  resetState()
  useUser(OWNER)
  const page = instantiate(loadHomePage())
  page.renderUser(OWNER)

  // 请求前不得出现固定占位数字
  assert.strictEqual(page.data.ownerStats.length, 0)
  assert.strictEqual(page.data.ownerStatsLoaded, false)

  page.loadData()
  assert.strictEqual(page.data.ownerStatsLoading, true)
  assert.strictEqual(page.data.ownerStats.length, 0, '加载中不得先展示 Mock 数字')

  await settle()
  assert.strictEqual(state.dashboardCalls, 1)
  assert.strictEqual(state.dashboardRequests.length, 1)
  assert.strictEqual(state.dashboardRequests[0].url, '/api/dashboard/stats')
  assert.strictEqual(state.dashboardRequests[0].options.showError, false)
  assert.deepStrictEqual(state.dashboardRequests[0].data, {})
  assert.strictEqual(state.recommendCalls, 0, '负责人首页不应请求学生推荐接口')
  assert.strictEqual(state.upcomingCalls, 0, '负责人首页不应请求学生即将开始接口')
  assert.strictEqual(state.activityCalls, 1, '负责人仍加载“我的活动”')
  assert.strictEqual(page.data.ownerStatsLoaded, true)
  assert.strictEqual(page.data.ownerStatsError, '')
  assert.deepStrictEqual(statValues(page), ['7', '12', '4'])
  assert.deepStrictEqual(page.data.ownerStats.map(function (item) { return item.label }),
    ['我的活动', '报名人数', '待处理'])
  assert.deepStrictEqual(page.data.ownerStats.map(function (item) { return item.unit }),
    ['个', '人', '项'])

  // 再次渲染用户信息不能覆盖已经加载的真实统计
  page.renderUser(OWNER)
  assert.deepStrictEqual(statValues(page), ['7', '12', '4'])
  console.log('PASS 负责人调用真实统计接口并正确映射三个字段')
}

async function testZeroAndMissingFields() {
  resetState()
  useUser(OWNER)
  state.dashboardResult = { scope: 'MINE', totalActivities: 0, currentRegistrations: 0, pendingRegistrations: 0 }
  const zeroPage = instantiate(loadHomePage())
  zeroPage.renderUser(OWNER)
  zeroPage.loadData()
  await settle()
  assert.deepStrictEqual(statValues(zeroPage), ['0', '0', '0'], '0 值必须正常展示')
  assert.strictEqual(zeroPage.data.ownerStatsError, '')

  resetState()
  useUser(OWNER)
  state.dashboardResult = {
    scope: 'MINE',
    totalActivities: null,
    currentRegistrations: 12,
    pendingRegistrations: undefined
  }
  const partialPage = instantiate(loadHomePage())
  partialPage.renderUser(OWNER)
  partialPage.loadData()
  await settle()
  assert.deepStrictEqual(statValues(partialPage), ['—', '12', '—'])
  assert.strictEqual(partialPage.data.ownerStatsError, '')
  assert(statValues(partialPage).every(function (value) {
    return value !== 'undefined' && value !== 'NaN'
  }))

  resetState()
  useUser(OWNER)
  state.dashboardResult = { scope: 'MINE' }
  const emptyPage = instantiate(loadHomePage())
  emptyPage.renderUser(OWNER)
  emptyPage.loadData()
  await settle()
  assert.strictEqual(emptyPage.data.ownerStats.length, 0)
  assert.strictEqual(emptyPage.data.ownerStatsError, '统计数据格式异常')
  assert.strictEqual(emptyPage.data.ownerStatsLoaded, false)
  console.log('PASS 0 值、null/缺失字段不会产生 undefined 或 NaN')
}

async function testFailureAndRetry() {
  resetState()
  useUser(OWNER)
  state.dashboardError = new Error('统计服务不可用')
  const page = instantiate(loadHomePage())
  page.renderUser(OWNER)
  page.loadData()
  await settle()

  assert.strictEqual(page.data.ownerStatsLoaded, false)
  assert.strictEqual(page.data.ownerStatsError, '统计服务不可用')
  assert.strictEqual(page.data.ownerStats.length, 0, '失败不能伪装成 0')

  state.dashboardError = null
  state.dashboardResult = { scope: 'MINE', totalActivities: 1, currentRegistrations: 2, pendingRegistrations: 3 }
  page.onRetryOwnerStats()
  await settle()
  assert.strictEqual(state.dashboardCalls, 2)
  assert.strictEqual(page.data.ownerStatsLoaded, true)
  assert.strictEqual(page.data.ownerStatsError, '')
  assert.deepStrictEqual(statValues(page), ['1', '2', '3'])
  console.log('PASS 统计失败展示错误，重试后恢复真实数据')
}

async function testRefreshFailureKeepsOldDataAndMarksStale() {
  resetState()
  useUser(OWNER)
  const page = instantiate(loadHomePage())
  page.renderUser(OWNER)
  page.loadData()
  await settle()
  assert.deepStrictEqual(statValues(page), ['7', '12', '4'])

  state.dashboardError = new Error('刷新失败')
  page.loadData()
  await settle()
  assert.deepStrictEqual(statValues(page), ['7', '12', '4'], '失败时保留上次成功数据')
  assert.strictEqual(page.data.ownerStatsLoaded, true)
  assert.strictEqual(page.data.ownerStatsError, '刷新失败')
  assert.strictEqual(page.data.ownerStatsLoading, false)
  console.log('PASS 刷新失败保留旧数据并明确标记失败状态')
}

async function testScopeMismatchRejected() {
  resetState()
  useUser(OWNER)
  state.dashboardResult = { scope: 'ALL', totalActivities: 99, currentRegistrations: 99, pendingRegistrations: 99 }
  const page = instantiate(loadHomePage())
  page.renderUser(OWNER)
  page.loadData()
  await settle()
  assert.strictEqual(page.data.ownerStats.length, 0)
  assert.strictEqual(page.data.ownerStatsError, '统计范围异常，请稍后重试')
  console.log('PASS 负责人接口返回非 MINE 范围时拒绝展示全院数据')
}

async function testStudentDoesNotCallDashboard() {
  resetState()
  useUser(STUDENT)
  const page = instantiate(loadHomePage())
  page.renderUser(STUDENT)
  assert.strictEqual(page.data.isOwner, false)
  assert.strictEqual(page.data.ownerStats.length, 0)

  page.loadData()
  await settle()
  assert.strictEqual(state.dashboardCalls, 0, '学生首页不得调用负责人统计')
  assert.strictEqual(state.recommendCalls, 1)
  assert.strictEqual(state.upcomingCalls, 1)
  assert.strictEqual(state.activityCalls, 1)
  assert.strictEqual(page.data.ownerStats.length, 0)
  assert.strictEqual(page.data.ownerStatsLoaded, false)
  console.log('PASS 学生首页不调用负责人统计，推荐/即将开始/最新活动保持加载')
}

async function testDuplicateLoadsUseSingleRequest() {
  resetState()
  useUser(OWNER)
  const pending = deferred()
  state.dashboardImpl = function () { return pending.promise }
  const page = instantiate(loadHomePage())
  page.renderUser(OWNER)

  page.loadData()
  page.loadData()
  page.onRetryOwnerStats()
  await settle()
  assert.strictEqual(state.dashboardCalls, 1, '重复加载/重试不能并发请求统计')

  pending.resolve({ scope: 'MINE', totalActivities: 2, currentRegistrations: 5, pendingRegistrations: 0 })
  await settle()
  assert.deepStrictEqual(statValues(page), ['2', '5', '0'])
  assert.strictEqual(page.data.ownerStatsLoaded, true)
  console.log('PASS 页面重复加载不会产生并发统计请求')
}

async function testStudentRecommendationInterestMatchMapping() {
  resetState()
  useUser(STUDENT)
  state.recommendResult = {
    rows: [
      {
        activityId: 101,
        title: '校园编程马拉松',
        typeName: '科技竞赛',
        startTime: '2026-12-20 09:00:00',
        endTime: '2026-12-20 11:00:00',
        location: '报告厅',
        score: 75,
        interestMatchScore: 72,
        matchedInterestTags: ['编程', '人工智能', '科技创新', '团队协作'],
        interestMatchReason: '与你的3项兴趣标签相匹配',
        reasons: ['与你的3项兴趣标签相匹配']
      }
    ],
    total: 1
  }
  const page = instantiate(loadHomePage())
  page.renderUser(STUDENT)
  page.loadData()
  await settle()

  assert.strictEqual(state.recommendCalls, 1)
  assert.strictEqual(page.data.recommendList.length, 1)
  const item = page.data.recommendList[0]
  assert.strictEqual(item.interestMatchScore, 72, '匹配度来自后端，不在前端重算')
  assert.deepStrictEqual(item.matchedInterestTags, ['编程', '人工智能', '科技创新'],
    '卡片最多展示 3 个匹配标签')
  assert.strictEqual(item.interestMatchReason, '与你的3项兴趣标签相匹配')
  assert.deepStrictEqual(item.reasons, ['与你的3项兴趣标签相匹配'])
  console.log('PASS 学生首页保留兴趣匹配度，并限制最多展示 3 个匹配标签')
}

async function main() {
  await testOwnerUsesRealStatsAndMapsFields()
  await testZeroAndMissingFields()
  await testFailureAndRetry()
  await testRefreshFailureKeepsOldDataAndMarksStale()
  await testScopeMismatchRejected()
  await testStudentDoesNotCallDashboard()
  await testDuplicateLoadsUseSingleRequest()
  await testStudentRecommendationInterestMatchMapping()
  console.log('全部负责人首页统计测试通过')
}

main().catch(function (err) {
  console.error('FAIL', err)
  process.exit(1)
})
