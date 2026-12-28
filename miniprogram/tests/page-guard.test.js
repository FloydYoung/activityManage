/**
 * 页面级首次改密守卫测试（Node 运行，不依赖微信开发者工具）
 *
 * 覆盖：
 *   - 静态检查：app.json 中所有业务页面都挂载守卫，登录页/改密页不挂载，无页面遗漏
 *   - 正常账号放行并执行原生命周期
 *   - 未登录 → 登录页；token 存在但用户信息缺失 → 清理后回登录页
 *   - mustChangePassword → 改密页，且 onLoad 被拦截后 onShow 不重复跳转
 *   - 公共页面（登录/改密）即使处于强制改密状态也放行
 *   - 改密成功后（本地用户状态更新）恢复业务页面访问
 *
 * 运行：node miniprogram/tests/page-guard.test.js
 */

const assert = require('assert')
const fs = require('fs')
const path = require('path')

const ROOT = path.join(__dirname, '..')

// ---------- 静态检查 ----------

function listPageFiles(dir) {
  const result = []
  for (const name of fs.readdirSync(dir)) {
    const full = path.join(dir, name)
    if (fs.statSync(full).isDirectory()) {
      result.push.apply(result, listPageFiles(full))
    } else if (name === 'index.js') {
      result.push(path.relative(ROOT, full).replace(/\\/g, '/').replace(/\.js$/, ''))
    }
  }
  return result
}

function testStaticCoverage() {
  const app = JSON.parse(fs.readFileSync(path.join(ROOT, 'app.json'), 'utf8'))
  const pages = app.pages
  const publicPages = new Set(['pages/login/index', 'pages/my/password/index'])

  const files = listPageFiles(path.join(ROOT, 'pages'))
  for (const page of files) {
    assert(pages.indexOf(page) >= 0, '页面未在 app.json 注册：' + page)
  }

  for (const page of pages) {
    const source = fs.readFileSync(path.join(ROOT, page + '.js'), 'utf8')
    if (publicPages.has(page)) {
      assert(!source.includes('pageGuard('), '公共页面不应挂载守卫：' + page)
    } else {
      assert(source.includes('Page(pageGuard({'), '业务页面未挂载页面守卫：' + page)
    }
  }
  console.log('PASS 静态检查：' + pages.length + ' 个页面，业务页面全部挂载守卫')
}

// ---------- 运行时逻辑（mock wx / getCurrentPages） ----------

function loadGuard(options) {
  const state = {
    token: options.token === undefined ? 'token-1' : options.token,
    user: options.user === undefined ? { username: 'u', mustChangePassword: false } : options.user
  }
  const calls = { relaunch: [], toast: [] }

  global.wx = {
    getStorageSync(key) {
      if (key === 'am_token') return state.token || ''
      if (key === 'am_user') return state.user || null
      return ''
    },
    setStorageSync(key, value) {
      if (key === 'am_token') state.token = value
      if (key === 'am_user') state.user = value
    },
    removeStorageSync(key) {
      if (key === 'am_token') state.token = ''
      if (key === 'am_user') state.user = null
    },
    reLaunch(opts) { calls.relaunch.push(opts.url) },
    showToast(opts) { calls.toast.push(opts.title) }
  }
  global.getCurrentPages = function () {
    return [{ route: options.route || 'pages/home/index' }]
  }

  const cacheKeys = [
    path.join(ROOT, 'utils', 'storage.js'),
    path.join(ROOT, 'store', 'user.js'),
    path.join(ROOT, 'utils', 'page-guard.js')
  ]
  cacheKeys.forEach(function (file) {
    delete require.cache[require.resolve(file)]
  })

  const guard = require(path.join(ROOT, 'utils', 'page-guard.js'))
  assert.strictEqual(typeof guard, 'function', '页面通过 pageGuard({...}) 直接调用，模块必须可直接调用')
  assert.strictEqual(guard.guardPage, guard, '保留 guardPage 命名导出')
  const userStore = require(path.join(ROOT, 'store', 'user.js'))
  return { guard: guard, userStore: userStore, state: state, calls: calls }
}

function pageStub(route) {
  return { route: route }
}

function testNormalUserAllowed() {
  const ctx = loadGuard({ route: 'pages/home/index' })
  let loaded = 0
  let shown = 0
  const guarded = ctx.guard.guardPage({
    onLoad() { loaded++ },
    onShow() { shown++ }
  })
  const page = pageStub('pages/home/index')
  guarded.onLoad.call(page, {})
  guarded.onShow.call(page)
  assert.strictEqual(loaded, 1)
  assert.strictEqual(shown, 1)
  assert.deepStrictEqual(ctx.calls.relaunch, [])
  console.log('PASS 正常账号放行并执行原生命周期')
}

