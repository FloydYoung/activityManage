import request from '@/utils/request'

/** AI 活动策划：后端网关调用通义千问，前端不接触 AI 服务地址/Token/API Key */
export function generateActivityPlan(data) {
  return request.post('/ai/activity-plan', data, { timeout: 320000 })
}

/** AI 活动兴趣标签建议：独立接口，不重复生成整份策划方案 */
export function generateActivityInterestTags(data) {
  return request.post('/ai/activity-interest-tags', data, { timeout: 90000, showError: false })
}

/**
 * AI 活动反馈分析：只传活动 ID，评价数据与统计由后端查询/匿名化。
 * 模型分析可能超过 30 秒，单独放宽前端超时。
 */
export function analyzeActivityFeedback(activityId) {
  return request.post('/ai/activity-feedback-analysis', { activityId }, {
    timeout: 120000,
    showError: false
  })
}
