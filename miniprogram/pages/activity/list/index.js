/**
 * 活动列表（Tab 2）
 *
 * 学生浏览活动的主入口：搜索 + 类型筛选 + 分页加载。
 *
 * 全部走真实接口：
 *   - GET /api/activity/page      活动分页（后端按角色收口数据范围）
 *   - GET /api/activity/type/page 类型字典（类型数量以后端实际数据为准，前端不写死）
 */

const auth = require('../../../utils/auth')
const activityApi = require('../../../api/activity')

const PAGE_SIZE = 10
const SEARCH_DEBOUNCE = 400

Page({
  data: {
    keyword: '',
    types: [],
    activeTypeId: null,
    list: [],
    total: 0,
    pageNum: 1,
    loading: false,
    finished: false,
    firstLoaded: false,
    errorMessage: ''
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.loadTypes()
    this.refresh()
  },

  onUnload() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
  },

  onPullDownRefresh() {
    const that = this
    this.refresh().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onReachBottom() {
    this.loadMore()
  },

  /** 类型字典：动态读取，不硬编码类型名称与数量 */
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

  refresh() {
    if (this.data.loading) {
      return Promise.resolve()
    }
    this.setData({ pageNum: 1, finished: false })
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
    this.setData({ loading: true, errorMessage: '' })

    const params = { pageNum: this.data.pageNum, pageSize: PAGE_SIZE }
    if (this.data.keyword) {
      params.keyword = this.data.keyword
    }
    if (this.data.activeTypeId) {
      params.typeId = this.data.activeTypeId
    }

    return activityApi.pageActivities(params).then(function (res) {
      const rows = (res && res.rows) || []
      const total = (res && res.total) || 0
      const list = reset ? rows : that.data.list.concat(rows)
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
        // 仅在没有任何数据可展示时才整页提示错误，避免下拉刷新失败把已有列表清空
        errorMessage: that.data.list.length ? '' : ((err && err.message) || '加载失败，请稍后重试')
      })
    })
  },

  /** 网络/业务错误后重试 */
  onRetry() {
    this.refresh()
  },

  // ---------- 搜索 ----------

  onKeywordInput(e) {
    const value = e.detail.value
    this.setData({ keyword: value })
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    const that = this
    this.searchTimer = setTimeout(function () {
      that.refresh()
    }, SEARCH_DEBOUNCE)
  },

  onKeywordConfirm() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    this.refresh()
  },

  onClearKeyword() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    this.setData({ keyword: '' })
    this.refresh()
  },

  // ---------- 类型筛选 ----------

  onTypeTap(e) {
    const id = Number(e.currentTarget.dataset.id)
    this.setData({ activeTypeId: id > 0 ? id : null })
    this.refresh()
  },

  onActivitySelect(e) {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + e.detail.id })
  }
})
