/**
 * 评分星条（1~5 星）
 *
 * 两种用法共用一个组件，保证「打分」与「看分」的视觉完全一致：
 *   - 可编辑：评价页打分，点击第 N 颗星 → triggerEvent('change', { value: N })
 *   - 只读：我的活动记录里展示后端返回的 rating
 *
 * 组件本身不做任何评分规则判断，分值一律由外部传入。
 * 星形状态在 JS 中预先算好（而非在 WXML 里写比较表达式），
 * 既避免模板里出现比较符号，也让模板保持纯展示。
 */

const STAR_COUNT = 5

Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 当前分值 0~5（0 表示未评分，全部显示空心星） */
    value: { type: Number, value: 0 },
    /** 只读模式：不响应点击，也不抛出 change 事件 */
    readonly: { type: Boolean, value: false }
  },

  data: {
    starList: []
  },

  observers: {
    value: function (value) {
      const current = Number(value) || 0
      const list = []
      for (let i = 1; i <= STAR_COUNT; i++) {
        list.push({ index: i, on: i <= current })
      }
      this.setData({ starList: list })
    }
  },

  methods: {
    onTap(e) {
      if (this.data.readonly) {
        return
      }
      const star = Number(e.currentTarget.dataset.star)
      if (!star) {
        return
      }
      this.triggerEvent('change', { value: star })
    }
  }
})
