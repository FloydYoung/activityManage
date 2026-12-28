/**
 * 默认活动海报插画（纯 CSS 绘制，不引入图片与图标库）。
 *
 * 用于：活动没有上传海报、海报加载失败、轮播图缺失海报时的兜底。
 * 视觉为浅蓝底 + 太阳 / 云朵 / 山丘 / 孟菲斯点缀，保持治愈系手绘感，
 * 不使用渐变、玻璃拟态或复杂动画。
 */
Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 是否显示底部文字标签 */
    showLabel: { type: Boolean, value: true },
    /** 标签文案 */
    label: { type: String, value: '活动海报' },
    /** 尺寸紧凑模式（卡片内使用） */
    compact: { type: Boolean, value: false }
  }
})
