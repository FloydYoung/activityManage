/**
 * 负责人撤销签到 API 封装测试
 *
 * 运行：node miniprogram/tests/attendance-revoke-api.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const calls = []

const requestMock = {
  get() { return Promise.resolve() },
  post() { return Promise.resolve() },
  put() { return Promise.resolve() },
  upload() { return Promise.resolve() },
  del(url, data, options) {
    calls.push({ url: url, data: data, options: options })
    return Promise.resolve()
  }
}

function installMock(rel, exports) {
  const file = require.resolve(path.join(ROOT, rel))
  require.cache[file] = { id: file, filename: file, loaded: true, children: [], paths: [], exports: exports }
}
installMock('utils/request.js', requestMock)

const attendanceApi = require(path.join(ROOT, 'api/attendance'))

async function testRevokeUsesRegistrationIdAndQueryReason() {
  await attendanceApi.revokeSignIn(101, 55, '误签 修正')
  assert.strictEqual(calls.length, 1)
  assert.strictEqual(calls[0].url, '/api/activity/101/attendance/55?reason=%E8%AF%AF%E7%AD%BE%20%E4%BF%AE%E6%AD%A3')
  assert.deepStrictEqual(calls[0].data, {})
  assert.strictEqual(calls[0].options.showError, false)
  console.log('PASS 撤销签到经过统一请求层，路径使用报名记录 ID 并携带原因')
}

async function main() {
  await testRevokeUsesRegistrationIdAndQueryReason()
  console.log('全部撤销签到 API 测试通过')
}

main().catch(function (err) {
  console.error('FAIL', err)
  process.exit(1)
})
