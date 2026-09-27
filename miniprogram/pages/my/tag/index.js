/**
 * 兴趣标签 / 技能标签
 *
 * 真实接口：
 *   GET /api/student/tag/my          本人已选标签（唯一事实来源）
 *   PUT /api/student/tag/my          覆盖式保存 { interestTagIds, skillTagIds }
 *   GET /api/activity/tag/list       标签字典（可选范围，含 tagType）
 *
 * 学生身份由 JWT 决定，请求体只有标签 ID，不传 studentId。
 * 保存语义是「覆盖」：未勾选的标签会被移除，因此保存前不做任何本地推断，
 * 以 GET /my 的结果为初始勾选状态。
 */

const auth = require('../../../utils/auth')
const studentApi = require('../../../api/student')

const TAG_TYPE_INTEREST = 1
const TAG_TYPE_SKILL = 2

Page({
  data: {
    loading: true,
    errorMessage: '',

    interestOptions: [],
    skillOptions: [],
    interestCount: 0,
    skillCount: 0,

    dirty: false,
    saving: false
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.loadAll()
  },

  onRetry() {
    this.loadAll()
  },

  /** 并行拉取「可选标签字典」与「本人已选标签」，两者都成功才认为加载完成 */
  loadAll() {
    const that = this
    this.setData({ loading: true, errorMessage: '' })

    return Promise.all([
      studentApi.listTags(),
      studentApi.myTags()
    ]).then(function (res) {
      const dict = res[0] || []
      const mine = res[1] || {}
      const interestIds = that.idsOf(mine.interestTags)
      const skillIds = that.idsOf(mine.skillTags)

      const interestOptions = that.buildOptions(dict, TAG_TYPE_INTEREST, interestIds)
      const skillOptions = that.buildOptions(dict, TAG_TYPE_SKILL, skillIds)

      that.setData({
        loading: false,
        interestOptions: interestOptions,
        skillOptions: skillOptions,
        interestCount: interestIds.length,
        skillCount: skillIds.length,
        dirty: false
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '标签加载失败，请稍后重试'
      })
    })
  },

  idsOf(list) {
    return (list || []).map(function (item) {
      return item.id
    })
  },

  /** 按 tagType 过滤字典，并标记本人已选项 */
  buildOptions(dict, tagType, selectedIds) {
    const result = []
    for (let i = 0; i < dict.length; i++) {
      const tag = dict[i]
      if (tag.tagType !== tagType) {
        continue
      }
      result.push({
        id: tag.id,
        tagName: tag.tagName,
        selected: selectedIds.indexOf(tag.id) >= 0
      })
    }
    return result
  },

  onToggle(e) {
    const dataset = e.currentTarget.dataset
    const isInterest = dataset.type === 'interest'
    const key = isInterest ? 'interestOptions' : 'skillOptions'
    const countKey = isInterest ? 'interestCount' : 'skillCount'
    const index = Number(dataset.index)

    const list = this.data[key].slice()
    if (!list[index]) {
      return
    }
    list[index] = Object.assign({}, list[index], { selected: !list[index].selected })

    let count = 0
    for (let i = 0; i < list.length; i++) {
      if (list[i].selected) {
        count++
      }
    }

    const patch = { dirty: true }
    patch[key] = list
    patch[countKey] = count
    this.setData(patch)
  },

  selectedIds(list) {
    const ids = []
    for (let i = 0; i < list.length; i++) {
      if (list[i].selected) {
        ids.push(list[i].id)
      }
    }
    return ids
  },

  onSave() {
    if (this.data.saving) {
      return
    }
    if (!this.data.dirty) {
      wx.showToast({ title: '没有需要保存的修改', icon: 'none' })
      return
    }
    const that = this
    this.setData({ saving: true })

    studentApi.saveTags({
      interestTagIds: this.selectedIds(this.data.interestOptions),
      skillTagIds: this.selectedIds(this.data.skillOptions)
    }).then(function () {
      wx.showToast({ title: '保存成功', icon: 'success' })
      that.setData({ dirty: false })
      // 保存后以后端返回为准重新拉取一次，确认落库结果
      that.loadAll()
    }).catch(function () {
      // 失败原因已由 request.js 原样展示后端 message
    }).then(function () {
      that.setData({ saving: false })
    })
  }
})
