/**
 * 管理端 AI 反馈分析响应夹具的轻量校验。
 * 不引入浏览器自动化或新依赖，不请求正式接口。
 *
 * 运行：
 *   node admin/tests/activity-feedback-fixtures.test.js
 */

import assert from 'node:assert/strict'
import { activityFeedbackFixtures } from './activity-feedback-fixtures.js'

const REQUIRED_TEXT = [
  'overallSummary',
  'satisfactionAnalysis',
  'organizationFeedback',
  'contentFeedback',
  'limitations'
]
const REQUIRED_LISTS = [
  'strengths',
  'problems',
  'improvementSuggestions',
  'positiveFeedback',
  'negativeFeedback'
]

function assertSuccessFixture(fixture, name) {
  assert.ok(fixture.activityId, `${name}: activityId`)
  assert.ok(fixture.statistics, `${name}: statistics`)
  assert.equal(fixture.statistics.distribution.length, 5, `${name}: 1-5 星分布`)
  assert.equal(typeof fixture.statistics.averageRating, 'number', `${name}: 平均分`)
  assert.equal(typeof fixture.statistics.textEvaluationCount, 'number', `${name}: 文字评价数`)
  assert.equal(typeof fixture.analyzedEvaluationCount, 'number', `${name}: 参与分析数量`)
  assert.equal(typeof fixture.analyzedAt, 'string', `${name}: 分析时间`)
  assert.ok(fixture.analysis, `${name}: analysis`)
  for (const field of REQUIRED_TEXT) {
    assert.equal(typeof fixture.analysis[field], 'string', `${name}: ${field}`)
    assert.ok(fixture.analysis[field].length > 0, `${name}: ${field} 非空`)
  }
  for (const field of REQUIRED_LISTS) {
    assert.ok(Array.isArray(fixture.analysis[field]), `${name}: ${field} 为数组`)
  }
}

function testComplete() {
  const fixture = activityFeedbackFixtures.complete
  assertSuccessFixture(fixture, 'complete')
  assert.equal(fixture.statistics.totalEvaluations, 10)
  assert.equal(fixture.statistics.averageRating, 4.1)
  assert.equal(fixture.statistics.textEvaluationCount, 10)
  assert.equal(fixture.analysis.strengths.length, 3)
  console.log('PASS 完整分析结果夹具字段与后端 DTO 一致')
}

function testNoEvaluation() {
  const fixture = activityFeedbackFixtures.noEvaluation
  assert.equal(fixture.code, 600)
  assert.ok(fixture.message.includes('暂无有效评价'))
  assert.equal(fixture.data, null)
  console.log('PASS 无评价业务错误夹具')
}

function testRatingOnly() {
  const fixture = activityFeedbackFixtures.ratingOnly
  assertSuccessFixture(fixture, 'ratingOnly')
  assert.equal(fixture.statistics.textEvaluationCount, 0)
  assert.deepEqual(fixture.analysis.strengths, [])
  assert.deepEqual(fixture.analysis.problems, [])
  assert.ok(fixture.analysis.limitations.includes('缺少文字评价'))
  console.log('PASS 纯评分分析夹具')
}

function testAiError() {
  const fixture = activityFeedbackFixtures.aiError
  assert.equal(fixture.code, 600)
  assert.ok(fixture.message.includes('AI 服务'))
  assert.equal(fixture.data, null)
  console.log('PASS AI 服务异常夹具')
}

function testLongText() {
  const fixture = activityFeedbackFixtures.longText
  assertSuccessFixture(fixture, 'longText')
  assert.ok(fixture.analysis.overallSummary.length > 200)
  assert.equal(fixture.analysis.strengths.length, 10)
  console.log('PASS 长文本分析结果夹具')
}

function main() {
  testComplete()
  testNoEvaluation()
  testRatingOnly()
  testAiError()
  testLongText()
  console.log('全部管理端 AI 反馈分析模拟夹具测试通过')
}

main()
