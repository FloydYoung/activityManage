/**
 * 活动画像
 *
 * 真实接口：GET /api/student/profile（后端实时聚合，只能查看本人画像）
 *
 * 本页只负责展示与排版：所有计数、分布、平均分均由后端计算，
 * 前端不做任何统计计算，也不重新实现画像算法。
 */

const auth = require('../../../utils/auth')
const studentApi = require('../../../api/student')

Page({
  data: {
    loading: true,
    errorMessage: '',

    base: null,
    stats: [],
    averageRatingText: '暂无',
    typeDistribution: [],
    interestTags: [],
    skillTags: [],
    hasSchedule: false,
    hasTypeData: false
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.loadProfile()
  },

  onPullDownRefresh() {
    this.loadProfile().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onRetry() {
    this.loadProfile()
  },

  loadProfile() {
    const that = this
    this.setData({ loading: true, errorMessage: '' })
    return studentApi.profile().then(function (p) {
      const data = p || {}
      that.setData({
        loading: false,
        base: {
          studentName: data.studentName || '',
          studentNo: data.studentNo || '',
          majorName: data.majorName || '—',
          gradeName: data.gradeName || '—',
          className: data.className || '—'
        },
        stats: [
          { key: 'registered', label: '报名活动', value: data.registeredCount || 0, unit: '个' },
          { key: 'completed', label: '已完成', value: data.completedCount || 0, unit: '个' },
          { key: 'checkedIn', label: '已签到', value: data.checkedInCount || 0, unit: '次' },
          { key: 'evaluated', label: '已评价', value: data.evaluationCount || 0, unit: '次' }
        ],
        averageRatingText: data.evaluationCount > 0 ? Number(data.averageRating).toFixed(1) : '暂无',
        typeDistribution: that.buildDistribution(data.typeDistribution),
        interestTags: data.interestTags || [],
        skillTags: data.skillTags || [],
        hasSchedule: !!data.hasSchedule,
        hasTypeData: (data.typeDistribution || []).length > 0
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '画像加载失败，请稍后重试'
      })
    })
  },

  /**
   * 类型分布条：仅把后端给出的 count 换算成相对宽度用于绘制，
   * 计数本身仍原样展示，不做任何再统计。
   */
  buildDistribution(list) {
    const rows = list || []
    let max = 0
    for (let i = 0; i < rows.length; i++) {
      if (rows[i].count > max) {
        max = rows[i].count
      }
    }
    return rows.map(function (item) {
      const count = item.count || 0
      const percent = max > 0 ? Math.max(12, Math.round(count * 100 / max)) : 0
      return {
        typeId: item.typeId,
        typeName: item.typeName || '未分类',
        count: count,
        percent: percent
      }
    })
  },

  goTag() {
    wx.navigateTo({ url: '/pages/my/tag/index' })
  },

  goSchedule() {
    wx.navigateTo({ url: '/pages/my/schedule/index' })
  },

  goActivities() {
    wx.switchTab({ url: '/pages/activity/list/index' })
  }
})
