/**
 * 活动负责人 · 报名管理
 *
 * 只复用后端现有接口，不新增报名规则：
 *   GET  /api/activity/page                                  负责人可见活动（后端按 creator_id 收口）
 *   GET  /api/activity/{id}/registration/page                报名名单（keyword/status/分页）
 *   GET  /api/activity/{id}/registration/stats               报名状态统计
 *   PUT  /api/activity/{id}/registration/{rid}/cancel         已报名 → 已取消（原因必填）
 *   POST /api/activity/{id}/registration/{rid}/confirm        待确认 → 已报名
 *   PUT  /api/activity/{id}/registration/{rid}/pending-cancel 待确认 → 已取消（原因必填）
 *
 * 权限边界：
 *   - 页面入口只对 ACTIVITY_OWNER 展示；
 *   - 页面内再次校验角色，学生手动输入路径也不能进入；
 *   - 活动列表由后端按当前负责人过滤，报名接口继续执行活动归属校验，
 *     手动篡改 activityId 会被后端 403 拒绝。
 *
 * 业务规则边界：
 *   - status=2 展示待确认的确认/取消；status=1 且后端允许时展示取消报名；
 *   - 是否展示取消入口只做与后端一致的轻量前置判断，最终仍由后端校验；
 *   - 确认/取消是否成功、失败原因全部以后端为准；
 *   - 不在本地伪造状态，成功后才刷新列表和统计。
 */

const auth = require('../../../utils/auth')
const userStore = require('../../../store/user')
const activityApi = require('../../../api/activity')
const registrationApi = require('../../../api/registration')
const format = require('../../../utils/format')
const pageGuard = require('../../../utils/page-guard')

const PAGE_SIZE = 10
const SEARCH_DEBOUNCE = 400
const CANCEL_REASON_MAX = 500
const ACTIVITY_PAGE_SIZE = 100

const STATUS_TABS = [
  { key: 'all', label: '全部', status: null },
  { key: '1', label: '已报名', status: 1 },
  { key: '2', label: '待确认', status: 2 },
  { key: '0', label: '已取消', status: 0 }
]

/** 操作失败用弹窗完整展示后端 message，避免 toast 截断长文案 */
function showActionError(err) {
  // 401 已由 request.js 清理登录态并跳转，避免在登录页上再叠一层弹窗
  if (err && err.code === 401) {
    return
  }
  wx.showModal({
    title: '操作失败',
    content: (err && err.message) || '操作失败，请稍后重试',
    showCancel: false,
    confirmText: '知道了'
  })
}

function statusClass(status) {
  if (status === 1) {
    return 'tag tag-success'
  }
  if (status === 2) {
    return 'tag tag-warning'
  }
  return 'tag'
}

/** 活动是否已结束：状态=已结束，或结束时间已到（与后端 hasEnded 口径一致） */
function hasEnded(activity) {
  if (Number(activity.status) === 4) {
    return true
  }
  const end = format.toTimestamp(activity.endTime)
  return end !== null && Date.now() >= end
}

/**
 * 已确认报名的取消入口是否展示。
 * 与后端 cancelByManager 的前置条件保持一致：status=1、未签到、
 * 活动未取消/未归档且未结束；最终仍以后端校验为准。
 */
function canCancelRegistration(row, activity) {
  if (Number(row.status) !== 1) {
    return false
  }
  if (row.attendanceStatus) {
    return false
  }
  const activityStatus = Number(activity.status)
  if (activityStatus === 5 || activityStatus === 6) {
    return false
  }
  return !hasEnded(activity)
}

/** 已确认报名不可取消时的说明，用于详情弹层 */
function cancelBlockedText(row, activity) {
  if (Number(row.status) !== 1) {
    return ''
  }
  const activityStatus = Number(activity.status)
  if (activityStatus === 5) {
    return '活动已取消，无法代取消报名。'
  }
  if (activityStatus === 6) {
    return '活动已归档，无法代取消报名。'
  }
  if (hasEnded(activity)) {
    return '活动已结束，无法代取消报名。'
  }
  if (row.attendanceStatus) {
    return '该学生已签到，请先撤销签到后再取消报名。'
  }
  return ''
}

