/**
 * 活动负责人成果管理页面测试（Node 运行，不依赖微信开发者工具）
 *
 * 运行：node miniprogram/tests/owner-result.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const PAGE_ROUTE = 'pages/owner/result/index'

const state = {
  activityRows: [],
  activityError: null,
  rows: [],
  listError: null,
  listCalls: [],
  listImpl: null,
  uploadError: null,
  uploadCalls: [],
  deleteError: null,
  deleteCalls: []
}

const activityApiMock = {
  pageActivities() {
    if (state.activityError) return Promise.reject(state.activityError)
    return Promise.resolve({ rows: state.activityRows, total: state.activityRows.length })
  },
  getDetail() { return Promise.resolve(null) },
  listTypes() { return Promise.resolve({ rows: [] }) },
  listResults() { return Promise.resolve([]) },
  recommend() { return Promise.resolve({ rows: [] }) }
}

const resultApiMock = {
  list(activityId) {
    state.listCalls.push(activityId)
    if (state.listImpl) return state.listImpl(activityId)
    if (state.listError) return Promise.reject(state.listError)
    return Promise.resolve(state.rows)
  },
  upload(activityId, filePath) {
    state.uploadCalls.push({ activityId: activityId, filePath: filePath })
    if (state.uploadError) return Promise.reject(state.uploadError)
    return Promise.resolve({ id: 99 })
  },
  remove(id) {
    state.deleteCalls.push(id)
    if (state.deleteError) return Promise.reject(state.deleteError)
    state.rows = state.rows.filter(r => r.id !== id)
    return Promise.resolve()
  }
}

function installMock(rel, exports) {
  const file = require.resolve(path.join(ROOT, rel))
  require.cache[file] = { id: file, filename: file, loaded: true, children: [], paths: [], exports: exports }
}
installMock('api/activity.js', activityApiMock)
installMock('api/result.js', resultApiMock)

const storageState = { am_token: 'test-token', am_user: null }
const toasts = []
const modalContents = []
const previews = []
const chooseCalls = []
let modalConfirm = true
let chooseFile = { tempFilePath: '/tmp/result.png', size: 1024 }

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
  chooseMedia(options) {
    chooseCalls.push(options)
    if (options.success) options.success({ tempFiles: chooseFile ? [chooseFile] : [] })
  },
  previewImage(options) { previews.push(options) },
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
function loadPage(rel) {
  capturedPage = null
  const file = require.resolve(path.join(ROOT, rel))
  delete require.cache[file]
  require(file)
  assert(capturedPage, '页面未注册：' + rel)
  return capturedPage
}
function instantiate(config, route) {
  const page = Object.assign({}, config)
  page.route = route || PAGE_ROUTE
  page.data = JSON.parse(JSON.stringify(config.data))
  page.setData = function (patch, cb) { Object.assign(this.data, patch); if (cb) cb() }
  return page
}
function settle() { return new Promise(r => setTimeout(r, 12)) }

function activity(id, name, status, endTime) {
  return {
    id: id,
    activityName: name,
    status: status,
    startTime: '2026-11-01 08:00:00',
    endTime: endTime || '2026-11-01 12:00:00',
    signupStartTime: '2026-10-01 08:00:00',
    signupEndTime: '2026-10-30 18:00:00'
  }
}
function result(id, name) {
  return {
    id: id,
    activityId: 101,
    fileId: 500 + id,
    originalName: name || ('result' + id + '.png'),
    url: '/api/files/' + (500 + id) + '?expires=1799999999&signature=qa',
    contentType: 'image/png',
    fileSize: 1000,
    uploaderName: '负责人',
    createTime: '2026-11-02 10:00:00'
  }
}
function resetState() {
  state.activityRows = [activity(101, '成果测试活动', 4, '2026-11-01 12:00:00')]
  state.activityError = null
  state.rows = [result(1), result(2)]
  state.listError = null
  state.listCalls = []
  state.listImpl = null
  state.uploadError = null
  state.uploadCalls = []
  state.deleteError = null
  state.deleteCalls = []
  modalContents.length = 0
  toasts.length = 0
  previews.length = 0
  chooseCalls.length = 0
  modalConfirm = true
  chooseFile = { tempFilePath: '/tmp/result.png', size: 1024 }
  useUser(OWNER)
}

async function testOwnerEntry() {
  resetState()
  const mine = instantiate(loadPage('pages/mine/index.js'), 'pages/mine/index')
  mine.render(OWNER)
  const ownerGroup = mine.data.groups.filter(g => g.key === 'owner')[0]
  const item = ownerGroup.items.filter(i => i.key === 'ownerResult')[0]
  assert(item && item.url === '/pages/owner/result/index')

  const home = instantiate(loadPage('pages/home/index.js'), 'pages/home/index')
  home.renderUser(OWNER)
  const entry = home.data.quickEntries.filter(i => i.key === 'resultManage')[0]
  assert(entry && entry.url === '/pages/owner/result/index')
  console.log('PASS 负责人入口：首页与“我的”均指向成果管理')
}

async function testStudentHidden() {
  resetState()
  useUser(STUDENT)
  const mine = instantiate(loadPage('pages/mine/index.js'), 'pages/mine/index')
  mine.render(STUDENT)
  assert.strictEqual(mine.data.groups.some(g => g.items.some(i => i.key === 'ownerResult')), false)

  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.forbidden, true)
  assert(toasts.indexOf('无权访问成果管理') >= 0)
  console.log('PASS 学生入口隐藏，直达页面被拒绝')
}

async function testLoadAndPermissions() {
  resetState()
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.activityId, 101)
  assert.strictEqual(page.data.results.length, 2)
  assert.strictEqual(page.data.canUpload, true, '已结束活动可上传')
  assert.strictEqual(page.data.canManage, true, '已结束活动可删除')
  assert.strictEqual(page.data.results[0].url.indexOf('http://127.0.0.1:8081/api/files/') === 0, true)
  assert.strictEqual(page.data.results[0].url.includes('signature=qa'), true)
  assert.strictEqual(page.data.results[0].createTimeText, '11-02 10:00')

  resetState()
  state.activityRows = [activity(101, '未结束活动', 3, '2026-12-31 12:00:00')]
  const future = instantiate(loadPage('pages/owner/result/index.js'))
  future.onLoad({})
  await settle()
  assert.strictEqual(future.data.canUpload, false)
  assert.strictEqual(future.data.canManage, true)
  assert(future.data.uploadHint.indexOf('活动尚未结束') >= 0)

  state.activityRows = [activity(101, '已归档活动', 6, '2026-11-01 12:00:00')]
  const archived = instantiate(loadPage('pages/owner/result/index.js'))
  archived.onLoad({})
  await settle()
  assert.strictEqual(archived.data.canUpload, false)
  assert.strictEqual(archived.data.canManage, false)
  assert(archived.data.uploadHint.indexOf('已归档') >= 0)
  console.log('PASS 成果列表、文件 URL、上传/删除权限与后端状态规则')
}

async function testActivitySwitchAndEmpty() {
  resetState()
  state.activityRows = [activity(101, '活动A', 4), activity(202, '活动B', 4)]
  state.rows = []
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.results.length, 0)
  page.onActivityChange({ detail: { value: '1' } })
  await settle()
  assert.strictEqual(page.data.activityId, 202)
  assert.strictEqual(state.listCalls[state.listCalls.length - 1], 202)
  assert.strictEqual(page.data.canUpload, true, '切换活动后仍需保留结束时间并计算上传权限')
  console.log('PASS 活动切换、空成果状态')
}

async function testPreviewAndImageError() {
  resetState()
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()
  page.onPreviewImage({ currentTarget: { dataset: { index: 0 } } })
  assert.strictEqual(previews.length, 1)
  assert.strictEqual(previews[0].current, page.data.results[0].url)
  assert.strictEqual(previews[0].urls.length, 2)

  page.onImageError({ currentTarget: { dataset: { id: 1 } } })
  assert.strictEqual(page.data.results[0].failed, true)
  console.log('PASS 图片预览参数与加载失败占位')
}

async function testUploadSuccessAndDuplicate() {
  resetState()
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()

  page.onUpload()
  page.onUpload()
  await settle()
  assert.strictEqual(chooseCalls.length, 1, '选择图片只能打开一次')
  assert.strictEqual(state.uploadCalls.length, 1, '连点不能重复上传')
  assert.strictEqual(page.data.uploading, false)
  assert(toasts.indexOf('上传成功') >= 0)
  console.log('PASS 上传成功与重复点击保护')
}

async function testUploadValidationAndFailure() {
  resetState()
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()

  page.performUpload('/tmp/result.gif', 1024)
  await settle()
  assert.strictEqual(state.uploadCalls.length, 0)
  assert(toasts.indexOf('仅支持 jpg/png/webp 格式图片') >= 0)

  page.performUpload('/tmp/result.png', 11 * 1024 * 1024)
  await settle()
  assert.strictEqual(state.uploadCalls.length, 0)
  assert(toasts.indexOf('文件大小不能超过10MB') >= 0)

  state.uploadError = new Error('活动尚未结束，无法上传成果')
  page.performUpload('/tmp/result.png', 1024)
  await settle()
  assert.strictEqual(page.data.uploading, false)
  assert(modalContents.some(x => x.title === '操作失败' && x.content === '活动尚未结束，无法上传成果'))
  console.log('PASS 上传类型/大小校验与后端失败提示')
}

async function testDeleteSuccessAndFailure() {
  resetState()
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()
  page.onDeleteTap({ currentTarget: { dataset: { id: 1 } } })
  await settle()
  assert.strictEqual(state.deleteCalls.length, 1)
  assert.strictEqual(page.data.deletingId, null)
  assert(toasts.indexOf('删除成功') >= 0)

  resetState()
  state.deleteError = new Error('活动已归档，无法删除成果')
  const failPage = instantiate(loadPage('pages/owner/result/index.js'))
  failPage.onLoad({})
  await settle()
  failPage.onDeleteTap({ currentTarget: { dataset: { id: 1 } } })
  await settle()
  assert.strictEqual(failPage.data.deletingId, null)
  assert(modalContents.some(x => x.title === '操作失败' && x.content === '活动已归档，无法删除成果'))
  console.log('PASS 删除成功及后端失败提示')
}

async function testResultErrorRetryShowRefresh() {
  resetState()
  state.listError = new Error('成果照片加载失败')
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  page.onLoad({})
  await settle()
  assert.strictEqual(page.data.resultsError, '成果照片加载失败')
  state.listError = null
  page.onRetryResults()
  await settle()
  assert.strictEqual(page.data.resultsError, '')
  assert.strictEqual(page.data.results.length, 2)

  const before = state.listCalls.length
  page.onShow()
  await settle()
  assert(state.listCalls.length > before)
  console.log('PASS 接口失败重试与页面再显示刷新')
}

async function testStaleActivityResponse() {
  resetState()
  state.activityRows = [activity(101, '活动A', 4), activity(202, '活动B', 4)]
  const page = instantiate(loadPage('pages/owner/result/index.js'))
  await page.loadInitial(101)
  await settle()

  let resolveOld
  state.listImpl = function (activityId) {
    if (activityId === 101) {
      return new Promise(function (resolve) { resolveOld = resolve })
    }
    return Promise.resolve([Object.assign({}, result(90), { id: 90, activityId: 202, url: '/files/activity_result/b.png' })])
  }
  page.loadResults()
  page.onActivityChange({ detail: { value: 1 } })
  await settle()
  resolveOld([Object.assign({}, result(80), { id: 80, activityId: 101, url: '/files/activity_result/a.png' })])
  await settle()
  assert.strictEqual(page.data.activityId, 202)
  assert.strictEqual(page.data.results.length, 1)
  assert.strictEqual(page.data.results[0].id, 90)
  console.log('PASS 快速切换活动时旧请求不覆盖新活动数据')
}

async function main() {
  await testOwnerEntry()
  await testStudentHidden()
  await testLoadAndPermissions()
  await testActivitySwitchAndEmpty()
  await testPreviewAndImageError()
  await testUploadSuccessAndDuplicate()
  await testUploadValidationAndFailure()
  await testDeleteSuccessAndFailure()
  await testResultErrorRetryShowRefresh()
  await testStaleActivityResponse()
  console.log('全部负责人成果管理页面测试通过')
}

main().catch(e => { console.error('FAIL', e); process.exit(1) })
