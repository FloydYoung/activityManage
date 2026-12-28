/**
 * 个人信息详情页
 *
 * 真实接口：GET /api/student/profile
 * 只展示现有基础资料字段；活动统计、标签、成长画像分别在“我的活动”、
 * “兴趣与技能标签”、“成长发展”页面，不在本页重复。
 */

const auth = require('../../../utils/auth')
const studentApi = require('../../../api/student')

const pageGuard = require('../../../utils/page-guard')

Page(pageGuard({
  data: {
    loading: true,
    errorMessage: '',
    base: null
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
        errorMessage: '',
        base: {
          studentName: data.studentName || '',
          studentNo: data.studentNo || '',
          // 后端没有独立的学院字段；系统当前为单学院部署，展示项目所属学院名称
          collegeName: '信息工程学院',
          majorName: data.majorName || '—',
          gradeName: data.gradeName || '—',
          className: data.className || '—'
        }
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '个人信息加载失败，请稍后重试'
      })
    })
  }
}))