/** 用列表/详情接口已返回的真实字段组装展示对象，不做业务推断 */
function decorate(row, activity) {
  const major = row.majorName || ''
  const className = row.className || ''
  return Object.assign({}, row, {
    activityName: activity.activityName || '',
    studentName: row.studentName || '—',
    studentNo: row.studentNo || '—',
    majorName: major || '—',
    gradeName: row.gradeName || '—',
    className: className || '—',
    majorClassText: [major, className].filter(Boolean).join(' · ') || '—',
    sourceText: row.sourceType === 'FORCED' ? '强制参与自动报名' : '学生自主报名',
    statusText: format.registrationText(row.status),
    statusClass: statusClass(row.status),
    registerTimeText: format.fullDateTime(row.registerTime) || '—',
    confirmTimeText: format.fullDateTime(row.confirmTime) || '—',
    cancelTimeText: format.fullDateTime(row.cancelTime) || '—',
    cancelReasonText: row.cancelReason || '—',
    // 签到状态只使用后端 attendanceStatus/checkTime，不从报名状态推断
    checkinText: row.attendanceStatus ? '已签到' : '未签到',
    checkinClass: row.attendanceStatus ? 'tag tag-success' : 'tag',
    checkTimeText: format.fullDateTime(row.checkTime) || '—',
    pending: row.status === 2,
    canCancel: canCancelRegistration(row, activity),
    cancelBlockedText: cancelBlockedText(row, activity)
  })
}

