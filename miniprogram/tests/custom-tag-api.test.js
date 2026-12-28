/**
 * 学生自定义标签 API 封装测试
 *
 * 运行：node miniprogram/tests/custom-tag-api.test.js
 */

const assert = require('assert')
const path = require('path')

const ROOT = path.join(__dirname, '..')
const calls = []

const requestMock = {
  get(url, params, options) {
    calls.push({ method: 'get', url: url, params: params, options: options })
    return Promise.resolve()
  },
  post(url, data, options) {
    calls.push({ method: 'post', url: url, data: data, options: options })
    return Promise.resolve()
  }
}

function installMock(rel, exports) {
  const file = require.resolve(path.join(ROOT, rel))
  require.cache[file] = { id: file, filename: file, loaded: true, children: [], paths: [], exports: exports }
}
installMock('utils/request.js', requestMock)

const studentApi = require(path.join(ROOT, 'api/student'))

async function testListCategories() {
  calls.length = 0
  await studentApi.listTagCategories(2)
  assert.strictEqual(calls.length, 1)
  assert.strictEqual(calls[0].method, 'get')
  assert.strictEqual(calls[0].url, '/api/activity/tag/category/list')
  assert.deepStrictEqual(calls[0].params, { tagType: 2 })
  assert.strictEqual(calls[0].options.showError, false)
  console.log('PASS 分类字典使用学生可访问的只读接口')
}

async function testClassify() {
  calls.length = 0
  await studentApi.classifyCustomTag({
    tagName: ' 飞盘 ',
    tagType: 1,
    description: '周末活动'
  })
  assert.strictEqual(calls.length, 1)
  assert.strictEqual(calls[0].method, 'post')
  assert.strictEqual(calls[0].url, '/api/student/tag/custom/classify')
  assert.deepStrictEqual(calls[0].data, {
    tagName: ' 飞盘 ',
    tagType: 1,
    description: '周末活动'
  })
  assert.strictEqual(calls[0].options.showError, false, 'AI 失败由页面兜底，不重复弹错')
  console.log('PASS AI 分类请求路径与参数正确')
}

async function testSave() {
  calls.length = 0
  await studentApi.saveCustomTag({
    tagName: '飞盘',
    tagType: 1,
    categoryId: 9,
    description: '周末活动',
    confirmSimilar: true
  })
  assert.strictEqual(calls.length, 1)
  assert.strictEqual(calls[0].method, 'post')
  assert.strictEqual(calls[0].url, '/api/student/tag/custom')
  assert.deepStrictEqual(calls[0].data, {
    tagName: '飞盘',
    tagType: 1,
    categoryId: 9,
    description: '周末活动',
    confirmSimilar: true
  })
  console.log('PASS 自定义标签保存请求路径与参数正确')
}

async function testSaveDefaults() {
  calls.length = 0
  await studentApi.saveCustomTag({})
  assert.strictEqual(calls[0].data.tagName, '')
  assert.strictEqual(calls[0].data.description, '')
  assert.strictEqual(calls[0].data.confirmSimilar, false)
  assert.strictEqual(calls[0].data.tagType, undefined)
  console.log('PASS 缺失字段使用安全默认值')
}

async function main() {
  await testListCategories()
  await testClassify()
  await testSave()
  await testSaveDefaults()
  console.log('全部自定义标签 API 测试通过')
}

main().catch(function (err) {
  console.error('FAIL', err)
  process.exit(1)
})
