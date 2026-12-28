/**
 * 活动负责人 · 签到管理
 *
 * 复用后端现有能力：
 *   GET  /api/activity/page                                  负责人可见活动（按 creator_id 收口）
 *   GET  /api/activity/{id}/attendance/stats                 签到统计
 *   GET  /api/activity/{id}/registration/page                有效报名 + 签到状态 + 分页
 *   POST /api/activity/{id}/attendance/manual                代签到（后端完成全部校验）
 *   DELETE /api/activity/{id}/attendance/{registrationId}    撤销签到（按报名记录 ID）
 *
 * 名单接口固定传 status=1，只查有效报名；attendanceStatus 由后端筛选，
 * 签到状态只使用后端返回的 attendanceStatus/checkTime，不在前端推断。
 *
 * 权限：
 *   - 页面入口只对 ACTIVITY_OWNER 展示；
 *   - 页面内再次校验角色；
 *   - 活动列表、签到统计、名单、签到/撤销操作均由后端再次校验活动归属。
 *
 * 撤销签到只对后端允许的活动状态（已发布/进行中/已结束）和已签到记录展示入口；
 * 是否成功、原因是否合法、记录是否存在全部以后端校验为准。
 */

const auth = require('../../../utils/auth')
const userStore = require('../../../store/user')
const activityApi = require('../../../api/activity')
const registrationApi = require('../../../api/registration')
const attendanceApi = require('../../../api/attendance')
const format = require('../../../utils/format')
const pageGuard = require('../../../utils/page-guard')

const PAGE_SIZE = 10
const SEARCH_DEBOUNCE = 400
const ACTIVITY_PAGE_SIZE = 100

const ATTENDANCE_TABS = [
  { key: 'all', label: '全部', attendanceStatus: null },
  { key: '0', label: '未签到', attendanceStatus: 0 },
  { key: '1', label: '已签到', attendanceStatus: 1 }
]

/** 操作失败用弹窗完整展示后端 message */
function showActionError(err) {
  if (err && err.code === 401) {
    return
  }
  wx.showModal({
    title: '操作失败',
    content: (err && err.message) || '签到失败，请稍后重试',
    showCancel: false,
    confirmText: '知道了'
  })
}

function rateText(rate, registered) {
  if (!registered) {
    return '0%'
  }
  const value = Number(rate)
  return Number.isFinite(value) ? value.toFixed(1) + '%' : '0%'
}

/** 统计说明：不把未结束活动的未签到人数描述成最终缺席 */
function scopeNote(status) {
  if (status === 4) {
    return '活动已结束，未签到人数为最终统计结果。'
  }
  if (status === 6) {
    return '活动已归档，未签到人数为最终统计结果。'
  }
  if (status === 5) {
    return '活动已取消，统计基于当前保留的有效报名与签到记录。'
  }
  if (status === 2 || status === 3) {
    return '活动尚未结束，当前为实时签到统计；未签到人数不是最终缺席人数。'
  }
  return '活动尚未发布，当前统计仅供参考。'
}

/**
 * 撤销签到入口的轻量前置判断。
 * 后端 revokeSignIn 只允许活动状态为已发布(2)/进行中(3)/已结束(4)，
 * 且该报名存在签到记录；活动已取消/已归档/未发布不展示入口。
 * 最终是否可撤销仍以服务端校验为准。
 */
function canRevokeSignIn(row, activity) {
  if (row.attendanceStatus !== true) {
    return false
  }
  const status = Number(activity.status)
  return status === 2 || status === 3 || status === 4
}

function decorate(row, activity) {
  const major = row.majorName || ''
  const className = row.className || ''
  const signed = row.attendanceStatus === true
  return Object.assign({}, row, {
    registrationId: row.id,
    studentName: row.studentName || '—',
    studentNo: row.studentNo || '—',
    majorName: major || '—',
    className: className || '—',
    majorClassText: [major, className].filter(Boolean).join(' · ') || '—',
    signed: signed,
    checkinText: signed ? '已签到' : '未签到',
    checkinClass: signed ? 'tag tag-success' : 'tag tag-warning',
    registerTimeText: format.fullDateTime(row.registerTime) || '—',
    checkTimeText: format.fullDateTime(row.checkTime) || '—',
    canRevoke: canRevokeSignIn(row, activity)
  })
}

