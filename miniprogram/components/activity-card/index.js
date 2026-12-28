/**
 * 活动卡片（全小程序统一）
 *
 * 所有活动列表——首页推荐 / 首页最新活动 / 活动列表页——都使用这一个组件，
 * 保证卡片结构、字号、间距、状态标签完全一致。
 *
 * 展示字段全部来自后端返回对象，不做任何本地拼造：
 *   activityName / title、typeName、startTime / endTime、location、
 *   status、signupStartTime / signupEndTime、posterUrl
 *
 * 活动状态与报名状态分开：
 *   - 标题上方：活动状态（已发布/进行中/已结束/已取消/已归档）
 *   - 卡片底部：报名状态（报名中/N天后截止/报名已截止/已结束）
 * 推荐接口不返回 status，故 showStatus=false 时两者都不展示。
 */

const format = require('../../utils/format')

Component({
  // 允许 app.wxss 中的通用样式（.tag / .ellipsis 等）作用到组件内部，
  // 避免每个组件重复定义同一套标签与截断样式。
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 后端 ActivityVO（推荐场景为 RecommendationVO，字段用兼容读取） */
    activity: { type: Object, value: null },
    /** 推荐理由（仅推荐场景传入，来自推荐接口的 reasons） */
    reason: { type: String, value: '' },
    /** 兴趣匹配度 0～100；0 时不展示匹配提示 */
    matchScore: { type: Number, value: 0 },
    /** 匹配到的兴趣标签名称（页面已限制最多 3 个） */
    matchedTags: { type: Array, value: [] },
    /**
     * 是否显示活动状态 / 报名状态标签。
     * 推荐接口返回的对象里没有 status / 报名时间字段，此时必须传 false ——
     * 宁可不显示，也不能凭猜测给活动标上「报名中」。
     */
    showStatus: { type: Boolean, value: true },
    /** showStatus 为 false 时在标签位置显示的文案（如「为你推荐」） */
    badgeText: { type: String, value: '' },
    /** 是否展示海报区（无海报时让文字占满宽度） */
    showPoster: { type: Boolean, value: true }
  },

  data: {
    title: '',
    timeText: '',
    undertakingText: '',
    scopeText: '',
    placeText: '',
    typeName: '',
    activityLabel: '',
    regText: '',
    regTheme: 'tag',
    posterUrl: '',
    hasPoster: false,
    posterFailed: false
  },

  observers: {
    activity: function (activity) {
      if (!activity) {
        return
      }
      const reg = format.registrationStatus(activity)
      const posterUrl = activity.posterUrl ? format.fileUrl(activity.posterUrl) : ''
      this.setData({
        title: activity.activityName || activity.title || '未命名活动',
        timeText: format.activityTime(activity),
        scopeText: format.scopeText(activity.participationScopes),
        undertakingText: (activity.undertakingOrganizations || []).map(o => o.orgName).join('、'),
        placeText: activity.location || '地点待定',
        typeName: activity.typeName || '',
        activityLabel: format.statusLabel(activity),
        regText: reg.text,
        regTheme: reg.theme,
        posterUrl: posterUrl,
        hasPoster: !!posterUrl,
        posterFailed: false
      })
    }
  },

  methods: {
    onPosterError() {
      // 加载失败时释放缩略图空间
      this.setData({ posterFailed: true })
    },

    onTap() {
      const activity = this.data.activity
      if (!activity) {
        return
      }
      const id = activity.id || activity.activityId
      if (!id) {
        return
      }
      this.triggerEvent('select', { id: id, activity: activity })
    }
  }
})
