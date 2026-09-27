/**
 * ⚠️ 首页占位数据（全项目唯一集中位置）
 *
 * 这些数字【不是真实业务数据】，仅用于本阶段（UI 重构）呈现负责人首页的数据概览样式。
 * 后端当前没有「负责人维度统计」接口（我的活动数可由 /api/activity/page 的 total 得到，
 * 报名人数 / 待处理数没有任何对应接口），因此这里不发起任何请求，也不伪造接口调用。
 *
 * TODO 后续替换真实统计 API：接入统计接口后必须整体删除本文件及其在首页的引用。
 *
 * 对应的 UI 上必须始终显示「示例数据」标注，避免被误认为已接入真实业务。
 */

/** 负责人首页数据概览（示例） */
const OWNER_OVERVIEW = [
  { key: 'activity', label: '我的活动', value: '3', unit: '个' },
  { key: 'registration', label: '报名人数', value: '48', unit: '人' },
  { key: 'pending', label: '待处理', value: '2', unit: '项' }
]

/** 占位数据在 UI 上的统一标注 */
const MOCK_NOTICE = '示例数据 · 待接入统计接口'

module.exports = {
  OWNER_OVERVIEW,
  MOCK_NOTICE
}
