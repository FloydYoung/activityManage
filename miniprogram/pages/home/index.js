/**
 * 首页（Tab 1）
 *
 * 定位是「信息聚合页」，不是功能菜单页。固定层次：
 *   欢迎区域 → 快捷入口 → 推荐活动 / 数据概览 → 最新活动 / 我的活动
 *
 * 数据来源：
 *   - 我报名的即将开始的活动：GET /api/student/activity/page?upcoming=true
 *     （真实报名记录，学生身份取自 JWT；只含 status=1 且活动未开始）
 *   - 推荐活动：GET /api/student/activity/recommend（真实接口，含可读推荐理由）
 *   - 最新活动：GET /api/activity/page（真实接口，后端按 id 倒序）
 *   - 负责人数据概览：GET /api/dashboard/stats（scope=MINE，仅本人创建的活动）
 *
 * 推荐接口返回的对象里没有 status 与报名时间字段，因此推荐卡片不显示状态标签
 * （见 components/activity-card 的 show-status），也不由前端推断报名状态。
 */

const browse = require('../../utils/activity-browse')
const auth = require('../../utils/auth')
const userStore = require('../../store/user')
const activityApi = require('../../api/activity')
const studentApi = require('../../api/student')
const dashboardApi = require('../../api/dashboard')
const format = require('../../utils/format')

/** 学生快捷入口（「推荐」滚动到下方推荐区，其余跳转到对应真实页面） */
const STUDENT_ENTRIES = [
  { key: 'activity', title: '活动', tab: '/pages/activity/list/index' },
  { key: 'recommend', title: '推荐', scrollTo: 'recommend' },
  { key: 'myRegistration', title: '我的报名', url: '/pages/my/activity/index?mode=signup' },
  { key: 'mySchedule', title: '我的课表', url: '/pages/my/schedule/index' }
]

/** 活动负责人快捷入口（「我的活动」即活动列表，后端已按负责人收口） */
const OWNER_ENTRIES = [
  { key: 'myActivity', title: '我的活动', tab: '/pages/activity/list/index' },
  { key: 'registrationManage', title: '报名管理', url: '/pages/owner/registration/index' },
  { key: 'attendanceManage', title: '签到管理', url: '/pages/owner/attendance/index' },
  { key: 'resultManage', title: '成果管理', url: '/pages/owner/result/index' }
]

const pageGuard = require('../../utils/page-guard')

/**
 * 单个统计数字的安全转换。
 * 后端计数应为非负整数；null、缺失、非数字或负数一律不伪装成 0，展示为「—」。
 */
function statValue(raw) {
  if (raw === null || raw === undefined || raw === '') {
    return null
  }
  const number = Number(raw)
  if (!isFinite(number) || number < 0) {
    return null
  }
  return String(Math.trunc(number))
}

/**
 * 负责人首页只取后端总览中的三个累计指标。
 * 字段口径（与 DashboardStatsVO / DashboardServiceImpl 一致）：
 *   totalActivities      活动总数
 *   currentRegistrations 当前有效报名数（报名状态=1 且活动未取消）
 *   pendingRegistrations 待确认报名数（报名状态=2）
 */
function buildOwnerStats(data) {
  if (!data || typeof data !== 'object') {
    throw new Error('统计数据格式异常')
  }
  if (data.scope !== 'MINE') {
    throw new Error('统计范围异常，请稍后重试')
  }

  const specs = [
    { key: 'totalActivities', label: '我的活动', unit: '个' },
    { key: 'currentRegistrations', label: '报名人数', unit: '人' },
    { key: 'pendingRegistrations', label: '待处理', unit: '项' }
  ]
  const values = specs.map(function (spec) {
    return statValue(data[spec.key])
  })
  if (values.every(function (value) { return value === null })) {
    throw new Error('统计数据格式异常')
  }
  return specs.map(function (spec, index) {
    return {
      key: spec.key,
      label: spec.label,
      value: values[index] === null ? '—' : values[index],
      unit: values[index] === null ? '' : spec.unit
    }
  })
}

