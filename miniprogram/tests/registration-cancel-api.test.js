/**
 * 负责人代取消有效报名 API 封装测试
 *
 * 运行：node miniprogram/tests/registration-cancel-api.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const calls = []

const requestMock = {
  get() { return Promise.resolve() },
  post() { return Promise.resolve() },
  del() { return Promise.resolve() },
  upload() { return Promise.resolve() },
  put(url, data, options) {
    calls.push({ url: url, data: data, options: options })
    return Promise.resolve()
  }
}

function installMock(rel, exports) {
  const file = require.resolve(path.join(ROOT, rel))
  require.cache[file] = { id: file, filename: file, loaded: true, children: [], paths: [], exports: exports }
}
installMock('utils/request.js', requestMock)

const registrationApi = require(path.join(ROOT, 'api/registration'))

async function testCancelByManagerUsesUnifiedRequest() {
  await registrationApi.cancelByManager(101, 55, '学生申请退出')
  assert.strictEqual(calls.length, 1)
  assert.strictEqual(
    calls[0].url,
    '/api/activity/101/registration/55/cancel',
    '必须调用后端有效报名代取消接口'
  )
  assert.deepStrictEqual(calls[0].data, { reason: '学生申请退出' }, '原因通过请求体传递')
  assert.strictEqual(calls[0].options.showError, false, '错误由页面弹窗展示，请求层不重复 toast')
  console.log('PASS 代取消有效报名经过统一请求层，路径与参数正确')
}

async function main() {
  await testCancelByManagerUsesUnifiedRequest()
  console.log('全部报名取消 API 测试通过')
}

main().catch(function (err) {
  console.error('FAIL', err)
  process.exit(1)
})
