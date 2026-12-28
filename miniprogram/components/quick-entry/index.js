/**
 * 首页快捷入口
 *
 * 只是首页的「跳转条」，不是功能菜单页：条目紧凑、视觉重量低于其下方的活动卡片。
 * 真正的功能页面仍然存在于对应业务页面中。
 */
Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** [{ key, title }] */
    items: { type: Array, value: [] }
  },

  methods: {
    onTap(e) {
      const index = e.currentTarget.dataset.index
      const item = this.data.items[index]
      if (!item) {
        return
      }
      this.triggerEvent('select', { key: item.key, item: item })
    }
  }
})
