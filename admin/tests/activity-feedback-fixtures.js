/**
 * AI 活动反馈分析的管理端模拟响应夹具。
 *
 * 仅用于测试/人工联调，不接入正式请求链路，不修改接口行为。
 * 字段与后端 ActivityFeedbackAnalysisResultVO 保持一致。
 */

const baseStatistics = {
  totalEvaluations: 10,
  averageRating: 4.1,
  distribution: [
    { rating: 1, count: 0, percentage: 0 },
    { rating: 2, count: 1, percentage: 10 },
    { rating: 3, count: 2, percentage: 20 },
    { rating: 4, count: 2, percentage: 20 },
    { rating: 5, count: 5, percentage: 50 }
  ],
  textEvaluationCount: 10,
  analyzedTextCount: 10
}

const baseAnalysis = {
  overallSummary: '整体反馈较好，讲师讲解清晰、内容实用，现场组织有序。',
  satisfactionAnalysis: '平均评分 4.1，5 星占 50%，整体满意度较高。',
  strengths: ['讲师讲解清晰', '活动内容实用', '现场组织有序'],
  problems: ['互动环节较少', '活动时间安排较紧'],
  organizationFeedback: '现场组织有序，但部分环节节奏偏快。',
  contentFeedback: '活动内容实用，部分内容节奏较快。',
  improvementSuggestions: ['增加现场互动', '优化时间分配', '提供活动讲义'],
  positiveFeedback: ['认可讲师讲解和活动内容', '对活动整体比较满意'],
  negativeFeedback: ['互动环节不足', '时间安排偏紧'],
  limitations: '共 10 条模拟评价，样本量有限，结论仅用于功能验证。'
}

export const activityFeedbackFixtures = {
  complete: {
    activityId: 9001,
    activityName: 'AI 活动反馈分析模拟活动',
    activityTypeName: '模拟活动',
    activityStartTime: '2026-12-01 09:00:00',
    statistics: JSON.parse(JSON.stringify(baseStatistics)),
    analysis: JSON.parse(JSON.stringify(baseAnalysis)),
    analyzedEvaluationCount: 10,
    analyzedAt: '2026-12-08 10:00:00',
    model: 'qwen3.8-max',
    durationMs: 32000
  },
  noEvaluation: {
    code: 600,
    message: '该活动暂无有效评价，无法进行 AI 反馈分析',
    data: null
  },
  ratingOnly: {
    activityId: 9002,
    activityName: '仅有评分反馈的活动',
    activityTypeName: '模拟活动',
    activityStartTime: '2026-12-01 09:00:00',
    statistics: {
      totalEvaluations: 10,
      averageRating: 3.8,
      distribution: [
        { rating: 1, count: 1, percentage: 10 },
        { rating: 2, count: 1, percentage: 10 },
        { rating: 3, count: 2, percentage: 20 },
        { rating: 4, count: 3, percentage: 30 },
        { rating: 5, count: 3, percentage: 30 }
      ],
      textEvaluationCount: 0,
      analyzedTextCount: 0
    },
    analysis: {
      overallSummary: '本次仅有评分数据，整体反馈中等偏上。',
      satisfactionAnalysis: '平均评分 3.8，评分集中在 4–5 星。',
      strengths: [],
      problems: [],
      organizationFeedback: '缺少文字评价，无法判断组织与流程方面的具体意见。',
      contentFeedback: '缺少文字评价，无法判断活动内容方面的具体意见。',
      improvementSuggestions: ['建议下次增加文字评价引导'],
      positiveFeedback: [],
      negativeFeedback: [],
      limitations: '本次仅有评分数据，缺少文字评价，优缺点与内容反馈无法从学生文字意见中验证。'
    },
    analyzedEvaluationCount: 10,
    analyzedAt: '2026-12-08 10:00:00',
    model: 'qwen3.8-max',
    durationMs: 22000
  },
  aiError: {
    code: 600,
    message: 'AI 服务响应超时，请稍后重试',
    data: null
  },
  longText: {
    activityId: 9003,
    activityName: '长文本分析结果模拟活动',
    activityTypeName: '模拟活动',
    activityStartTime: '2026-12-01 09:00:00',
    statistics: JSON.parse(JSON.stringify(baseStatistics)),
    analysis: {
      overallSummary: baseAnalysis.overallSummary.repeat(12),
      satisfactionAnalysis: baseAnalysis.satisfactionAnalysis.repeat(12),
      strengths: Array.from({ length: 10 }, (_, index) => `优点${index + 1}：${'讲解清晰且内容实用。'.repeat(8)}`),
      problems: Array.from({ length: 10 }, (_, index) => `问题${index + 1}：${'互动偏少且时间较紧。'.repeat(8)}`),
      organizationFeedback: baseAnalysis.organizationFeedback.repeat(12),
      contentFeedback: baseAnalysis.contentFeedback.repeat(12),
      improvementSuggestions: Array.from({ length: 10 }, (_, index) => `建议${index + 1}：${'增加互动并优化时间安排。'.repeat(8)}`),
      positiveFeedback: Array.from({ length: 10 }, (_, index) => `正面${index + 1}：${'认可讲解和内容。'.repeat(8)}`),
      negativeFeedback: Array.from({ length: 10 }, (_, index) => `负面${index + 1}：${'希望增加互动。'.repeat(8)}`),
      limitations: baseAnalysis.limitations.repeat(10)
    },
    analyzedEvaluationCount: 10,
    analyzedAt: '2026-12-08 10:00:00',
    model: 'qwen3.8-max',
    durationMs: 45000
  }
}
