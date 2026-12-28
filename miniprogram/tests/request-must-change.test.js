/**
 * 请求层强制改密 403 处理测试（Node 运行）
 *
 * 页面级守卫负责展示前拦截；本测试确保请求层兜底仍然保留：
 *   - 403“请先修改初始密码” → reLaunch 改密页（已在改密页/登录页时不重复跳转）
 *   - 普通 403 → 只提示，不跳转
 *   - 401 → 清理登录态回登录页
 *
 * 运行：node miniprogram/tests/request-must-change.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')

function createEnv(options) {
  const calls = { relaunch: [], toast: [], cleared: 0 }
  let route = options.route || 'pages/home/index'
  let response = options.response

  global.wx = {
    getStorageSync(key) {
      if (key === 'am_token') return 'token-1'
      return ''
    },
    setStorageSync() {},
    removeStorageSync() { calls.cleared++ },
    showToast(opts) { calls.toast.push(opts.title) },
    reLaunch(opts) { calls.relaunch.push(opts.url) },
    request(opts) {
      setTimeout(function () {
        opts.success({ statusCode: 200, data: response })
      }, 0)
    }
  }
  global.getCurrentPages = function () {
    return [{ route: route }]
  }

  delete require.cache[require.resolve(path.join(ROOT, 'utils', 'request.js'))]
  const request = require(path.join(ROOT, 'utils', 'request.js'))
  return {
    calls: calls,
    request: request,
    setRoute(r) { route = r },
    setResponse(r) { response = r }
  }
}

function runAction(env, response, callback) {
  env.setResponse(response)
  env.request.get('/api/business', {}).catch(function () { callback() })
}

const env = createEnv({ response: { code: 200 } })

runAction(env, { code: 403, message: '请先修改初始密码' }, function () {
  assert.deepStrictEqual(env.calls.relaunch, ['/pages/my/password/index?first=1'])
  console.log('PASS 强制改密 403 跳转改密页')

  env.calls.relaunch.length = 0
  env.setRoute('pages/my/password/index')
  runAction(env, { code: 403, message: '请先修改初始密码' }, function () {
    assert.deepStrictEqual(env.calls.relaunch, [])
    console.log('PASS 已在改密页时不重复跳转')

    env.calls.relaunch.length = 0
    env.calls.toast.length = 0
    env.setRoute('pages/home/index')
    runAction(env, { code: 403, message: '无权限访问' }, function () {
      assert.deepStrictEqual(env.calls.relaunch, [])
      assert.deepStrictEqual(env.calls.toast, ['无权限访问'])
      console.log('PASS 普通 403 只提示不跳转')

      env.calls.relaunch.length = 0
      env.calls.cleared = 0
      runAction(env, { code: 401, message: '登录已过期' }, function () {
        assert.deepStrictEqual(env.calls.relaunch, ['/pages/login/index'])
        assert(env.calls.cleared > 0)
        console.log('PASS 401 清理登录态并回登录页')
        console.log('请求层 403/401 测试全部通过')
      })
    })
  })
})
