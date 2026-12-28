/**
 * 活动评价
 *
 * 真实接口：
 *   GET  /api/activity/{id}/evaluation/my   本人评价（判断是否已评价的唯一依据）
 *   POST /api/activity/{id}/evaluation      提交评价 { rating, content }
 *   GET  /api/activity/{id}                 仅用于展示活动名称
 *
 * 前端不做任何资格判断：能否评价（是否已报名、活动是否结束、是否已签到、是否已评价过）
 * 全部由后端判定，失败时原样展示后端 message（request.js 统一 toast）。
 */

const auth = require('../../../utils/auth')
const activityApi = require('../../../api/activity')
const evaluationApi = require('../../../api/evaluation')
const format = require('../../../utils/format')

/** 分值对应的文字说明（纯展示文案，不参与任何业务判断） */
const RATING_LABELS = {
  0: '',
  1: '很不满意',
  2: '不满意',
  3: '一般',
  4: '满意',
  5: '非常满意'
}

const pageGuard = require('../../../utils/page-guard')

Page(pageGuard({
  data: {
    activityId: null,
    activityName: '',

    loading: true,
    errorMessage: '',

    evaluated: false,
    evaluation: null,
    evaluationTimeText: '',

    /** 打分表单 */
    rating: 0,
    ratingLabel: '',
    content: '',
    submitting: false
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
    this.setData({ activityId: id })
    this.loadDetail()
    this.loadMyEvaluation()
  },

  /** 网络/业务错误后重试；活动 ID 无效时只能返回上一页 */
  onRetry() {
    if (!this.data.activityId) {
      wx.navigateBack()
      return
    }
    this.loadDetail()
    this.loadMyEvaluation()
  },

  loadDetail() {
    const that = this
    activityApi.getDetail(this.data.activityId).then(function (detail) {
      that.setData({ activityName: (detail && detail.activityName) || '' })
    }).catch(function () {
      // 活动名称拉取失败不影响评价流程
      that.setData({ activityName: '' })
    })
  },

  /** 本人评价：后端返回的 evaluated 是「是否已评价」的唯一依据 */
  loadMyEvaluation() {
    const that = this
    this.setData({ loading: true, errorMessage: '' })
    evaluationApi.my(this.data.activityId).then(function (ev) {
      that.setData({
        loading: false,
        evaluation: ev,
        evaluated: !!(ev && ev.evaluated),
        rating: (ev && ev.rating) || 0,
        ratingLabel: RATING_LABELS[(ev && ev.rating) || 0] || '',
        content: (ev && ev.content) || '',
        evaluationTimeText: ev && ev.evaluated ? (format.fullDateTime(ev.createTime) || '') : ''
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '加载失败，请稍后重试'
      })
    })
  },

  onRatingChange(e) {
    const value = e.detail.value
    this.setData({
      rating: value,
      ratingLabel: RATING_LABELS[value] || ''
    })
  },

  onContentInput(e) {
    this.setData({ content: e.detail.value })
  },

  onSubmit() {
    if (this.data.evaluation && this.data.evaluation.restriction) return
    if (this.data.submitting) {
      return
    }
    if (!this.data.rating) {
      wx.showToast({ title: '请先选择评分', icon: 'none' })
      return
    }
    const that = this
    const content = (this.data.content || '').trim()
    this.setData({ submitting: true })

    evaluationApi.create(this.data.activityId, {
      rating: this.data.rating,
      content: content
    }).then(function () {
      wx.showToast({ title: '评价成功', icon: 'success' })
      // 提交后以后端返回为准，重新拉取本人评价
      that.loadMyEvaluation()
    }).catch(function () {
      // 失败原因（未报名/报名已取消/活动尚未结束/尚未签到/已评价过）已由 request.js 展示
    }).then(function () {
      that.setData({ submitting: false })
    })
  },

  onActivityTap() {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + this.data.activityId })
  }
}))