function testNotLoggedIn() {
  const ctx = loadGuard({ token: '', user: null })
  let loaded = 0
  const guarded = ctx.guard.guardPage({ onLoad() { loaded++ } })
  guarded.onLoad.call(pageStub('pages/activity/detail/index'), {})
  assert.strictEqual(loaded, 0)
  assert.deepStrictEqual(ctx.calls.relaunch, ['/pages/login/index'])
  console.log('PASS 未登录访问业务页回到登录页且不执行页面逻辑')
}

function testTokenWithoutUser() {
  const ctx = loadGuard({ token: 'token-1', user: null })
  let loaded = 0
  const guarded = ctx.guard.guardPage({ onLoad() { loaded++ } })
  guarded.onLoad.call(pageStub('pages/home/index'), {})
  assert.strictEqual(loaded, 0)
  assert.deepStrictEqual(ctx.calls.relaunch, ['/pages/login/index'])
  assert.strictEqual(ctx.guard.checkAccess(pageStub('pages/home/index')), false)
  console.log('PASS token 存在但无用户信息时清理登录态并回登录页')
}

function testMustChangeBlocksBeforeLoad() {
  const ctx = loadGuard({
    route: 'pages/activity/detail/index',
    user: { username: 'u', mustChangePassword: true }
  })
  let loaded = 0
  let shown = 0
  const guarded = ctx.guard.guardPage({
    onLoad() { loaded++ },
    onShow() { shown++ }
  })
  const page = pageStub('pages/activity/detail/index')
  guarded.onLoad.call(page, {})
  guarded.onShow.call(page)
  assert.strictEqual(loaded, 0)
  assert.strictEqual(shown, 0)
  assert.deepStrictEqual(ctx.calls.relaunch, ['/pages/my/password/index?first=1'])
  console.log('PASS 强制改密账号在 onLoad/onShow 前被拦截，仅跳转一次')
}

function testOnShowRechecks() {
  const ctx = loadGuard({ route: 'pages/home/index' })
  let shown = 0
  const guarded = ctx.guard.guardPage({ onShow() { shown++ } })
  const page = pageStub('pages/home/index')

  guarded.onShow.call(page)
  assert.strictEqual(shown, 1)

  // 页面已展示后用户状态变为强制改密（如管理员在后台重置）：
  // 再次 onShow 必须在执行页面逻辑前拦截
  ctx.userStore.setUser({ username: 'u', mustChangePassword: true })
  guarded.onShow.call(page)
  assert.strictEqual(shown, 1)
  assert.deepStrictEqual(ctx.calls.relaunch, ['/pages/my/password/index?first=1'])
  console.log('PASS 页面返回/再次显示时重新校验强制改密状态')
}

function testPublicPagesAlwaysAllowed() {
  for (const route of ['pages/login/index', 'pages/my/password/index']) {
    const ctx = loadGuard({ route: route, user: { username: 'u', mustChangePassword: true } })
    assert.strictEqual(ctx.guard.checkAccess(pageStub(route)), true)
    assert.deepStrictEqual(ctx.calls.relaunch, [])
  }
  console.log('PASS 登录页/改密页不会被守卫拦截')
}

function testAfterPasswordChangeAllowed() {
  const ctx = loadGuard({
    route: 'pages/home/index',
    user: { username: 'u', mustChangePassword: true }
  })
  assert.strictEqual(ctx.guard.checkAccess(pageStub('pages/home/index')), false)
  assert.deepStrictEqual(ctx.calls.relaunch, ['/pages/my/password/index?first=1'])

  // 模拟改密成功：密码页调用 loadUserInfo 后经 userStore.setUser 写入 mustChangePassword=false
  ctx.userStore.setUser({ username: 'u', mustChangePassword: false })
  ctx.calls.relaunch.length = 0
  assert.strictEqual(ctx.guard.checkAccess(pageStub('pages/home/index')), true)
  assert.deepStrictEqual(ctx.calls.relaunch, [])
  console.log('PASS 改密成功后恢复正常业务页面访问')
}

function testAllPagesRegisterWithGuard() {
  // 先建立 wx 环境（部分模块加载时会读取本地存储）
  loadGuard({ route: 'pages/home/index' })
  const app = JSON.parse(fs.readFileSync(path.join(ROOT, 'app.json'), 'utf8'))
  const registered = []
  global.Page = function (options) {
    assert(options && typeof options === 'object', 'Page 必须接收到页面配置对象')
    registered.push(options)
  }
  for (const page of app.pages) {
    const file = path.join(ROOT, page + '.js')
    delete require.cache[require.resolve(file)]
    require(file)
  }
  assert.strictEqual(registered.length, app.pages.length, '所有页面都应成功执行 Page 注册')
  console.log('PASS 全部页面可加载并完成 Page 注册（含 pageGuard 直接调用）')
}

testStaticCoverage()
testAllPagesRegisterWithGuard()
testNormalUserAllowed()
testNotLoggedIn()
testTokenWithoutUser()
testMustChangeBlocksBeforeLoad()
testOnShowRechecks()
testPublicPagesAlwaysAllowed()
testAfterPasswordChangeAllowed()
console.log('全部页面守卫测试通过')