Page(pageGuard({
  data: {
    forbidden: false,

    activities: [],
    activityIndex: -1,
    activityId: null,
    activityName: '',
    activityMeta: '',
    activityStatus: null,
    activityError: '',
    scopeNote: '',

    attendanceTabs: ATTENDANCE_TABS,
    activeAttendance: 'all',
    keyword: '',

    list: [],
    total: 0,
    pageNum: 1,
    loading: false,
    firstLoaded: false,
    finished: false,
    errorMessage: '',
    footerError: false,

    stats: { registered: 0, signed: 0, unsigned: 0, rate: 0 },
    rateText: '0%',
    statsLoading: false,
    statsError: '',

    signingId: null,

    /** 撤销签到弹窗 */
    revokeVisible: false,
    revokeTarget: null,
    revokeReason: '',
    revokeLoading: false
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
    wx.showToast({ title: '无权访问签到管理', icon: 'none' })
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
          scopeNote: '',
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
        scopeNote: scopeNote(selected.status)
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
      scopeNote: scopeNote(activity.status),
      list: [],
      total: 0,
      pageNum: 1,
      firstLoaded: false,
      finished: false,
      errorMessage: '',
      footerError: false,
      revokeVisible: false,
      revokeTarget: null,
      revokeReason: '',
      revokeLoading: false
    })
    this.loadStats()
    this.reloadList()
  },

  // ---------- 筛选 / 搜索 ----------

  onAttendanceTab(e) {
    const key = e.currentTarget.dataset.key
    if (!key || key === this.data.activeAttendance) {
      return
    }
    this.setData({ activeAttendance: key })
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

  // ---------- 名单 ----------

  reloadList() {
    if (!this.data.activityId) {
      return Promise.resolve()
    }
    if (this.data.loading) {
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

    const tab = ATTENDANCE_TABS.filter(function (item) {
      return item.key === that.data.activeAttendance
    })[0]
    const params = {
      pageNum: this.data.pageNum,
      pageSize: PAGE_SIZE,
      // 只查有效报名；待确认/已取消报名不会出现在签到名单中
      status: 1
    }
    if (tab && tab.attendanceStatus !== null) {
      params.attendanceStatus = tab.attendanceStatus
    }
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
      const activity = { status: that.data.activityStatus }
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
        errorMessage: hasList ? '' : ((err && err.message) || '签到名单加载失败'),
        footerError: hasList,
        finished: hasList ? false : true
      })
    }).then(function () {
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
    return attendanceApi.stats(activityId).then(function (res) {
      if (seq !== that.statsSeq || activityId !== that.data.activityId) {
        return
      }
      const data = res || {}
      that.setData({
        stats: {
          registered: data.registered || 0,
          signed: data.signed || 0,
          unsigned: data.unsigned || 0,
          rate: data.rate || 0
        },
        rateText: rateText(data.rate, data.registered)
      })
    }).catch(function (err) {
      if (seq !== that.statsSeq || activityId !== that.data.activityId) {
        return
      }
      that.setData({ statsError: (err && err.message) || '签到统计加载失败' })
    }).then(function () {
      if (seq === that.statsSeq) {
        that.setData({ statsLoading: false })
      }
    })
  },

  onRetryStats() {
    this.loadStats()
  },

  // ---------- 签到 ----------

  onSignTap(e) {
    const registrationId = Number(e.currentTarget.dataset.id)
    if (!registrationId || this.data.signingId) {
      return
    }
    const row = this.data.list.filter(function (item) {
      return item.registrationId === registrationId
    })[0]
    if (!row || row.signed) {
      return
    }

    const that = this
    this.setData({ signingId: registrationId })
    wx.showModal({
      title: '为' + row.studentName + '补签到',
      editable: true,
      placeholderText: '请输入补签到原因',
      confirmText: '确认签到',
      cancelText: '取消',
      success(res) {
        if (!res.confirm) {
          that.setData({ signingId: null })
          return
        }
        const reason = (res.content || '').trim()
        if (!reason) {
          that.setData({ signingId: null })
          return wx.showToast({ title: '请填写补签到原因', icon: 'none' })
        }
        attendanceApi.manualSignIn(that.data.activityId, registrationId, reason).then(function () {
          wx.showToast({ title: '签到成功', icon: 'success' })
          that.setData({ signingId: null })
          that.loadStats()
          that.reloadList()
        }).catch(function (err) {
          that.setData({ signingId: null })
          showActionError(err)
        })
      },
      fail() {
        that.setData({ signingId: null })
      }
    })
  },

  // ---------- 撤销签到 ----------

  /** 已签到且活动状态允许时打开撤销弹窗 */
  openRevokeSignIn(e) {
    if (this.data.revokeLoading) {
      return
    }
    const registrationId = Number(e.currentTarget.dataset.id)
    const row = this.data.list.filter(function (item) {
      return item.registrationId === registrationId
    })[0]
    const currentActivity = { status: this.data.activityStatus }
    if (!row || !row.canRevoke || !canRevokeSignIn(row, currentActivity)) {
      return
    }
    this.setData({
      revokeVisible: true,
      revokeTarget: row,
      revokeReason: ''
    })
  },

  closeRevoke() {
    if (this.data.revokeLoading) {
      return
    }
    this.setData({
      revokeVisible: false,
      revokeTarget: null,
      revokeReason: ''
    })
  },

  onRevokeReasonInput(e) {
    this.setData({ revokeReason: e.detail.value })
  },

  noop() {},

  /**
   * 提交撤销签到：后端要求非空原因，路径参数是报名记录 ID。
   * 成功后才关闭弹窗并刷新统计/当前页列表；失败保留弹窗与列表原状态。
   */
  submitRevoke() {
    const target = this.data.revokeTarget
    if (!target || this.data.revokeLoading) {
      return
    }
    const reason = (this.data.revokeReason || '').trim()
    if (!reason) {
      wx.showToast({ title: '请填写撤销原因', icon: 'none' })
      return
    }

    const that = this
    const activityId = this.data.activityId
    this.setData({ revokeLoading: true })
    attendanceApi.revokeSignIn(activityId, target.registrationId, reason).then(function () {
      wx.showToast({ title: '已撤销签到', icon: 'success' })
      that.setData({
        revokeLoading: false,
        revokeVisible: false,
        revokeTarget: null,
        revokeReason: ''
      })
      that.loadStats()
      that.refreshAfterRevoke()
    }).catch(function (err) {
      that.setData({ revokeLoading: false })
      showActionError(err)
    })
  },

  /** 撤销成功后保留当前页码与筛选条件；当前页被清空时回退一页 */
  refreshAfterRevoke() {
    const that = this
    const page = this.data.pageNum
    return this.fetchList(true).then(function () {
      if (!that.data.errorMessage && !that.data.list.length && page > 1) {
        that.setData({ pageNum: page - 1 })
        return that.fetchList(true)
      }
    })
  }
}))
