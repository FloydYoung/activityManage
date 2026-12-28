/**
 * 空状态
 *
 * 统一所有列表为空时的呈现，避免出现「暂无数据」这类开发期文案。
 */
Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 主文案，例如「暂时没有可参加的活动」 */
    text: { type: String, value: '暂时没有内容' },
    /** 辅助说明，可选 */
    hint: { type: String, value: '' }
  }
})
