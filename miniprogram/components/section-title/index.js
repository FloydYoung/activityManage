/**
 * 区块标题
 *
 * 统一首页各区块的标题层级，避免每个页面各写一套标题样式。
 */
Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    title: { type: String, value: '' },
    subtitle: { type: String, value: '' },
    /** 右侧动作文案，为空时不显示 */
    action: { type: String, value: '' }
  },

  methods: {
    onAction() {
      this.triggerEvent('action')
    }
  }
})
