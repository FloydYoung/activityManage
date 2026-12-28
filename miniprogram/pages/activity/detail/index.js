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
const attendanceApi = require('../../../api/attendance')
const format = require('../../../utils/format')

const pageGuard = require('../../../utils/page-guard')

const attendanceScan = require('../../../utils/student-scan')
Page(pageGuard(attendanceScan.attach({
  data: {
    changes: [], acknowledging: false, changeError: false,
    regLoading: true, regError: false,
    scopeText: '', countText: '', remainingText: '',
    activityId: null,
    detail: null,

    loading: true,
    errorMessage: '',
    isStudent: false,

    statusText: '',
    statusTheme: 'tag',
    statusLabel: '',
    /** 活动海报：无海报或加载失败时收起 */
    posterUrl: '',
    posterFailed: false,
    timeText: '',
    signupText: '',
    quotaText: '',
    placeText: '',
    hostText: '',
    undertakingText: '',
    creatorText: '',

    conditions: [],
    results: [],

    /** 本人报名状态：null=未知或接口失败，undefined=仍在请求中 */
    registration: null,
    regStatusText: '',
    regTimeText: '',
    regCancelReason: '',
    regPending: false,

    /** 本人签到状态（仅已报名的学生展示；接口失败时不展示，避免误导） */
    checkinLoaded: false,
    checkinDisplay: '',

    /** 冲突预检 */
    showConflict: false,
    conflictLoading: false,
    conflictStatus: '',
    conflictMessage: '',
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

  onUnload() {
    this.disposed = true
    this.stateSeq++
    this.changeSeq++
  },

  onPullDownRefresh() {
    if (this.submitting || this.data.acknowledging || !this.data.activityId) {
      wx.stopPullDownRefresh()
      return
    }
    this.loadDetail().finally(() => wx.stopPullDownRefresh())
  },

  loadChanges() {
    if (!this.data.isStudent) return Promise.resolve()
    const seq = this.changeSeq = (this.changeSeq || 0) + 1
    return require('../../../utils/request').get('/api/activity-updates/mine', {
      activity: this.data.activityId
    }, { showError: false }).then(rows => {
      if (this.disposed || seq !== this.changeSeq) return
      const changes = rows.map((r, i) => ({
        ...r,
        lines: typeof r.changes === 'string' ? JSON.parse(r.changes) : r.changes,
        effectiveTime: format.fullDateTime(r.effective_at),
        acknowledgedTime: format.fullDateTime(r.acknowledged_at),
        required: Number(r.ack_required) === 1,
        expanded: i === 0
      }))
      this.setData({ changes, changeError: false })
    }).catch(() => {
      if (!this.disposed && seq === this.changeSeq) this.setData({ changeError: true })
    })
  },

  toggleChange(e) {
    const i = e.currentTarget.dataset.index
    this.setData({ ['changes[' + i + '].expanded']: !this.data.changes[i].expanded })
  },

  acknowledge(e) {
    if (this.data.acknowledging || this.data.loading) return
    const id = e.currentTarget.dataset.id
    this.setData({ acknowledging: true })
    require('../../../utils/request').post('/api/activity-updates/' + id + '/ack', {}).then(() => {
      if (this.disposed) return
      wx.showToast({ title: '已确认知悉' })
      return this.loadChanges()
    }).catch(() => {}).finally(() => {
      if (!this.disposed) this.setData({ acknowledging: false })
    })
  },

  loadDetail() {
    if (this.detailRequest) return this.detailRequest
    this.stateSeq = (this.stateSeq || 0) + 1
    this.setData({ loading: true, errorMessage: '', showFooter: false })
    this.detailRequest = activityApi.getDetail(this.data.activityId).then(detail => {
      if (this.disposed) return
      this.render(detail)
      if (detail) return Promise.all([this.loadResults(), this.loadChanges(), this.refreshMyState()])
    }, err => {
      if (!this.disposed) this.setData({ loading: false, errorMessage: (err && err.message) || '活动加载失败' })
    }).finally(() => { this.detailRequest = null })
    return this.detailRequest
  },

  /** 详情加载失败后的重试；活动 ID 本身无效时只能返回上一页 */
  onRetry() {
    if (!this.data.activityId) {
      wx.navigateBack()
      return
    }
    this.loadDetail()
  },

  render(detail) {
    if (!detail) {
      this.setData({ loading: false, errorMessage: '活动不存在' })
      return
    }
    const status = format.activityStatus(detail)
    const count = detail.currentRegistrationCount
    const max = detail.maxParticipants
    const known = count != null && detail.status !== 5 && !detail.cancelReason
    this.setData({
      scopeText: format.scopeText(detail.participationScopes),
      countText: known ? count + ' 人已报名' : '',
      remainingText: !max ? '不限人数' : known ? '剩余 ' + Math.max(0, max - count) + ' 个名额' : '',
      detail: detail,
      loading: false,
      errorMessage: '',
      statusText: detail.forceParticipation ? format.statusLabel(detail) : status.text,
      statusTheme: status.theme,
      statusLabel: format.statusLabel(detail),
      posterUrl: detail.posterUrl ? format.fileUrl(detail.posterUrl) : '',
      posterFailed: false,
      timeText: format.timeRange(detail.startTime, detail.endTime),
      signupText: format.timeRange(detail.signupStartTime, detail.signupEndTime),
      quotaText: format.quotaText(detail.maxParticipants),
      placeText: detail.location || '待定',
      hostText: detail.hostOrganizationName || '',
      undertakingText: (detail.undertakingOrganizations || []).map(o => o.orgName).join('、'),
      creatorText: detail.creatorName || '—',
      conditions: format.conditionSummary(detail.conditions).items
    })
  },

  /** 活动成果照片（可能为空，失败不影响主流程） */
  loadResults() {
    const that = this
    return activityApi.listResults(this.data.activityId).then(function (rows) {
      if (that.disposed) return
      const list = (rows || []).map(function (item) {
        return {
          id: item.id,
          url: format.fileUrl(item.url),
          name: item.originalName || '',
          failed: false
        }
      }).filter(function (item) {
        // 没有可用地址的图片不渲染空框
        return !!item.url
      })
      that.setData({ results: list })
    }).catch(function () {
      if (!that.disposed) that.setData({ results: [] })
    })
  },

  /** 海报加载失败时收起 */
  onPosterError() {
    this.setData({ posterFailed: true })
  },

  /** 点击海报预览原图（仅加载成功时） */
  onPreviewPoster() {
    const url = this.data.posterUrl
    if (!url || this.data.posterFailed) {
      return
    }
    wx.previewImage({ current: url, urls: [url] })
  },

  /** 成果图片加载失败：显示占位块，不影响其他图片与预览 */
  onImageError(e) {
    const id = Number(e.currentTarget.dataset.id)
    const list = this.data.results.map(function (item) {
      if (item.id !== id) {
        return item
      }
      return Object.assign({}, item, { failed: true })
    })
    this.setData({ results: list })
  },

  /** 本人签到状态：仅已报名学生展示，失败时静默隐藏 */
  loadMyAttendance(current) {
    const that = this
    return attendanceApi.my(this.data.activityId).then(function (res) {
      if (!current()) return
      const signed = !!(res && res.signed)
      const timeText = signed ? format.fullDateTime(res.checkTime) : ''
      that.setData({
        checkinLoaded: true,
        checkinDisplay: signed
          ? ('已签到' + (timeText ? '（' + timeText + '）' : ''))
          : '未签到'
      })
    }).catch(function () {
      if (current()) that.setData({ checkinLoaded: false, checkinDisplay: '' })
    })
  },

  /**
   * 刷新「本人报名状态 + 本人评价状态」。
   * 非学生（负责人）直接跳过：这两个接口是 STUDENT 专属，调用会得到 403。
   */
  refreshMyState() {
    if (!this.data.isStudent || !this.data.detail) return
    const seq = this.stateSeq = (this.stateSeq || 0) + 1
    const current = () => !this.disposed && this.stateSeq === seq
    this.setData({ regLoading: true, regError: false, checkinLoaded: false, evaluated: false })
    this.applyFooter(undefined, undefined)
    return registrationApi.my(this.data.activityId).then(reg => {
      if (!current()) return
      if (!reg) throw new Error('报名状态缺失')
      this.setData({
        registration: reg,
        regLoading: false,
        regStatusText: reg.statusName || '',
        regTimeText: format.fullDateTime(reg.status === 0 ? reg.cancelTime : reg.registerTime),
        regCancelReason: reg.cancelReason || '',
        regPending: reg.status === 2,
        evaluation: null, evaluated: false, evaluationText: ''
      })
      this.applyFooter(reg, undefined)
      if (reg.status === 1) {
        const requests = [this.loadMyAttendance(current)]
        if (this.data.detail.status === 4 || this.data.detail.status === 6) {
          requests.push(this.loadEvaluation(current))
        }
        return Promise.all(requests)
      }
      if (this.data.footerAction === 'register') return this.loadConflictIfNeeded(current)
    }).catch(() => {
      if (!current()) return
      this.setData({
        registration: null, regStatusText: '', regPending: false, regLoading: false, regError: true,
        footerAction: 'retry', footerText: '重试报名状态', footerDisabled: false
      })
    })
  },

  /** 本人评价（仅已报名的学生需要） */
  loadEvaluation(current) {
    const that = this
    return evaluationApi.my(this.data.activityId).then(function (ev) {
      if (!current()) return
      that.setData({
        evaluation: ev,
        evaluated: !!(ev && ev.evaluated),
        evaluationText: ev && ev.evaluated ? (format.fullDateTime(ev.createTime) || '') : ''
      })
      that.applyFooter(that.data.registration, ev)
    }).catch(function () {
      if (!current() || that.data.detail.status !== 4) return
      that.setData({ footerText: '重试评价状态', footerAction: 'retry', footerDisabled: false })
    })
  },

  /** 时间冲突预检：只在「当前可报名」时展示，避免对已结束/已报名活动造成干扰 */
  loadConflictIfNeeded(current) {
    if (this.data.detail && this.data.detail.forceParticipation) return
    if (this.data.footerAction !== 'register') {
      this.setData({ showConflict: false, conflicts: [], conflictStatus: '', conflictMessage: '' })
      return
    }
    const that = this
    this.setData({ showConflict: true, conflictLoading: true })
    return registrationApi.conflict(this.data.activityId).then(function (res) {
      if (!current()) return
      const hasSchedule = !!(res && res.hasSchedule)
      const conflicts = (res && res.conflicts) || []
      const conflictStatus = conflicts.length ? 'blocked' : hasSchedule ? 'ok' : 'noschedule'
      that.setData({
        conflictLoading: false,
        conflicts: conflicts,
        conflictStatus: conflictStatus,
        missingSchedule: !hasSchedule,
        conflictMessage: ''
      })
    }).catch(function (err) {
      if (!current()) return
      // 预检本身失败（例如活动日期不在已配置的课表学期内）时后端会返回明确业务提示。
      // 不能当作“无冲突”隐藏：原样展示后端 message，报名提交时后端仍会再次校验。
      that.setData({
        showConflict: true,
        conflictLoading: false,
        conflicts: [],
        conflictStatus: 'unavailable',
        conflictMessage: (err && err.message) || '暂时无法完成课程冲突检查，请以提交时的校验结果为准'
      })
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
    if (state.footerAction !== 'register' && this.data.showConflict) {
      this.setData({ showConflict: false, conflictLoading: false, conflicts: [], conflictStatus: '' })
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

    if (detail.status === 6) {
      return Object.assign(base, { footerText: '活动已归档' })
    }
    if (detail.status === 5) {
      return Object.assign(base, { footerText: '活动已取消' })
    }
    if (detail.status === 0 || detail.status === 1) {
      return Object.assign(base, { footerText: '活动尚未发布' })
    }

    if (registration === undefined) return Object.assign(base, { footerText: '正在获取报名状态…' })

    // D3：结束边界同时看状态与结束时间，避免定时任务延迟期间仍展示可操作按钮。
    // 后端按同一边界做最终校验。
    const endTime = format.toTimestamp(detail.endTime)
    const hasEnded = detail.status === 4 || (endTime !== null && Date.now() >= endTime)

    // 延期后待确认：必须由学生确认或取消；确认是否成功由后端重新校验
    if (registration && registration.status === 2) {
      if (hasEnded) {
        if (detail.forceParticipation) return Object.assign(base, { footerText: '活动已结束' })
        // 活动结束后不允许确认，但仍允许学生主动取消待确认报名
        return Object.assign(base, {
          footerText: '取消报名',
          footerDisabled: false,
          footerAction: 'cancel'
        })
      }
      return Object.assign(base, {
        footerText: '确认继续参加',
        footerType: 'primary',
        footerDisabled: false,
        footerAction: 'confirm'
      })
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
      // 结束时间已过但状态尚未更新：有效报名不可撤销，等定时任务更新后再进入评价
      if (hasEnded) {
        return Object.assign(base, { footerText: '活动已结束' })
      }
      if (detail.forceParticipation) return Object.assign(base, { footerText: detail.automaticallyRegistered ? '系统已自动报名' : '已报名' })
      // 未结束：允许取消报名（是否真能取消由后端判定）
      return Object.assign(base, {
        footerText: '取消报名',
        footerDisabled: false,
        footerAction: 'cancel'
      })
    }

    if (hasEnded) {
      return Object.assign(base, { footerText: '活动已结束' })
    }

    if (detail.forceParticipation) return Object.assign(base, { footerText: registration && registration.status === 0 ? '报名已取消' : '仅限系统自动报名' })
    // 未报名或已取消：按后端下发的报名时间窗决定文案
    const now = Date.now()
    const start = format.toTimestamp(detail.signupStartTime)
    const end = format.toTimestamp(detail.signupEndTime)
    if (start !== null && now < start) {
      return Object.assign(base, { footerText: '报名未开始' })
    }
    if (end !== null && now >= end + 60000) {
      return Object.assign(base, { footerText: '报名已截止' })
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
    if (this.data.footerDisabled || this.submitting) return
    if (this.data.footerAction === 'retry') {
      this.refreshMyState()
      return
    }
    if (this.data.footerAction === 'register') {
      this.doRegister()
      return
    }
    if (this.data.footerAction === 'cancel') {
      if (this.data.attendanceInfo && this.data.attendanceInfo.checkTime) {
        wx.showToast({title:'已签到，无法取消报名',icon:'none'})
        return
      }
      this.doCancel()
      return
    }
    if (this.data.footerAction === 'confirm') {
      this.doConfirm()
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
      return that.reload()
    }).catch(function () {
      // 失败原因（资格不符/报名时间已结束/人数已满/课程冲突/活动冲突/已经报名/状态不允许）
      // 已由 request.js 原样展示后端 message，这里只重新同步一次真实状态
      return that.reload()
    }).then(function () {
      that.submitting = false
    })
  },

  /** 延期后确认继续参加：后端会重新校验人数、状态、资格与冲突 */
  doConfirm() {
    if (this.submitting) {
      return
    }
    this.submitting = true
    const that = this
    this.setData({ footerDisabled: true, footerText: '确认中…' })

    registrationApi.confirm(this.data.activityId).then(function () {
      wx.showToast({ title: '已确认参加', icon: 'success' })
      return that.reload()
    }).catch(function () {
      // 失败原因（活动状态变化/人数已满/资格或冲突）已由 request.js 原样提示
      return that.reload()
    }).then(function () {
      that.submitting = false
    })
  },

  /** 取消报名：先确认，再请求。是否允许取消由后端判定。 */
  doCancel() {
    if (this.submitting || this.cancelDialog || this.data.detail.forceParticipation) {
      return
    }
    const that = this
    this.cancelDialog = true
    wx.showModal({
      title: '取消报名',
      content: '确定取消「' + this.data.detail.activityName + '」的报名吗？',
      complete() { that.cancelDialog = false },
      success(res) {
        if (!res.confirm || that.disposed || that.submitting) {
          return
        }
        that.submitting = true
        that.setData({ footerDisabled: true, footerText: '处理中…' })
        registrationApi.cancel(that.data.activityId).then(function () {
          wx.showToast({ title: '已取消报名', icon: 'success' })
          return that.reload()
        }).catch(function () {
          return that.reload()
        }).then(function () {
          that.submitting = false
        })
      }
    })
  },

  /** 报名/取消后重新同步活动详情与本人状态（后端为唯一事实来源） */
  reload() {
    if (this.disposed) return
    this.stateSeq++
    return activityApi.getDetail(this.data.activityId).then(detail => {
      if (this.disposed) return
      this.render(detail)
      const pages = getCurrentPages()
      const previous = pages[pages.length - 2]
      if (detail && previous && previous.updateActivity) previous.updateActivity(detail)
      return this.refreshMyState()
    }, () => {
      if (!this.disposed) return this.refreshMyState()
    })
  },

  onPreviewImage(e) {
    const current = e.currentTarget.dataset.url
    // 只预览加载成功的图片，避免把失败占位块带进预览序列
    const urls = this.data.results.filter(function (item) {
      return !item.failed
    }).map(function (item) {
      return item.url
    })
    if (!current || urls.indexOf(current) < 0) {
      return
    }
    wx.previewImage({ current: current, urls: urls })
  },

  /** 未导入课表时，引导去课表页导入 */
  goSchedule() {
    this.needRefreshOnShow = true
    wx.navigateTo({ url: '/pages/my/schedule/index' })
  }
}, '')))
