/**
 * 活动卡片（全小程序统一）
 *
 * 所有活动列表——首页推荐 / 首页最新活动 / 活动列表页——都使用这一个组件，
 * 保证卡片结构、字号、间距、状态标签完全一致。
 *
 * 展示字段全部来自后端 ActivityVO，不做任何本地拼造：
 *   activityName / typeName / startTime / endTime / location / status
 */

const format = require('../../utils/format')

Component({
  // 允许 app.wxss 中的通用样式（.tag / .ellipsis 等）作用到组件内部，
  // 避免每个组件重复定义同一套标签与截断样式。
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 后端 ActivityVO */
    activity: { type: Object, value: null },
    /** 推荐理由（仅推荐场景传入，来自推荐接口的 reasons） */
    reason: { type: String, value: '' },
    /**
     * 是否显示活动状态标签。
     * 推荐接口返回的对象里没有 status / 报名时间字段，此时必须传 false ——
     * 宁可不显示，也不能凭猜测给活动标上「报名中」。
     */
    showStatus: { type: Boolean, value: true },
    /** showStatus 为 false 时在标签位置显示的文案（如「为你推荐」） */
    badgeText: { type: String, value: '' }
  },

  data: {
    timeText: '',
    placeText: '',
    statusText: '',
    statusTheme: 'tag',
    typeName: ''
  },

  observers: {
    activity: function (activity) {
      if (!activity) {
        return
      }
      const status = format.activityStatus(activity)
      this.setData({
        timeText: format.activityTime(activity),
        placeText: activity.location || '地点待定',
        typeName: activity.typeName || '',
        statusText: status.text,
        statusTheme: status.theme
      })
    }
  },

  methods: {
    onTap() {
      const activity = this.data.activity
      if (!activity) {
        return
      }
      this.triggerEvent('select', { id: activity.id, activity: activity })
    }
  }
})
