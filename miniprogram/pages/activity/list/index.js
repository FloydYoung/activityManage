/**
 * 活动列表（Tab 2）
 *
 * 学生浏览活动的主入口：搜索 + 类型筛选 + 排序 + 分页加载。
 *
 * 全部走真实接口：
 *   - GET /api/activity/page      活动分页（后端按角色收口数据范围）
 *   - GET /api/activity/type/page 类型字典（类型数量以后端实际数据为准，前端不写死）
 *
 * 排序说明：
 *   - 最新：后端默认 order by activity.id desc
 *   - 热门：后端按真实「当前有效报名数」倒序（registration.status=1），
 *     没有热度字段时不伪造数据；接口不支持时仅保留真实可用的最新排序。
 */

const auth = require('../../../utils/auth')
const browse = require('../../../utils/activity-browse')
const users = require('../../../store/user')

const PAGE_SIZE = 10
const SEARCH_DEBOUNCE = 400

const pageGuard = require('../../../utils/page-guard')

Page(pageGuard({
  data: {
    /** 自定义导航栏 */
    statusBarHeight: 0,
    canGoBack: false,

    keyword: '',
    types: [],
    student: false,
    typeError: false,
    status: null,
    statusText: '',
    statusOptions: [
      { value: 2, label: '已发布' }, { value: 3, label: '进行中' },
      { value: 4, label: '已结束' }, { value: 6, label: '已归档' }
    ],
    activeTypeId: null,
    list: [],
    total: 0,
    pageNum: 1,
    loading: false,
    finished: false,
    firstLoaded: false,
    errorMessage: '',
    /** 已有列表时加载失败：底部显示可点击的重试入口，而不是误显示「没有更多了」 */
    footerError: false,

    /** 排序：latest=最新（默认），hot=热门（真实有效报名数） */
    sort: 'latest',
    sortOptions: [
      { key: 'latest', label: '最新' },
      { key: 'hot', label: '热门' }
    ],

    /** 类型过多时的展开/收起 */
    categoryExpanded: false,
    /** 筛选面板 */
    filterOpen: false
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.initNav()
    this.setData({ student: users.homeRole() === users.ROLE_STUDENT })
    this.loadTypes()
  },

  onShow() {
    const incoming = this.data.student && browse.takeQuery()
    if (incoming) {
      const { page, ...filters } = incoming
      this.setData({ ...filters, status: null, statusText: '', categoryExpanded: false, filterOpen: false })
      wx.pageScrollTo({ scrollTop: 0, duration: 0 })
      clearTimeout(this.searchTimer)
      this.searchTimer = null
      this.fetch(true, page)
    } else if (!this.started) {
      this.refresh()
    }
    this.started = true
  },

  onUnload() {
    this.disposed = true
    clearTimeout(this.searchTimer)
    this.reqSeq++
  },

  onPullDownRefresh() {
    Promise.all([this.loadTypes(true), this.refresh()]).finally(() => wx.stopPullDownRefresh())
  },

  onReachBottom() {
    if (!this.data.loading && !this.data.finished && !this.data.footerError && this.data.firstLoaded) {
      this.fetch(false)
    }
  },

  // ---------- 导航 ----------

  initNav() {
    let statusBarHeight = 0
    try {
      const info = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync()
      statusBarHeight = info.statusBarHeight || 0
    } catch (e) {
      statusBarHeight = 0
    }
    const pages = getCurrentPages()
    this.setData({
      statusBarHeight: statusBarHeight,
      canGoBack: pages.length > 1
    })
  },

  goBack() {
    wx.navigateBack()
  },

  // ---------- 类型字典 ----------

  loadTypes(refresh) {
    return browse.types(refresh === true).then(types => {
      if (!this.disposed) this.setData({ types, typeError: false })
    }).catch(() => {
      if (!this.disposed) this.setData({ typeError: true })
    })
  },

  refresh() {
    clearTimeout(this.searchTimer)
    this.searchTimer = null
    return this.fetch(true)
  },

  fetch(reset, initialPage) {
    const { keyword, sort, activeTypeId, status, student } = this.data
    const params = { pageNum: reset ? 1 : this.data.pageNum + 1, pageSize: PAGE_SIZE, sort }
    if (keyword.trim()) params.keyword = keyword.trim()
    if (activeTypeId) params.typeId = activeTypeId
    if (student && status !== null) params.status = status
    const signature = JSON.stringify({ ...params, pageNum: 1 })
    const seq = this.reqSeq = (this.reqSeq || 0) + 1
    const current = () => !this.disposed && seq === this.reqSeq
    if (signature !== this.signature) {
      this.setData({ list: [], firstLoaded: false, finished: false, total: 0 })
      this.signature = signature
    }
    this.setData({ loading: true, footerError: false, errorMessage: '' })
    const request = initialPage ? Promise.resolve(initialPage) : browse.visiblePage(params, student, current)
    return request.then(res => {
      if (!current()) return
      const seen = new Set(reset ? [] : this.data.list.map(row => row.id))
      const rows = res.rows.filter(row => !seen.has(row.id))
      const list = reset ? rows : this.data.list.concat(rows)
      this.setData({
        list, pageNum: res.pageNum, total: res.total, finished: res.finished,
        firstLoaded: true, loading: false
      })
    }).catch(err => {
      if (!current()) return
      const hasList = this.data.list.length > 0
      this.retryReset = reset
      this.setData({
        loading: false, firstLoaded: true, footerError: hasList, finished: !hasList,
        errorMessage: hasList ? '' : ((err && err.message) || '加载失败，请稍后重试')
      })
    })
  },

  onRetry() {
    if (!this.data.loading) this.refresh()
  },

  onFooterRetry() {
    if (!this.data.loading) this.fetch(this.retryReset)
  },

  onKeywordInput(e) {
    clearTimeout(this.searchTimer)
    this.reqSeq = (this.reqSeq || 0) + 1
    this.setData({ keyword: e.detail.value, loading: true, list: [], firstLoaded: false, errorMessage: '' })
    this.searchTimer = setTimeout(() => this.refresh(), SEARCH_DEBOUNCE)
  },

  onKeywordConfirm(e) {
    const keyword = e.detail.value.trim()
    const same = keyword === this.data.keyword.trim()
    if (this.data.student && keyword) browse.recent(keyword)
    this.setData({ keyword })
    if (same && !this.searchTimer && this.data.firstLoaded && !this.data.errorMessage) return
    this.refresh()
  },

  onClearKeyword() {
    this.setData({ keyword: '' })
    this.refresh()
  },

  resetFilters() {
    this.setData({ keyword: '', activeTypeId: null, status: null, statusText: '', sort: 'latest', filterOpen: false })
    this.refresh()
  },

  // ---------- 类型筛选 / 排序 ----------

  applyType(id) {
    if (this.data.activeTypeId === (id || null)) return
    this.setData({ activeTypeId: id > 0 ? id : null })
    this.refresh()
  },

  onTypeTap(e) {
    this.applyType(Number(e.currentTarget.dataset.id))
  },

  toggleCategory() {
    this.setData({ categoryExpanded: !this.data.categoryExpanded })
  },

  onSortTap(e) {
    const sort = e.currentTarget.dataset.sort
    if (sort === this.data.sort) {
      return
    }
    this.setData({ sort: sort })
    this.refresh()
  },

  // ---------- 筛选面板 ----------

  openFilter() {
    const { activeTypeId, sort, status } = this.data
    this.setData({ filterOpen: true, draftType: activeTypeId, draftSort: sort, draftStatus: status })
  },

  closeFilter() {
    this.setData({ filterOpen: false })
  },

  onSheetTypeTap(e) {
    this.setData({ draftType: Number(e.currentTarget.dataset.id) || null })
  },

  onSheetSortTap(e) {
    this.setData({ draftSort: e.currentTarget.dataset.sort })
  },

  onSheetStatusTap(e) {
    this.setData({ draftStatus: Number(e.currentTarget.dataset.status) || null })
  },

  applyFilter() {
    const d = this.data
    this.closeFilter()
    if (d.activeTypeId === d.draftType && d.status === d.draftStatus && d.sort === d.draftSort) return
    const option = d.statusOptions.find(item => item.value === d.draftStatus)
    this.setData({ activeTypeId: d.draftType, status: d.draftStatus, statusText: option ? option.label : '', sort: d.draftSort })
    this.refresh()
  },

  // 返回列表时只更新对应卡片，保留当前页、筛选和滚动位置。
  updateActivity(detail) {
    const index = this.data.list.findIndex(row => row.id === detail.id)
    if (index < 0) return
    if (this.data.student && (detail.status === 5 || detail.cancelReason || (this.data.status && detail.status !== this.data.status))) {
      this.setData({ list: this.data.list.filter(row => row.id !== detail.id) })
      if (!this.data.list.length && !this.data.finished) this.onReachBottom()
      return
    }
    const row = { ...this.data.list[index] }
    for (const key of Object.keys(row)) {
      if (detail[key] !== undefined) row[key] = detail[key]
    }
    this.setData({ ['list[' + index + ']']: row })
  },

  onActivitySelect(e) {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + e.detail.id })
  }
}))
