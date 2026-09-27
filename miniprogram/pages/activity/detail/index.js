/**
 * 活动详情（学生端业务闭环的核心页面）
 *
 * 真实接口：
 *   GET    /api/activity/{id}                          活动详情（含报名条件名称）
 *   GET    /api/activity/{id}/result/list              活动成果照片
 *   GET    /api/activity/{id}/registration/my          本人报名状态（STUDENT）
 *   GET    /api/activity/{id}/registration/conflict    报名前时间冲突预检（STUDENT）
 *   POST   /api/activity/{id}/registration             报名（STUDENT）
 *   DELETE /api/activity/{id}/registration             取消报名（STUDENT）
 *   GET    /api/activity/{id}/evaluation/my            本人评价（STUDENT）
 *
 * 职责边界：
 *   - 后端是唯一事实来源。按钮文案由「后端下发的活动状态 + 本人报名状态 + 本人评价状态」决定，
 *     前端不判断「活动是否结束」「是否签到」「是否具备报名资格」。
 *   - 报名/取消能否成功一律由后端判定，失败时原样展示后端 message（由 request.js 统一 toast）。
 *   - 冲突预检只是预检，前端不会把「无冲突」呈现为「一定可报名」。
 */

const auth = require('../../../utils/auth')
const userStore = require('../../../store/user')
const activityApi = require('../../../api/activity')
const registrationApi = require('../../../api/registration')
const evaluationApi = require('../../../api/evaluation')
const format = require('../../../utils/format')

