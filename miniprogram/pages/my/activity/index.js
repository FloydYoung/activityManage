/**
 * 我的报名 / 我的活动记录
 *
 * 真实接口：GET /api/student/activity/page
 *   该接口返回「报名 + 签到 + 评价」的汇总记录，学生 ID 由 JWT 解析。
 * 后端没有独立的「学生报名列表」接口，因此两个入口共用本页与同一接口：
 *   mode=signup  我的报名     → 带 status=1，只看有效报名
 *   mode=record  我的活动记录 → 不带 status，含已取消的历史记录
 * 未新增任何后端 API。
 *
 * 页面上的「报名状态 / 签到状态 / 评价状态」全部直接来自后端字段
 * （registrationStatusName / attendanceStatus / evaluationStatus），
 * 前端不做任何业务判定，也不重算是否可评价。
 */

const auth = require('../../../utils/auth')
const studentApi = require('../../../api/student')
const format = require('../../../utils/format')

const PAGE_SIZE = 10

const MODES = {
  signup: {
    title: '我的报名',
    status: 1,
    emptyText: '你还没有报名任何活动',
    emptyHint: '去活动列表看看有哪些活动可以参加'
  },
  record: {
    title: '我的活动记录',
    status: null,
    emptyText: '还没有活动记录',
    emptyHint: '报名并参加活动后，记录会出现在这里'
  }
}

/** 活动状态标签配色（状态值来自后端 activityStatus） */
function statusTheme(status) {
  if (status === 5) {
    return 'tag tag-danger'
  }
  if (status === 3) {
    return 'tag tag-success'
  }
  if (status === 4) {
    return 'tag'
  }
  return 'tag tag-primary'
}

Page({
  data: {
    mode: 'signup',
    title: '',
    emptyText: '',
    emptyHint: '',

    list: [],
    total: 0,
    pageNum: 1,
    loading: false,
    finished: false,
    firstLoaded: false,
    errorMessage: ''
  },

  onLoad(options) {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    const mode = MODES[options && options.mode] ? options.mode : 'signup'
    const conf = MODES[mode]
    this.setData({
      mode: mode,
      title: conf.title,
      emptyText: conf.emptyText,
      emptyHint: conf.emptyHint
    })
    wx.setNavigationBarTitle({ title: conf.title })
    this.refresh()
  },

  onPullDownRefresh() {
    this.refresh().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onReachBottom() {
    this.loadMore()
  },

  /** 网络/业务错误后重试 */
  onRetry() {
    this.refresh()
  },

  refresh() {
    if (this.data.loading) {
      return Promise.resolve()
    }
    this.setData({ pageNum: 1, finished: false, errorMessage: '' })
    return this.fetch(true)
  },

  loadMore() {
    if (this.data.loading || this.data.finished || !this.data.firstLoaded) {
      return
    }
    this.setData({ pageNum: this.data.pageNum + 1 })
    this.fetch(false)
  },

  fetch(reset) {
    const that = this
    this.setData({ loading: true })

    const conf = MODES[this.data.mode]
    const params = { pageNum: this.data.pageNum, pageSize: PAGE_SIZE }
    if (conf.status !== null) {
      params.status = conf.status
    }

    return studentApi.myActivities(params).then(function (res) {
      const rows = (res && res.rows) || []
      const total = (res && res.total) || 0
      const mapped = rows.map(function (item) {
        return that.mapRow(item)
      })
      const list = reset ? mapped : that.data.list.concat(mapped)
      that.setData({
        list: list,
        total: total,
        loading: false,
        firstLoaded: true,
        errorMessage: '',
        finished: rows.length === 0 || list.length >= total
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        firstLoaded: true,
        finished: true,
        errorMessage: (err && err.message) || '加载失败，请稍后重试'
      })
    })
  },

  /** 后端字段 → 展示模型（只做文案转换，不新增任何业务判断） */
  mapRow(item) {
    return {
      activityId: item.activityId,
      activityName: item.activityName,
      activityTypeName: item.activityTypeName || '',
      timeText: format.activityTime(item),
      statusName: item.activityStatusName || '',
      statusTheme: statusTheme(item.activityStatus),
      registrationStatusName: item.registrationStatusName || format.registrationText(item.registrationStatus),
      registrationTimeText: format.fullDateTime(item.registrationTime),
      checkinText: format.checkinText(item.checkTime),
      rating: item.rating || 0,
      ratingText: format.ratingText(item.rating),
      evaluated: !!item.evaluationStatus,
      // 「去评价」的出现条件 = 后端已下发的三个事实同时成立
      // （活动状态=已结束、已签到、未评价）。三者均取自后端字段，
      // 前端不推断活动是否结束、也不推断是否签到。
      canEvaluate: item.activityStatus === 4 && !!item.attendanceStatus && !item.evaluationStatus
    }
  },

  onActivityTap(e) {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + e.currentTarget.dataset.id })
  },

  onEvaluate(e) {
    wx.navigateTo({ url: '/pages/my/evaluation/index?id=' + e.currentTarget.dataset.id })
  }
})
