/**
 * 站内通知列表
 *
 * 真实接口：GET /api/notice/page、GET /api/notice/unread-count、
 *           PUT /api/notice/{id}/read、PUT /api/notice/read-all。
 * 通知是否已读、能否标记为已读全部由后端判定；前端只展示后端返回值。
 *
 * 公告通知点击后进入 pages/notice/detail/index，列表摘要仍可截断，
 * 完整正文由详情页展示；公告已读由详情页首次打开时按现有接口处理。
 */

const auth = require('../../utils/auth')
const noticeApi = require('../../api/notice')
const noticeDetailCache = require('../../utils/notice-detail-cache')
const format = require('../../utils/format')

const PAGE_SIZE = 15
const TYPE_LABELS = {
  ACTIVITY_APPROVED: '审核通过',
  ACTIVITY_REJECTED: '审核驳回',
  ACTIVITY_POSTPONED: '活动延期',
  ACTIVITY_CHANGED: '活动变更',
  ACTIVITY_CANCELLED: '活动取消',
  REGISTRATION_PENDING_CONFIRM: '报名待确认',
  REGISTRATION_AUTO_CANCELLED: '报名自动取消',
  ACTIVITY_OWNER_ASSIGNED: '负责人指派',
  ACTIVITY_OWNER_TRANSFERRED: '负责人转交',
  ACTIVITY_OWNER_REMOVED: '负责人变更',
  ANNOUNCEMENT: '公告'
}

/** 公告通知：类型或业务类型任一命中即可进入公告详情 */
function isAnnouncement(item) {
  return !!item && (item.noticeType === 'ANNOUNCEMENT' || item.bizType === 'ANNOUNCEMENT')
}

const pageGuard = require('../../utils/page-guard')

Page(pageGuard({
  data: {
    filter: 'all',
    onlyAnnouncement: false,
    list: [],
    total: 0,
    unread: 0,
    pageNum: 1,
    loading: false,
    finished: false,
    firstLoaded: false,
    errorMessage: '',
    footerError: false
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
  },

  onShow() {
    if (!auth.isLogin()) {
      return
    }
    this.refresh()
  },

  onPullDownRefresh() {
    this.refresh().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onReachBottom() {
    if (this.data.loading || this.data.finished || this.data.footerError || !this.data.firstLoaded) {
      return
    }
    this.setData({ pageNum: this.data.pageNum + 1 })
    this.fetch(false)
  },

  toggleAnnouncement() {
    this.setData({ onlyAnnouncement: !this.data.onlyAnnouncement })
    this.refresh()
  },

  switchFilter(e) {
    const filter = e.currentTarget.dataset.filter
    if (filter === this.data.filter) {
      return
    }
    this.setData({ filter: filter })
    this.refresh()
  },

  refresh() {
    // 加载中切换筛选/下拉刷新：记录待刷新，当前请求结束后按最新筛选条件重来
    if (this.data.loading) {
      this.pendingRefresh = true
      return Promise.resolve()
    }
    this.pendingRefresh = false
    this.setData({ pageNum: 1, finished: false, footerError: false, errorMessage: '' })
    return this.fetch(true)
  },

  /** 底部「加载失败，点击重试」 */
  onFooterRetry() {
    this.refresh()
  },

  fetch(reset) {
    const that = this
    // 请求序号：切换「全部/未读」时忽略先前请求的迟到响应
    const seq = (this.reqSeq || 0) + 1
    this.reqSeq = seq
    this.setData({ loading: true })
    const params = { pageNum: this.data.pageNum, pageSize: PAGE_SIZE }
    if (this.data.filter === 'unread') {
      params.readStatus = 0
    }
    if (this.data.filter === 'changes') params.noticeType = 'ACTIVITY_CHANGED'
    if (this.data.onlyAnnouncement) {
      params.noticeType = 'ANNOUNCEMENT'
    }
    return noticeApi.page(params).then(function (res) {
      if (seq !== that.reqSeq) {
        return
      }
      const rows = (res && res.rows) || []
      const mapped = rows.map(function (item) {
        return {
          id: item.id,
          noticeType: item.noticeType,
          typeLabel: TYPE_LABELS[item.noticeType] || item.noticeType,
          title: item.title,
          content: item.content,
          timeText: format.fullDateTime(item.createTime) || item.createTime || '',
          readStatus: item.readStatus,
          targetText: item.targetText || item.targetDesc || item.targetName || '',
          bizType: item.bizType,
          bizId: item.bizId
        }
      })
      const list = reset ? mapped : that.data.list.concat(mapped)
      that.setData({
        list: list,
        total: (res && res.total) || 0,
        loading: false,
        firstLoaded: true,
        errorMessage: '',
        footerError: false,
        finished: rows.length === 0 || list.length >= ((res && res.total) || 0)
      })
      that.loadUnread()
    }).catch(function (err) {
      if (seq !== that.reqSeq) {
        return
      }
      const hasList = that.data.list.length > 0
      that.setData({
        loading: false,
        firstLoaded: true,
        // 已有通知时保留列表，底部提供重试，避免误显示「没有更多了」
        errorMessage: hasList ? '' : ((err && err.message) || '加载失败，请稍后重试'),
        footerError: hasList,
        finished: hasList ? false : true
      })
    }).then(function () {
      if (seq === that.reqSeq && that.pendingRefresh) {
        that.pendingRefresh = false
        that.refresh()
      }
    })
  },

  loadUnread() {
    const that = this
    noticeApi.unreadCount().then(function (count) {
      that.setData({ unread: count || 0 })
    }).catch(function () {
      // 未读数失败不影响列表
    })
  },

  onItemTap(e) {
    const item = this.data.list[e.currentTarget.dataset.index]
    if (!item) {
      return
    }

    // 公告进入独立详情页。已读状态由详情页首次打开时按现有接口处理，
    // 列表这里不提前标记，避免详情页误以为已经标记成功。
    if (isAnnouncement(item)) {
      noticeDetailCache.put(item)
      wx.navigateTo({
        url: '/pages/notice/detail/index?id=' + item.id,
        fail: function () {
          noticeDetailCache.clear()
        }
      })
      return
    }

    const that = this
    const goDetail = function () {
      if (item.bizType === 'ACTIVITY' && item.bizId) {
        wx.navigateTo({ url: '/pages/activity/detail/index?id=' + item.bizId })
      }
    }
    if (item.readStatus === 0) {
      noticeApi.markRead(item.id).then(function () {
        that.refresh()
        goDetail()
      }).catch(function () {
        // 标记失败也允许查看
        goDetail()
      })
      return
    }
    goDetail()
  },

  markAllRead() {
    const that = this
    if (!this.data.unread) {
      return
    }
    noticeApi.markAllRead().then(function () {
      wx.showToast({ title: '已全部标为已读', icon: 'none' })
      that.refresh()
    }).catch(function () {
      // request.js 已提示
    })
  },

  onRetry() {
    this.refresh()
  }
}))