const attendanceScan = require('../../utils/student-scan')
Page(pageGuard(attendanceScan.attach({
  data: {
    displayName: '',
    roleText: '',
    homeRole: '',
    subGreeting: '',
    isOwner: false,

    quickEntries: [],
    ownerStats: [],
    ownerStatsLoading: false,
    ownerStatsLoaded: false,
    ownerStatsError: '',

    searchText: '',
    searching: false,
    history: [],
    types: [],
    typeError: false,
    activeTypeId: null,
    feedSort: 'latest',
    recommendLoading: true,
    upcomingMore: false,
    upcomingList: [],
    /** 「即将开始」默认展示条数，其余折叠（放在 data 内，避免页面模块作用域差异） */
    upcomingPreview: 2,
    /** 默认只展示前 2 条；展开/收起只切换本地展示状态，不重新请求 */
    upcomingDisplay: [],
    upcomingHasMore: false,
    upcomingExpanded: false,
    upcomingLoading: true,
    upcomingError: '',

    recommendList: [],
    latestList: [],
    latestTitle: '最新活动',

    listLoading: true,
    /** 接口失败与「确实没有活动」必须区分展示，并提供重试入口 */
    recommendError: '',
    latestError: ''
  },

  onShow() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.renderUser(auth.getUserInfo())
    if (this.homeRequest) return
    const request = auth.loadUserInfo().catch(err => {
      if (!err || err.code !== 401) return auth.getUserInfo()
    }).then(user => {
      if (!user || this.disposed) return
      this.renderUser(user)
      return this.loadData()
    }).finally(() => { this.homeRequest = null })
    this.homeRequest = request
  },

  onUnload() {
    this.disposed = true
    this.ownerStatsSeq++
    this.feedSeq++
    this.upcomingSeq++
  },

  onPullDownRefresh() {
    return (this.homeRequest || this.loadData(true)).finally(() => wx.stopPullDownRefresh())
  },

  onSearchInput(e) {
    this.setData({ searchText: e.detail.value })
  },

  showHistory() {
    this.setData({ searching: true, history: browse.recent() })
  },

  clearHistory() {
    this.setData({ history: browse.recent('') })
  },

  clearSearch() {
    this.setData({ searchText: '', searching: false })
  },

  search(e) {
    const keyword = (e.currentTarget.dataset.word || e.detail.value || this.data.searchText).trim()
    if (!keyword) return
    browse.recent(keyword)
    this.clearSearch()
    browse.openList({ keyword, activeTypeId: null, sort: 'latest' })
  },

  loadTypes(refresh) {
    return browse.types(refresh === true).then(types => {
      if (!this.disposed) this.setData({ types, typeError: false })
    }).catch(() => {
      if (!this.disposed) this.setData({ typeError: true })
    })
  },

  selectFeed(e) {
    const { type, sort } = e.currentTarget.dataset
    const feedSort = sort || this.data.feedSort
    const activeTypeId = type == null ? this.data.activeTypeId : Number(type) || null
    if (feedSort === this.data.feedSort && activeTypeId === this.data.activeTypeId) return
    this.setData({ activeTypeId, feedSort, latestList: [] })
    this.loadFeed()
  },

  loadFeed() {
    const seq = this.feedSeq = (this.feedSeq || 0) + 1
    const current = () => seq === this.feedSeq && !this.disposed
    const { isOwner, activeTypeId, feedSort } = this.data
    const query = { pageNum: 1, pageSize: isOwner ? 3 : 10, sort: feedSort }
    if (!isOwner && activeTypeId) query.typeId = activeTypeId
    this.setData({ listLoading: true, latestError: '' })
    return browse.visiblePage(query, !isOwner, current).then(res => {
      if (!current()) return
      this.feedPage = { result: res, query, expires: Date.now() + 30000 }
      this.setData({ latestList: res.rows.slice(0, 3) })
    }).catch(() => {
      if (current()) this.setData({ latestError: isOwner ? '我的活动加载失败' : '活动加载失败' })
    }).finally(() => {
      if (current()) this.setData({ listLoading: false })
    })
  },

  loadRecommendations() {
    if (this.recommendRequest) return this.recommendRequest
    this.setData({ recommendLoading: true, recommendError: '' })
    this.recommendRequest = activityApi.recommend({ pageNum: 1, pageSize: 4 }).then(res => {
      if (this.disposed || this.data.isOwner) return
      const recommendList = res.rows.map(item => ({
        ...item,
        reason: item.interestMatchReason || (item.reasons || [])[0] || '',
        matchedInterestTags: (item.matchedInterestTags || []).slice(0, 3)
      }))
      this.setData({ recommendList })
    }).catch(() => {
      if (!this.disposed) this.setData({ recommendError: '推荐活动加载失败' })
    }).finally(() => {
      this.recommendRequest = null
      if (!this.disposed) this.setData({ recommendLoading: false })
    })
    return this.recommendRequest
  },

  /** 按角色渲染欢迎区与快捷入口 */
  renderUser(user) {
    if (!user) {
      return
    }
    const homeRole = userStore.homeRole()
    const isOwner = homeRole === userStore.ROLE_OWNER

    const patch = {
      displayName: user.realName || user.username || '',
      roleText: userStore.roleLabels().join('、'),
      homeRole: homeRole,
      isOwner: isOwner,
      subGreeting: isOwner ? '这里是你的活动管理中心' : '发现校园活动',
      quickEntries: isOwner ? OWNER_ENTRIES : STUDENT_ENTRIES,
      latestTitle: isOwner ? '我的活动' : '最新活动'
    }

    // 学生首页不使用统计接口；角色回退时清除负责人统计，避免残留旧数据。
    if (!isOwner) {
      this.ownerStatsSeq = (this.ownerStatsSeq || 0) + 1
      this.ownerStatsRequest = null
      patch.ownerStats = []
      patch.ownerStatsLoading = false
      patch.ownerStatsLoaded = false
      patch.ownerStatsError = ''
    }

    this.setData(patch)
  },

  /**
   * 加载首页数据。
   * 学生区块与负责人统计各自处理失败，避免一个接口异常导致整页空白。
   */
  loadData(refresh) {
    if (this.loadingData) return this.loadingData
    const tasks = this.data.isOwner
      ? [this.loadOwnerStats()]
      : [this.loadTypes(refresh), this.loadUpcoming(), this.loadRecommendations()]
    tasks.push(this.loadFeed())
    this.loadingData = Promise.all(tasks).finally(() => { this.loadingData = null })
    return this.loadingData
  },

  /**
   * 负责人数据概览。
   * 后端 /api/dashboard/stats 对负责人返回 scope=MINE，统计范围仅限本人创建的活动。
   * 这里不做任何业务计算，只解析并展示后端字段。
   */
  loadOwnerStats() {
    if (!this.data.isOwner) {
      return Promise.resolve()
    }
    // 同一时间只保留一个统计请求；重复 onShow/重试复用在途请求。
    if (this.ownerStatsRequest) {
      return this.ownerStatsRequest
    }

    const that = this
    const seq = (this.ownerStatsSeq || 0) + 1
    this.ownerStatsSeq = seq
    this.setData({ ownerStatsLoading: true, ownerStatsError: '' })

    const request = Promise.resolve().then(function () {
      return dashboardApi.stats()
    }).then(function (data) {
      if (seq !== that.ownerStatsSeq || !that.data.isOwner) {
        return
      }
      that.setData({
        ownerStats: buildOwnerStats(data),
        ownerStatsLoading: false,
        ownerStatsLoaded: true,
        ownerStatsError: ''
      })
    }).catch(function (err) {
      if (seq !== that.ownerStatsSeq || !that.data.isOwner) {
        return
      }
      // 失败不伪装成 0，也不清空已成功加载的旧数据。
      that.setData({
        ownerStatsLoading: false,
        ownerStatsError: (err && err.message) || '数据概览加载失败'
      })
    }).then(function () {
      if (seq === that.ownerStatsSeq) {
        that.ownerStatsRequest = null
        that.setData({ ownerStatsLoading: false })
      }
    })

    this.ownerStatsRequest = request
    return request
  },

  /** 仅重试负责人统计，不重新加载学生首页/活动列表 */
  onRetryOwnerStats() {
    if (!this.data.isOwner) {
      return
    }
    this.loadOwnerStats()
  },

  /**
   * 我报名的即将开始的活动。
   * 条件全部由后端 SQL 完成（本人报名 + 已成功报名 + 未开始 + 未取消/结束/归档），
   * 默认折叠，展开后按需加载后续页。
   */
  loadUpcoming(append = false) {
    if (this.upcomingRequest) return this.upcomingRequest
    const pageNum = append ? this.upcomingPage + 1 : 1
    const seq = this.upcomingSeq = (this.upcomingSeq || 0) + 1
    this.setData({ upcomingLoading: true, upcomingError: '' })
    this.upcomingRequest = studentApi.myActivities({
      pageNum, pageSize: 10, status: 1, upcoming: true
    }).then(res => {
      if (seq !== this.upcomingSeq || this.disposed) return
      const rows = res.rows.map(item => this.mapUpcoming(item))
      const list = append ? this.data.upcomingList.concat(rows) : rows
      const expanded = this.data.upcomingExpanded && list.length > this.data.upcomingPreview
      this.upcomingPage = pageNum
      this.setData({
        upcomingList: list,
        upcomingDisplay: expanded ? list : list.slice(0, this.data.upcomingPreview),
        upcomingHasMore: list.length > this.data.upcomingPreview,
        upcomingExpanded: expanded,
        upcomingMore: rows.length > 0 && list.length < res.total
      })
      this.refreshAttendance()
    }).catch(err => {
      this.retryAppend = append
      if (!this.disposed) this.setData({ upcomingError: (err && err.message) || '近期安排加载失败' })
    }).finally(() => {
      this.upcomingRequest = null
      if (!this.disposed) this.setData({ upcomingLoading: false })
    })
    return this.upcomingRequest
  },

  loadMoreUpcoming() {
    this.loadUpcoming(true)
  },

  /** 展开/收起：只改展示状态，不触发接口请求 */
  onToggleUpcoming() {
    const expanded = !this.data.upcomingExpanded
    this.setData({
      upcomingExpanded: expanded,
      upcomingDisplay: expanded ? this.data.upcomingList : this.data.upcomingList.slice(0, this.data.upcomingPreview)
    })
  },

  mapUpcoming(item) {
    return {
      activityId: item.activityId,
      activityName: item.activityName || '未命名活动',
      typeName: item.activityTypeName || '',
      statusName: item.activityStatusName || '',
      timeText: format.activityTime(item),
      placeText: item.location || '地点待定',
      startHint: format.startHint(item.startTime)
    }
  },

  onUpcomingTap(e) {
    const id = e.currentTarget.dataset.id
    if (!id) {
      return
    }
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + id })
  },

  /** 仅重试「即将开始」区块，不影响推荐与最新活动 */
  onUpcomingRetry() {
    this.loadUpcoming(this.retryAppend)
  },

  onQuickEntry(e) {
    const item = e.detail.item
    if (!item) {
      return
    }
    if (item.tab) {
      wx.switchTab({ url: item.tab })
      return
    }
    if (item.url) {
      wx.navigateTo({ url: item.url })
      return
    }
    if (item.scrollTo === 'recommend') {
      wx.pageScrollTo({ selector: '#recommend', duration: 200 })
      return
    }
    wx.showToast({ title: '该功能将在后续阶段开放', icon: 'none' })
  },

  onActivitySelect(e) {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + e.detail.id })
  },

  goActivityTab() {
    if (this.data.isOwner) wx.switchTab({ url: '/pages/activity/list/index' })
    else {
      const { activeTypeId, feedSort, listLoading, latestError } = this.data
      const cached = this.feedPage
      const page = !listLoading && !latestError && cached && cached.expires > Date.now()
        && (cached.query.typeId || null) === activeTypeId && cached.query.sort === feedSort
        ? cached.result : null
      browse.openList({ keyword: '', activeTypeId, sort: feedSort, page })
    }
  }
}, 'upcomingList')))