Page({
  data: {
    activityId: null,
    detail: null,

    loading: true,
    errorMessage: '',
    isStudent: false,

    statusText: '',
    statusTheme: 'tag',
    statusLabel: '',
    timeText: '',
    signupText: '',
    quotaText: '',
    placeText: '',
    creatorText: '',

    conditions: [],
    results: [],

    /** 本人报名状态：null=未知或接口失败，undefined=仍在请求中 */
    registration: null,
    regStatusText: '',
    regTimeText: '',

    /** 冲突预检 */
    showConflict: false,
    conflictLoading: false,
    conflictStatus: '',
    conflicts: [],

    /** 本人评价 */
    evaluated: false,
    evaluation: null,
    evaluationText: '',

    /** 底部操作区 */
    showFooter: false,
    footerText: '',
    footerType: 'primary',
    footerDisabled: true,
    footerAction: ''
  },

  onLoad(options) {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    const id = Number(options && options.id)
    if (!id) {
      this.setData({ loading: false, errorMessage: '活动不存在' })
      return
    }
    this.setData({
      activityId: id,
      isStudent: userStore.homeRole() === userStore.ROLE_STUDENT
    })
    this.loadDetail()
  },

  /** 从评价页返回时刷新报名/评价状态，让底部按钮跟着变 */
  onShow() {
    if (this.needRefreshOnShow) {
      this.needRefreshOnShow = false
      this.refreshMyState()
    }
  },

  // ---------- 加载 ----------

  loadDetail() {
    const that = this
    activityApi.getDetail(this.data.activityId).then(function (detail) {
      that.render(detail)
      that.loadResults()
      that.refreshMyState()
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '活动加载失败'
      })
    })
  },

  render(detail) {
    if (!detail) {
      this.setData({ loading: false, errorMessage: '活动不存在' })
      return
    }
    const status = format.activityStatus(detail)
    this.setData({
      detail: detail,
      loading: false,
      errorMessage: '',
      statusText: status.text,
      statusTheme: status.theme,
      statusLabel: format.statusLabel(detail),
      timeText: format.timeRange(detail.startTime, detail.endTime),
      signupText: format.timeRange(detail.signupStartTime, detail.signupEndTime),
      quotaText: format.quotaText(detail.maxParticipants),
      placeText: detail.location || '待定',
      creatorText: detail.creatorName || '—',
      conditions: format.conditionSummary(detail.conditions).items
    })
  },

  /** 活动成果照片（可能为空，失败不影响主流程） */
  loadResults() {
    const that = this
    activityApi.listResults(this.data.activityId).then(function (rows) {
      const list = (rows || []).map(function (item) {
        return { id: item.id, url: format.fileUrl(item.url), name: item.originalName || '' }
      })
      that.setData({ results: list })
    }).catch(function () {
      that.setData({ results: [] })
    })
  },

  /**
   * 刷新「本人报名状态 + 本人评价状态」。
   * 非学生（负责人）直接跳过：这两个接口是 STUDENT 专属，调用会得到 403。
   */
  refreshMyState() {
    const that = this
    if (!this.data.isStudent) {
      this.applyFooter(null, null)
      return
    }
    // 先把报名状态置为 undefined（请求中），按钮在此期间保持禁用，避免语义未定却可点
    this.applyFooter(undefined, this.data.evaluation)

    registrationApi.my(this.data.activityId).then(function (reg) {
      that.setData({
        registration: reg,
        regStatusText: (reg && reg.statusName) || '',
        regTimeText: reg ? (format.fullDateTime(reg.registerTime) || format.fullDateTime(reg.cancelTime) || '') : ''
      })
      that.applyFooter(reg, that.data.evaluation)

      if (reg && reg.status === 1) {
        // 已报名 → 只有可能走到「去评价」，需要后端给出的 evaluated 才敢显示按钮
        that.loadEvaluation()
      } else {
        that.setData({ evaluated: false, evaluation: null, evaluationText: '' })
        // 未报名 → 冲突预检由 applyFooter 在「可报名」时触发
      }
    }).catch(function () {
      // 状态未知：按钮保持可点，由后端在提交时给出准确结论
      that.setData({ registration: null, regStatusText: '', regTimeText: '' })
      that.applyFooter(null, that.data.evaluation)
    })
  },

  /** 本人评价（仅已报名的学生需要） */
  loadEvaluation() {
    const that = this
    evaluationApi.my(this.data.activityId).then(function (ev) {
      that.setData({
        evaluation: ev,
        evaluated: !!(ev && ev.evaluated),
        evaluationText: ev && ev.evaluated ? (format.fullDateTime(ev.createTime) || '') : ''
      })
      that.applyFooter(that.data.registration, ev)
    }).catch(function () {
      that.setData({ evaluation: null, evaluated: false, evaluationText: '' })
      that.applyFooter(that.data.registration, null)
    })
  },

  /** 时间冲突预检：只在「当前可报名」时展示，避免对已结束/已报名活动造成干扰 */
  loadConflictIfNeeded() {
    if (this.data.footerAction !== 'register') {
      this.setData({ showConflict: false, conflicts: [], conflictStatus: '' })
      return
    }
    const that = this
    this.setData({ showConflict: true, conflictLoading: true })
    registrationApi.conflict(this.data.activityId).then(function (res) {
      const hasSchedule = !!(res && res.hasSchedule)
      const conflicts = (res && res.conflicts) || []
      let conflictStatus = 'ok'
      if (!hasSchedule) {
        conflictStatus = 'noschedule'
      } else if (conflicts.length) {
        conflictStatus = 'blocked'
      }
      that.setData({
        conflictLoading: false,
        conflicts: conflicts,
        conflictStatus: conflictStatus
      })
    }).catch(function () {
      // 预检失败不阻塞报名：直接隐藏该区块，最终以后端校验为准
      that.setData({ showConflict: false, conflictLoading: false, conflicts: [], conflictStatus: '' })
    })
  },

  // ---------- 底部操作区状态机 ----------

  /**
   * 计算并应用底部按钮状态。
   *
   * @param {Object} registration 本人报名状态；undefined = 请求中（按钮禁用），
   *                              null = 未知/不适用，对象 = 后端权威结果
   * @param {Object} evaluation   本人评价状态；undefined = 请求中，null = 未知/未报名
   */
  applyFooter(registration, evaluation) {
    const state = this.computeFooter(this.data.detail, registration, evaluation)
    this.setData(state)
    // 报名按钮出现后才需要冲突预检
    if (state.footerAction === 'register') {
      this.loadConflictIfNeeded()
    } else if (state.footerAction !== 'register' && this.data.showConflict) {
      this.setData({ showConflict: false, conflicts: [], conflictStatus: '' })
    }
  },

  computeFooter(detail, registration, evaluation) {
    const base = {
      showFooter: false,
      footerText: '',
      footerType: 'ghost',
      footerDisabled: true,
      footerAction: ''
    }

    // 负责人不参与报名，不显示报名操作区
    if (!detail || !this.data.isStudent) {
      return base
    }
    base.showFooter = true

    if (detail.status === 5) {
      return Object.assign(base, { footerText: '活动已取消' })
    }
    if (detail.status === 0 || detail.status === 1) {
      return Object.assign(base, { footerText: '活动尚未发布' })
    }

    const registered = !!(registration && registration.status === 1)

    if (registered) {
      // 已结束的活动：可评价 / 已评价由后端 evaluated 决定
      if (detail.status === 4) {
        if (evaluation === undefined) {
          return Object.assign(base, { footerText: '加载中…' })
        }
        if (evaluation && evaluation.evaluated) {
          return Object.assign(base, { footerText: '已评价' })
        }
        return Object.assign(base, {
          footerText: '去评价',
          footerType: 'primary',
          footerDisabled: false,
          footerAction: 'evaluation'
        })
      }
      // 未结束：允许取消报名（是否真能取消由后端判定）
      return Object.assign(base, {
        footerText: '取消报名',
        footerDisabled: false,
        footerAction: 'cancel'
      })
    }

    if (detail.status === 4) {
      return Object.assign(base, { footerText: '活动已结束' })
    }

    // 未报名或已取消：按后端下发的报名时间窗决定文案
    const now = Date.now()
    const start = format.toTimestamp(detail.signupStartTime)
    const end = format.toTimestamp(detail.signupEndTime)
    if (start !== null && now < start) {
      return Object.assign(base, { footerText: '报名未开始' })
    }
    if (end !== null && now > end) {
      return Object.assign(base, { footerText: '报名已截止' })
    }

    if (registration === undefined) {
      // 报名状态尚未返回：先给出禁用的立即报名，避免出现语义未定却能点的按钮
      return Object.assign(base, { footerText: '立即报名', footerType: 'primary' })
    }
    return Object.assign(base, {
      footerText: '立即报名',
      footerType: 'primary',
      footerDisabled: false,
      footerAction: 'register'
    })
  },

  // ---------- 操作 ----------

  onFooterTap() {
    if (this.data.footerDisabled) {
      return
    }
    if (this.data.footerAction === 'register') {
      this.doRegister()
      return
    }
    if (this.data.footerAction === 'cancel') {
      this.doCancel()
      return
    }
    if (this.data.footerAction === 'evaluation') {
      this.needRefreshOnShow = true
      wx.navigateTo({ url: '/pages/my/evaluation/index?id=' + this.data.activityId })
    }
  },

  /** 报名：防重复提交 → 请求 → 成功后重新拉取后端状态并刷新按钮 */
  doRegister() {
    if (this.submitting) {
      return
    }
    this.submitting = true
    const that = this
    this.setData({ footerDisabled: true, footerText: '报名中…' })

    registrationApi.register(this.data.activityId).then(function () {
      wx.showToast({ title: '报名成功', icon: 'success' })
      that.reload()
    }).catch(function () {
      // 失败原因（资格不符/报名时间已结束/人数已满/课程冲突/活动冲突/已经报名/状态不允许）
      // 已由 request.js 原样展示后端 message，这里只重新同步一次真实状态
      that.reload()
    }).then(function () {
      that.submitting = false
    })
  },

  /** 取消报名：先确认，再请求。是否允许取消由后端判定。 */
  doCancel() {
    if (this.submitting) {
      return
    }
    const that = this
    wx.showModal({
      title: '取消报名',
      content: '确定要取消报名该活动吗？',
      success(res) {
        if (!res.confirm) {
          return
        }
        that.submitting = true
        that.setData({ footerDisabled: true, footerText: '处理中…' })
        registrationApi.cancel(that.data.activityId).then(function () {
          wx.showToast({ title: '已取消报名', icon: 'success' })
          that.reload()
        }).catch(function () {
          that.reload()
        }).then(function () {
          that.submitting = false
        })
      }
    })
  },

  /** 报名/取消后重新同步活动详情与本人状态（后端为唯一事实来源） */
  reload() {
    const that = this
    activityApi.getDetail(this.data.activityId).then(function (detail) {
      that.render(detail)
      that.refreshMyState()
    }).catch(function () {
      that.refreshMyState()
    })
  },

  onPreviewImage(e) {
    const current = e.currentTarget.dataset.url
    const urls = this.data.results.map(function (item) {
      return item.url
    })
    if (!current || !urls.length) {
      return
    }
    wx.previewImage({ current: current, urls: urls })
  },

  /** 未导入课表时，引导去课表页导入 */
  goSchedule() {
    wx.navigateTo({ url: '/pages/my/schedule/index' })
  }
})
