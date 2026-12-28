/**
 * 公告详情
 *
 * 数据来源：
 *   - 正常入口：通知列表点击公告时，把列表接口返回的完整通知对象放入
 *     utils/notice-detail-cache，详情页直接展示，避免重复请求。
 *   - 直接打开/页面重建：后端没有面向接收人的单条通知详情接口，因此复用
 *     现有 GET /api/notice/page（noticeType=ANNOUNCEMENT）分页查找该通知。
 *     不新增后端接口、不修改公告查询规则。
 *
 * 已读：
 *   页面首次打开时，对未读公告调用现有 PUT /api/notice/{id}/read。
 *   成功后才显示已读；失败保留未读状态并展示错误与重试。
 */

const auth = require('../../../utils/auth')
const noticeApi = require('../../../api/notice')
const format = require('../../../utils/format')
const noticeDetailCache = require('../../../utils/notice-detail-cache')

const pageGuard = require('../../../utils/page-guard')

const PAGE_SIZE = 100
const MAX_PAGES = 20

/** 通知对象 → 详情展示模型，只做字段整理，不改变公告业务规则 */
function normalizeNotice(item) {
  const source = item || {}
  return {
    id: source.id,
    noticeType: source.noticeType || 'ANNOUNCEMENT',
    typeLabel: source.typeLabel || '公告',
    title: source.title || '公告',
    content: source.content || '',
    timeText: source.timeText || format.fullDateTime(source.createTime) || source.createTime || '',
    readStatus: Number(source.readStatus) === 1 ? 1 : 0,
    targetText: source.targetText || source.targetDesc || source.targetName || '',
    bizType: source.bizType,
    bizId: source.bizId
  }
}

Page(pageGuard({
  data: {
    noticeId: null,
    loading: true,
    notFound: false,
    errorMessage: '',
    notice: null,
    readStatus: 0,
    markingRead: false,
    readError: ''
  },

  onLoad(options) {
    this._unloaded = false
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }

    const id = Number(options && options.id)
    if (!id) {
      this.setData({
        loading: false,
        notFound: true,
        errorMessage: '公告不存在或已失效'
      })
      return
    }
    this.setData({ noticeId: id })
    this.loadNotice()
  },

  onUnload() {
    this._unloaded = true
    noticeDetailCache.clear()
  },

  /**
   * 加载公告：先取列表点击时传入的缓存，缓存不存在时按公告类型分页查找。
   * 不新增接口，也不向 URL 传递长正文。
   */
  loadNotice() {
    const id = this.data.noticeId
    if (!id) {
      this.setData({
        loading: false,
        notFound: true,
        errorMessage: '公告不存在或已失效'
      })
      return Promise.resolve()
    }

    this.setData({
      loading: true,
      notFound: false,
      errorMessage: '',
      readError: ''
    })

    const cached = noticeDetailCache.get(id)
    if (cached) {
      this.renderNotice(cached)
      return Promise.resolve()
    }
    return this.fetchNoticeFromList(id)
  },

  /**
   * 缓存未命中时复用通知分页接口查找公告。
   * 公告总量通常很小；设置页数上限避免异常数据导致无界请求。
   */
  fetchNoticeFromList(id) {
    const that = this

    function fetchPage(pageNum) {
      if (pageNum > MAX_PAGES) {
        return Promise.resolve(null)
      }
      return noticeApi.page({
        pageNum: pageNum,
        pageSize: PAGE_SIZE,
        noticeType: 'ANNOUNCEMENT'
      }).then(function (res) {
        const rows = (res && res.rows) || []
        for (let i = 0; i < rows.length; i++) {
          if (String(rows[i].id) === String(id)) {
            return rows[i]
          }
        }
        const total = Number(res && res.total) || 0
        if (!rows.length || pageNum * PAGE_SIZE >= total) {
          return null
        }
        return fetchPage(pageNum + 1)
      })
    }

    return fetchPage(1).then(function (found) {
      if (that._unloaded) {
        return
      }
      if (!found) {
        that.setData({
          loading: false,
          notFound: true,
          errorMessage: '公告不存在或已失效'
        })
        return
      }
      that.renderNotice(found)
    }).catch(function (err) {
      if (that._unloaded || (err && err.code === 401)) {
        return
      }
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '公告加载失败，请稍后重试'
      })
    })
  },

  renderNotice(item) {
    const notice = normalizeNotice(item)
    noticeDetailCache.put(notice)
    this.setData({
      loading: false,
      notFound: false,
      errorMessage: '',
      notice: notice,
      readStatus: notice.readStatus
    })
    this.markReadIfNeeded()
  },

  /** 首次打开未读公告时调用现有单条已读接口；失败不改变未读状态 */
  markReadIfNeeded() {
    const notice = this.data.notice
    if (!notice || notice.readStatus === 1 || this.data.markingRead) {
      return Promise.resolve()
    }

    const that = this
    const id = notice.id
    this.setData({ markingRead: true, readError: '' })

    return noticeApi.markRead(id, { showError: false }).then(function () {
      if (that._unloaded || !that.data.notice || String(that.data.notice.id) !== String(id)) {
        return
      }
      const updated = Object.assign({}, that.data.notice, { readStatus: 1 })
      noticeDetailCache.put(updated)
      noticeDetailCache.markRead(id)
      that.setData({
        notice: updated,
        readStatus: 1,
        markingRead: false,
        readError: ''
      })
    }).catch(function (err) {
      if (that._unloaded || !that.data.notice || String(that.data.notice.id) !== String(id)) {
        return
      }
      that.setData({
        markingRead: false,
        readError: (err && err.message) || '标记已读失败，请稍后重试'
      })
    })
  },

  onRetryMarkRead() {
    if (this.data.readStatus === 1) {
      return
    }
    this.markReadIfNeeded()
  },

  /** 加载失败/公告不存在时重新尝试 */
  onRetry() {
    if (!this.data.noticeId) {
      this.onBack()
      return
    }
    this.loadNotice()
  },

  onBack() {
    wx.navigateBack({
      fail() {
        wx.reLaunch({ url: '/pages/notice/index' })
      }
    })
  }
}))