Page(pageGuard({
  data: {
    forbidden: false,

    /** 活动选择 */
    activities: [],
    activityIndex: -1,
    activityId: null,
    activityName: '',
    activityMeta: '',
    activityStatus: null,
    activityEndTime: '',
    activityError: '',

    /** 筛选 */
    statusTabs: STATUS_TABS,
    activeStatus: 'all',
    sourceType: '',
    sourceOptions: [{key:'',label:'全部来源'},{key:'FORCED',label:'强制参与'},{key:'SELF',label:'自主报名'}],
    keyword: '',

    /** 列表 */
    list: [],
    total: 0,
    pageNum: 1,
    loading: false,
    firstLoaded: false,
    finished: false,
    errorMessage: '',
    footerError: false,

    /** 统计（后端 /registration/stats） */
    stats: { total: 0, registered: 0, pending: 0, cancelled: 0 },
    statsLoading: false,
    statsError: '',

    /** 详情与操作 */
    detailVisible: false,
    detail: null,
    cancelVisible: false,
    cancelReason: '',
    actionLoading: false,

    /** 已确认报名的取消弹窗 */
    validCancelVisible: false,
    validCancelTarget: null,
    validCancelReason: '',
    validCancelLoading: false
  },

  onLoad(options) {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    if (!userStore.hasRole(userStore.ROLE_OWNER)) {
      this.denyAccess()
      return
    }
    this.loadInitial(options && options.activityId)
  },

  /** 从其他页面返回时刷新；首次 onShow 不重复请求 */
  onShow() {
    if (!this._initialized || this.data.forbidden) {
      return
    }
    this.refreshAll()
  },

  onUnload() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
  },

  onPullDownRefresh() {
    if (this.data.forbidden) {
      wx.stopPullDownRefresh()
      return Promise.resolve()
    }
    return this.refreshAll().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onReachBottom() {
    if (this.data.forbidden) {
      return
    }
    this.loadMore()
  },

  denyAccess() {
    this.setData({ forbidden: true, loading: false, firstLoaded: true })
    wx.showToast({ title: '无权访问报名管理', icon: 'none' })
    setTimeout(function () {
      wx.navigateBack({
        fail() {
          wx.reLaunch({ url: '/pages/home/index' })
        }
      })
    }, 500)
  },

  // ---------- 初始化 / 刷新 ----------

  loadInitial(preferredId) {
    const that = this
    this.setData({ loading: true, errorMessage: '' })
    return this.loadActivities(preferredId).then(function (selected) {
      if (!selected) {
        that.setData({ loading: false, firstLoaded: true })
        that._initialized = true
        return null
      }
      that.setData({ pageNum: 1, finished: false, footerError: false })
      return Promise.all([
        that.loadStats(),
        that.fetchList(true)
      ]).then(function () {
        that.setData({ loading: false, firstLoaded: true })
        that._initialized = true
        return selected
      })
    }).catch(function () {
      that.setData({ loading: false, firstLoaded: true })
      that._initialized = true
    })
  },

  refreshAll() {
    if (this.data.forbidden || this._refreshing) {
      return Promise.resolve()
    }
    this._refreshing = true
    const that = this
    const currentId = this.data.activityId
    return this.loadActivities(currentId).then(function (selected) {
      if (!selected) {
        return null
      }
      return Promise.all([
        that.loadStats(),
        that.reloadList()
      ])
    }).catch(function () {
      // loadActivities 已写入 activityError，这里不覆盖
      return null
    }).then(function () {
      that._refreshing = false
    })
  },

  // ---------- 活动选择 ----------

  loadActivities(preferredId) {
    const that = this
    this.setData({ activityError: '' })
    return this.fetchAllActivities(1, []).then(function (rows) {
      if (!rows.length) {
        that.setData({
          activities: [],
          activityIndex: -1,
          activityId: null,
          activityName: '',
          activityMeta: '',
          activityStatus: null,
          activityEndTime: '',
          list: [],
          total: 0,
          firstLoaded: true,
          finished: true
        })
        return null
      }

      const activities = rows.map(function (item) {
        const status = format.activityStatus(item)
        return {
          id: item.id,
          activityName: item.activityName,
          status: item.status,
          endTime: item.endTime,
          statusText: status.text,
          label: item.activityName + '（' + status.text + '）'
        }
      })

      let index = 0
      const wanted = Number(preferredId)
      if (wanted) {
        for (let i = 0; i < activities.length; i++) {
          if (activities[i].id === wanted) {
            index = i
            break
          }
        }
      }
      const selected = activities[index]
      that.setData({
        activities: activities,
        activityIndex: index,
        activityId: selected.id,
        activityName: selected.activityName,
        activityMeta: selected.statusText,
        activityStatus: selected.status,
        activityEndTime: selected.endTime
      })
      return selected
    }).catch(function (err) {
      that.setData({
        activityError: (err && err.message) || '活动列表加载失败',
        loading: false,
        firstLoaded: true
      })
      return null
    })
  },

  /** 负责人可见活动可能超过 100 条：按后端上限分批取全，避免选择器缺项 */
  fetchAllActivities(pageNum, acc) {
    const that = this
    return activityApi.pageActivities({
      pageNum: pageNum,
      pageSize: ACTIVITY_PAGE_SIZE
    }).then(function (res) {
      const rows = (res && res.rows) || []
      const total = (res && res.total) || 0
      const all = acc.concat(rows)
      if (rows.length && all.length < total) {
        return that.fetchAllActivities(pageNum + 1, all)
      }
      return all
    })
  },

  onActivityChange(e) {
    const index = Number(e.detail.value)
    const activity = this.data.activities[index]
    if (!activity || activity.id === this.data.activityId) {
      return
    }
    this.setData({
      activityIndex: index,
      activityId: activity.id,
      activityName: activity.activityName,
      activityMeta: activity.statusText,
      activityStatus: activity.status,
      activityEndTime: activity.endTime,
      list: [],
      total: 0,
      pageNum: 1,
      firstLoaded: false,
      finished: false,
      errorMessage: '',
      footerError: false,
      detailVisible: false,
      detail: null,
      validCancelVisible: false,
      validCancelTarget: null,
      validCancelReason: '',
      validCancelLoading: false
    })
    this.loadStats()
    this.reloadList()
  },

  // ---------- 筛选 ----------

  onSourceTap(e) {
    this.setData({ sourceType: e.currentTarget.dataset.key || '' })
    this.reloadList()
  },

  onStatusTap(e) {
    const key = e.currentTarget.dataset.key
    if (!key || key === this.data.activeStatus) {
      return
    }
    this.setData({ activeStatus: key })
    this.reloadList()
  },

  onKeywordInput(e) {
    this.setData({ keyword: e.detail.value })
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    const that = this
    this.searchTimer = setTimeout(function () {
      that.reloadList()
    }, SEARCH_DEBOUNCE)
  },

  onKeywordConfirm() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    this.reloadList()
  },

  onClearKeyword() {
    if (this.searchTimer) {
      clearTimeout(this.searchTimer)
    }
    if (!this.data.keyword) {
      return
    }
    this.setData({ keyword: '' })
    this.reloadList()
  },

  // ---------- 列表 ----------

  reloadList() {
    if (!this.data.activityId) {
      return Promise.resolve()
    }
    if (this.data.loading) {
      // 条件已变化：让在途请求的结果失效，待其结束后按最新条件重新查询
      this.pendingRefresh = true
      this.reqSeq = (this.reqSeq || 0) + 1
      return Promise.resolve()
    }
    this.pendingRefresh = false
    this.setData({ pageNum: 1, finished: false, footerError: false })
    return this.fetchList(true)
  },

  loadMore() {
    if (!this.data.activityId || this.data.loading || this.data.finished
        || this.data.footerError || !this.data.firstLoaded) {
      return
    }
    this.setData({ pageNum: this.data.pageNum + 1 })
    this.fetchList(false)
  },

  fetchList(reset) {
    const that = this
    const seq = (this.reqSeq || 0) + 1
    this.reqSeq = seq
    this.setData({ loading: true, errorMessage: '' })

    const tab = STATUS_TABS.filter(function (item) {
      return item.key === that.data.activeStatus
    })[0]
    const params = {
      pageNum: this.data.pageNum,
      pageSize: PAGE_SIZE
    }
    if (tab && tab.status !== null) {
      params.status = tab.status
    }
    if (this.data.sourceType) params.sourceType = this.data.sourceType
    const keyword = (this.data.keyword || '').trim()
    if (keyword) {
      params.keyword = keyword
    }

    return registrationApi.pageRegistrations(this.data.activityId, params).then(function (res) {
      if (seq !== that.reqSeq) {
        return
      }
      const rows = (res && res.rows) || []
      const total = (res && res.total) || 0
      const activity = {
        activityName: that.data.activityName,
        status: that.data.activityStatus,
        endTime: that.data.activityEndTime
      }
      const mapped = rows.map(function (item) {
        return decorate(item, activity)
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
    }).catch(function (err) {
      if (seq !== that.reqSeq) {
        return
      }
      const hasList = that.data.list.length > 0
      that.setData({
        loading: false,
        firstLoaded: true,
        errorMessage: hasList ? '' : ((err && err.message) || '报名名单加载失败'),
        footerError: hasList,
        finished: hasList ? false : true
      })
    }).then(function () {
      // 条件在请求期间变化时，旧请求即使被丢弃也必须触发补偿刷新
      if (that.pendingRefresh) {
        that.pendingRefresh = false
        that.reloadList()
      }
    })
  },

  onRetry() {
    this.refreshAll()
  },

  onFooterRetry() {
    this.reloadList()
  },

  // ---------- 统计 ----------

  loadStats() {
    if (!this.data.activityId) {
      return Promise.resolve()
    }
    const that = this
    const activityId = this.data.activityId
    const seq = (this.statsSeq || 0) + 1
    this.statsSeq = seq
    this.setData({ statsLoading: true, statsError: '' })
    return registrationApi.stats(activityId).then(function (res) {
      if (seq !== that.statsSeq || activityId !== that.data.activityId) {
        return
      }
      const data = res || {}
      that.setData({
        stats: {
          forcedCount: data.forcedCount || 0,
          selfCount: data.selfCount || 0,
          total: data.total || 0,
          registered: data.registered || 0,
          pending: data.pending || 0,
          cancelled: data.cancelled || 0
        }
      })
    }).catch(function (err) {
      if (seq !== that.statsSeq || activityId !== that.data.activityId) {
        return
      }
      that.setData({ statsError: (err && err.message) || '统计加载失败' })
    }).then(function () {
      if (seq === that.statsSeq) {
        that.setData({ statsLoading: false })
      }
    })
  },

  onRetryStats() {
    this.loadStats()
  },

  // ---------- 详情 ----------

  onRecordTap(e) {
    const id = Number(e.currentTarget.dataset.id)
    const row = this.data.list.filter(function (item) {
      return item.id === id
    })[0]
    if (!row) {
      return
    }
    this.setData({ detailVisible: true, detail: row })
  },

  closeDetail() {
    if (this.data.actionLoading) {
      return
    }
    this.setData({ detailVisible: false, detail: null })
  },

  noop() {},

  // ---------- 待确认处理 ----------

  onConfirmPending() {
    const detail = this.data.detail
    if (!detail || detail.status !== 2 || this.data.actionLoading) {
      return
    }
    const that = this
    this.setData({ actionLoading: true })
    wx.showModal({
      title: '确认参加',
      content: '确认 ' + detail.studentName + ' 继续参加该活动吗？系统将重新校验名额与资格。',
      confirmText: '确认',
      cancelText: '取消',
      success(res) {
        if (!res.confirm) {
          that.setData({ actionLoading: false })
          return
        }
        registrationApi.confirmPending(that.data.activityId, detail.id).then(function () {
          wx.showToast({ title: '已确认参加', icon: 'success' })
          that.afterActionSuccess()
        }).catch(function (err) {
          that.setData({ actionLoading: false })
          showActionError(err)
        })
      },
      fail() {
        that.setData({ actionLoading: false })
      }
    })
  },

  openCancelPending() {
    if (!this.data.detail || this.data.detail.status !== 2 || this.data.actionLoading) {
      return
    }
    this.setData({ cancelVisible: true, cancelReason: '' })
  },

  closeCancelPending() {
    if (this.data.actionLoading) {
      return
    }
    this.setData({ cancelVisible: false, cancelReason: '' })
  },

  onCancelReasonInput(e) {
    this.setData({ cancelReason: e.detail.value })
  },

  submitCancelPending() {
    if (!this.data.detail || this.data.actionLoading) {
      return
    }
    const reason = (this.data.cancelReason || '').trim()
    if (!reason) {
      wx.showToast({ title: '请填写取消原因', icon: 'none' })
      return
    }
    if (reason.length > CANCEL_REASON_MAX) {
      wx.showToast({ title: '取消原因不能超过500字', icon: 'none' })
      return
    }

    const that = this
    const detail = this.data.detail
    this.setData({ actionLoading: true })
    registrationApi.cancelPending(this.data.activityId, detail.id, reason).then(function () {
      wx.showToast({ title: '已取消报名', icon: 'success' })
      that.setData({ cancelVisible: false, cancelReason: '' })
      that.afterActionSuccess()
    }).catch(function (err) {
      that.setData({ actionLoading: false })
      showActionError(err)
    })
  },

  // ---------- 已确认报名取消 ----------

  /** 从列表行或详情弹层打开代取消弹窗 */
  openCancelValid(e) {
    if (this.data.validCancelLoading) {
      return
    }
    const id = Number(e.currentTarget.dataset.id)
    const row = this.data.list.filter(function (item) {
      return item.id === id
    })[0]
    // 点击时按当前时间重新判断一次，活动刚好结束时不再打开取消弹窗。
    const currentActivity = {
      status: this.data.activityStatus,
      endTime: this.data.activityEndTime
    }
    if (!row || !row.canCancel || !canCancelRegistration(row, currentActivity)) {
      return
    }
    this.setData({
      validCancelVisible: true,
      validCancelTarget: row,
      validCancelReason: ''
    })
  },

  closeCancelValid() {
    if (this.data.validCancelLoading) {
      return
    }
    this.setData({
      validCancelVisible: false,
      validCancelTarget: null,
      validCancelReason: ''
    })
  },

  onValidCancelReasonInput(e) {
    this.setData({ validCancelReason: e.detail.value })
  },

  /**
   * 提交代取消有效报名。
   * 取消原因必填且最多 500 字；成功后才关闭弹窗并刷新列表/统计，
   * 失败时保留弹窗、原因和原报名状态，由后端 message 说明原因。
   */
  submitCancelValid() {
    const target = this.data.validCancelTarget
    if (!target || this.data.validCancelLoading) {
      return
    }
    const reason = (this.data.validCancelReason || '').trim()
    if (!reason) {
      wx.showToast({ title: '请填写取消原因', icon: 'none' })
      return
    }
    if (reason.length > CANCEL_REASON_MAX) {
      wx.showToast({ title: '取消原因不能超过500字', icon: 'none' })
      return
    }

    const that = this
    const activityId = this.data.activityId
    this.setData({ validCancelLoading: true })
    registrationApi.cancelByManager(activityId, target.id, reason).then(function () {
      wx.showToast({ title: '已取消报名', icon: 'success' })
      that.setData({
        validCancelLoading: false,
        validCancelVisible: false,
        validCancelTarget: null,
        validCancelReason: '',
        detailVisible: false,
        detail: null
      })
      that.loadStats()
      that.reloadList()
    }).catch(function (err) {
      that.setData({ validCancelLoading: false })
      showActionError(err)
    })
  },

  /** 操作成功：关闭详情并重新拉取当前活动的列表与统计 */
  afterActionSuccess() {
    this.setData({
      actionLoading: false,
      detailVisible: false,
      detail: null
    })
    this.loadStats()
    this.reloadList()
  }
}))
