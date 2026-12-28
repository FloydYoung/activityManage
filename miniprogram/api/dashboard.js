/**
 * 首页统计接口
 *
 * 后端契约（实读 DashboardController / DashboardServiceImpl / DashboardStatsVO）：
 *   GET /api/dashboard/stats
 *   - ADMIN：scope=ALL，统计全院活动
 *   - ACTIVITY_OWNER：scope=MINE，仅统计本人创建的活动
 *   - STUDENT：403，本接口不对学生开放
 *
 * 小程序只使用总览中的三个累计指标：
 *   totalActivities      活动总数（含草稿、待审核、已取消等全部状态）
 *   currentRegistrations 当前有效报名数（registration.status=1 且活动未取消）
 *   pendingRegistrations 待确认报名数（registration.status=2）
 *
 * year 参数只影响后端返回的月度趋势图数据，不影响上述累计指标，因此不传，
 * 后端默认使用当前自然年。统计口径完全由后端决定，前端不重新计算。
 */

const request = require('../utils/request')

/** 首页统计总览（请求头由统一 request 封装自动携带 JWT） */
function stats() {
  return request.get('/api/dashboard/stats', {}, { showError: false })
}

module.exports = { stats }
