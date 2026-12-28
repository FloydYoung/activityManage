/**
 * 我的报名 / 我的活动记录
 *
 * 真实接口：GET /api/student/activity/page
 *   该接口返回「报名 + 签到 + 评价」的汇总记录，学生 ID 由 JWT 解析。
 * 后端没有独立的「学生报名列表」接口，因此两个入口共用本页与同一接口：
 *   mode=signup  我的报名     → 带 status=1，只看有效报名
 *   mode=record  我的活动记录 → 不带 status，含已取消的历史记录
 * 未新增任何后端 API；活动类型筛选复用接口已有的 activityTypeId 参数，
 * 由服务端在分页查询中过滤（不是前端过滤当前页）。
 *
 * 页面上的「报名状态 / 签到状态 / 评价状态」全部直接来自后端字段
 * （registrationStatusName / attendanceStatus / evaluationStatus），
 * 前端不做任何业务判定，也不重算是否可评价。
 */

const auth = require('../../../utils/auth')
const activityApi = require('../../../api/activity')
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
  if (status === 4 || status === 6) {
    return 'tag'
  }
  return 'tag tag-primary'
}

const pageGuard = require('../../../utils/page-guard')

const attendanceScan = require('../../../utils/student-scan')
Page(pageGuard(attendanceScan.attach({
  data: {
    updates: {},
    mode: 'signup',
    title: '',
    emptyText: '',
    emptyHint: '',

    /** 活动类型筛选：字典与活动列表页共用 /api/activity/type/page，不维护第二套类型 */
    types: [],
    activeTypeId: null,

    list: [],
    total: 0,
    pageNum: 1,
    loading: false,
    finished: false,
    firstLoaded: false,
    errorMessage: '',
    footerError: false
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
    this.loadTypes()
    this.refresh()
  },

  /** 类型字典：与活动列表页同源，失败时只保留「全部」，不影响记录加载 */
  loadTypes() {
    const that = this
    activityApi.listTypes().then(function (res) {
      const rows = (res && res.rows) || []
      that.setData({
        types: rows.map(function (item) {
          return { id: item.id, typeName: item.typeName }
        })
      })
    }).catch(function () {
      that.setData({ types: [] })
    })
  },

  /**
   * 切换活动类型：清空当前列表并从第 1 页重新查询（服务端筛选，不是前端过滤当前页）。
   * 旧请求的迟到结果由 fetch 内的请求序号丢弃。
   */
  onTypeTap(e) {
    const raw = e.currentTarget.dataset.id
    const typeId = raw === '' || raw === null || raw === undefined ? null : Number(raw)
    if (typeId === this.data.activeTypeId) {
      return
    }
    this.setData({ activeTypeId: typeId })
    this.applyEmptyText()
    this.setData({
      list: [],
      total: 0,
      pageNum: 1,
      finished: false,
      footerError: false,
      errorMessage: ''
    })
    this.fetch(true)
  },

  /** 空态文案随筛选条件变化，避免把「该类型无记录」误报成「从未报名」 */
  applyEmptyText() {
    const signup = this.data.mode === 'signup'
    if (this.data.activeTypeId) {
      this.setData({
        emptyText: '该类型下暂无' + (signup ? '报名记录' : '活动记录'),
        emptyHint: '可以切换其他活动类型看看'
      })
      return
    }
    const conf = MODES[this.data.mode]
    this.setData({ emptyText: conf.emptyText, emptyHint: conf.emptyHint })
  },

  /**
   * 从活动详情（报名/取消）或评价页返回时同步最新状态，
   * 避免「我的报名」继续显示已取消的记录、「去评价」按钮在评价后仍不消失。
   * 首次进入时 onLoad 已在加载，onShow 不重复请求。
   */
  onShow() {
    require('../../../utils/request').get('/api/activity-updates/mine', {}, {showError:false}).then(rows=>{
      const updates={}
      rows.forEach(r=>{updates[r.activity_id]=true})
      this.setData({updates})
    }).catch(()=>this.setData({updates:{}}))
    if (this.data.firstLoaded && !this.data.loading) {
      this.refresh()
    }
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

  /** 底部「加载失败，点击重试」 */
  onFooterRetry() {
    this.refresh()
  },

  refresh() {
    if (this.data.loading) {
      return Promise.resolve()
    }
    this.setData({ pageNum: 1, finished: false, footerError: false, errorMessage: '' })
    return this.fetch(true)
  },

  loadMore() {
    if (this.data.loading || this.data.finished || this.data.footerError || !this.data.firstLoaded) {
      return
    }
    this.setData({ pageNum: this.data.pageNum + 1 })
    this.fetch(false)
  },

  fetch(reset) {
    const that = this
    // 请求序号：返回页面触发的刷新与上拉加载并发时，只接受最后一次请求
    const seq = (this.reqSeq || 0) + 1
    this.reqSeq = seq
    this.setData({ loading: true })

    const conf = MODES[this.data.mode]
    const params = { pageNum: this.data.pageNum, pageSize: PAGE_SIZE }
    if (conf.status !== null) {
      params.status = conf.status
      // 「我的报名」必须包含延期后的待确认记录（status=2），否则学生看不到需要处理的报名
      params.includePending = true
    }
    if (this.data.activeTypeId) {
      params.activityTypeId = this.data.activeTypeId
    }

    return studentApi.myActivities(params).then(function (res) {
      if (seq !== that.reqSeq) {
        return
      }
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
        footerError: false,
        finished: rows.length === 0 || list.length >= total
      })
      that.refreshAttendance()
    }).catch(function (err) {
      if (seq !== that.reqSeq) {
        return
      }
      const hasList = that.data.list.length > 0
      that.setData({
        loading: false,
        firstLoaded: true,
        // 已有记录时保留列表，底部提供重试；不要把失败误标成「没有更多了」
        errorMessage: hasList ? '' : ((err && err.message) || '加载失败，请稍后重试'),
        footerError: hasList,
        finished: hasList ? false : true
      })
    })
  },

  /** 后端字段 → 展示模型（只做文案转换，不新增任何业务判断） */
  mapRow(item) {
    return {
      activityId: item.activityId,
      activityName: item.activityName,
      place: item.location,
      activityTypeName: item.activityTypeName || '',
      timeText: format.activityTime(item),
      statusName: item.activityStatusName || '',
      statusTheme: statusTheme(item.activityStatus),
      registrationStatusName: item.registrationStatusName || format.registrationText(item.registrationStatus),
      registrationTimeText: format.fullDateTime(item.registrationTime),
      checkinText: item.activityStatus === 5 || item.registrationStatus === 0 ? '已取消' : format.checkinText(item.checkTime),
      rating: item.rating || 0,
      ratingText: format.ratingText(item.rating),
      evaluated: !!item.evaluationStatus,
      // 「去评价」的出现条件 = 后端已下发的三个事实同时成立
      // （活动状态=已结束、已签到、未评价）。三者均取自后端字段，
      // 前端不推断活动是否结束、也不推断是否签到。
      canEvaluate: item.activityStatus === 4 && !item.evaluationStatus
    }
  },

  onActivityTap(e) {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + e.currentTarget.dataset.id })
  },

  onEvaluate(e) {
    wx.navigateTo({ url: '/pages/my/evaluation/index?id=' + e.currentTarget.dataset.id })
  }
}, 'list')))
