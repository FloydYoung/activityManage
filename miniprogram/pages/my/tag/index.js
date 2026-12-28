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
 *
 * 展示层按后端一级分类分组并支持名称搜索；保存仍提交完整的已选 ID，不受搜索结果影响。
 */

const auth = require('../../../utils/auth')
const studentApi = require('../../../api/student')
const tagGroups = require('../../../utils/tag-groups')

const TAG_TYPE_INTEREST = 1
const TAG_TYPE_SKILL = 2

const pageGuard = require('../../../utils/page-guard')

Page(pageGuard({
  data: {
    loading: true,
    /** 至少成功加载过一次，失败时保留已有数据 */
    hasData: false,
    errorMessage: '',
    keyword: '',

    interestOptions: [],
    skillOptions: [],
    interestGroups: [],
    skillGroups: [],
    interestCount: 0,
    skillCount: 0,

    dirty: false,
    saving: false,

    // 自定义标签
    customVisible: false,
    customType: TAG_TYPE_INTEREST,
    customName: '',
    customDescription: '',
    customCategories: [],
    customCategoryNames: [],
    customCategoryIndex: -1,
    customCategoryId: null,
    customCategoryName: '',
    customClassifying: false,
    customSaving: false,
    customResult: null,
    customConfidenceText: '',
    customTypeMismatchText: ''
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this._unloaded = false
    this.loadAll()
  },

  onUnload() {
    this._unloaded = true
    // 离开页面后清除未保存提醒，避免影响后续页面
    this.disableLeaveGuard()
  },

  onRetry() {
    this.loadAll()
  },

  /**
   * 未保存修改提醒：覆盖式保存语义下，直接返回会丢失本次勾选。
   * 低版本基础库不支持该 API 时静默跳过，不阻断页面使用。
   */
  syncLeaveGuard() {
    if (!wx.canIUse('enableAlertBeforeUnload')) {
      return
    }
    if (this.data.dirty) {
      wx.enableAlertBeforeUnload({ message: '标签修改尚未保存，确定离开吗？' })
    } else {
      wx.disableAlertBeforeUnload()
    }
  },

  disableLeaveGuard() {
    if (wx.canIUse('enableAlertBeforeUnload')) {
      wx.disableAlertBeforeUnload()
    }
  },

  /**
   * 并行拉取「可选标签字典」与「本人已选标签」，两者都成功才认为加载完成。
   * 同一页面内只允许一个加载 Promise 在途，避免重复进入/重试/保存后刷新
   * 叠加成多组相同请求。
   */
  loadAll() {
    if (this._loadPromise) {
      return this._loadPromise
    }
    const that = this
    this.setData({ loading: true, errorMessage: '' })

    const promise = Promise.all([
      studentApi.listTags(),
      studentApi.myTags()
    ]).then(function (res) {
      if (that._unloaded) {
        return
      }
      const dict = res[0] || []
      const mine = res[1] || {}
      const interestIds = that.idsOf(mine.interestTags)
      const skillIds = that.idsOf(mine.skillTags)

      const interestOptions = that.buildOptions(dict, TAG_TYPE_INTEREST, mine.interestTags || [])
      const skillOptions = that.buildOptions(dict, TAG_TYPE_SKILL, mine.skillTags || [])

      that.setData({
        loading: false,
        hasData: true,
        keyword: '',
        interestOptions: interestOptions,
        skillOptions: skillOptions,
        interestGroups: tagGroups.groupTags(interestOptions, ''),
        skillGroups: tagGroups.groupTags(skillOptions, ''),
        interestCount: interestIds.length,
        skillCount: skillIds.length,
        dirty: false
      })
      that.disableLeaveGuard()
    }).catch(function (err) {
      if (that._unloaded) {
        return
      }
      // 保留已有 options/groups；WXML 在 hasData=true 时只显示刷新提示
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '标签加载失败，请稍后重试'
      })
    }).then(function () {
      that._loadPromise = null
    })

    this._loadPromise = promise
    return promise
  },

  idsOf(list) {
    return (list || []).map(function (item) {
      return item.id
    })
  },

  /**
   * 按 tagType 过滤字典，并标记本人已选项。
   * 字典接口只返回启用标签；本人已选但已停用的标签需要补进选项，
   * 允许取消、不允许重新勾选（后端同样拒绝新增停用标签）。
   */
  buildOptions(dict, tagType, mineTags) {
    const selectedIds = this.idsOf(mineTags)
    const seen = {}
    const result = []
    for (let i = 0; i < dict.length; i++) {
      const tag = dict[i]
      if (tag.tagType !== tagType) {
        continue
      }
      seen[tag.id] = true
      result.push({
        id: tag.id,
        tagName: tag.tagName,
        categoryId: tag.categoryId,
        categoryName: tag.categoryName,
        categorySortOrder: tag.categorySortOrder,
        sortOrder: tag.sortOrder,
        displayName: tag.tagName,
        selected: selectedIds.indexOf(tag.id) >= 0,
        disabled: false
      })
    }
    for (let i = 0; i < mineTags.length; i++) {
      const tag = mineTags[i]
      if (tag.tagType !== tagType || seen[tag.id]) {
        continue
      }
      let displayName = tag.tagName
      if (tag.reviewStatus === 0) {
        displayName = tag.tagName + '（审核中）'
      } else if (tag.reviewStatus === 2) {
        displayName = tag.tagName + '（审核未通过）'
      } else if (tag.status === 0) {
        displayName = tag.tagName + '（已停用）'
      }
      result.push({
        id: tag.id,
        tagName: tag.tagName,
        categoryId: tag.categoryId,
        categoryName: tag.categoryName,
        categorySortOrder: tag.categorySortOrder,
        sortOrder: tag.sortOrder,
        displayName: displayName,
        selected: true,
        disabled: tag.status === 0
      })
    }
    return result
  },

  /** 关键字只影响展示分组，不修改已选状态 */
  onSearch(e) {
    const keyword = (e.detail && e.detail.value) || ''
    this.setData({
      keyword: keyword,
      interestGroups: tagGroups.groupTags(this.data.interestOptions, keyword),
      skillGroups: tagGroups.groupTags(this.data.skillOptions, keyword)
    })
  },

  onToggle(e) {
    // 保存或刷新期间不允许继续改选，避免提交中的选择被后端结果覆盖
    if (this.data.saving || this.data.loading) {
      return
    }
    const dataset = e.currentTarget.dataset
    const isInterest = dataset.type === 'interest'
    const key = isInterest ? 'interestOptions' : 'skillOptions'
    const groupKey = isInterest ? 'interestGroups' : 'skillGroups'
    const countKey = isInterest ? 'interestCount' : 'skillCount'
    const id = Number(dataset.id)

    let blocked = false
    const list = this.data[key].map(function (item) {
      if (item.id !== id) {
        return item
      }
      // 已停用且当前未选中：禁止重新选择
      if (item.disabled && !item.selected) {
        blocked = true
        return item
      }
      return Object.assign({}, item, { selected: !item.selected })
    })
    if (blocked) {
      wx.showToast({ title: '该标签已停用，不能新增选择', icon: 'none' })
      return
    }

    const patch = { dirty: true }
    patch[key] = list
    patch[groupKey] = tagGroups.groupTags(list, this.data.keyword)
    patch[countKey] = this.selectedIds(list).length
    this.setData(patch)
    this.syncLeaveGuard()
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
      if (that._unloaded) {
        return
      }
      wx.showToast({ title: '保存成功', icon: 'success' })
      that.setData({ dirty: false })
      that.disableLeaveGuard()
      // 保存后以后端返回为准重新拉取一次；保持 saving=true 直到刷新结束
      return that.loadAll()
    }).catch(function () {
      // 失败原因已由 request.js 原样展示后端 message；保留 dirty，便于再次保存
    }).then(function () {
      if (!that._unloaded) {
        that.setData({ saving: false })
      }
    })
  },

  // ---------- 自定义标签 ----------

  noop() {},

  onOpenCustom(e) {
    const type = e && e.currentTarget && e.currentTarget.dataset.type === 'skill'
      ? TAG_TYPE_SKILL : TAG_TYPE_INTEREST
    this.setData({
      customVisible: true,
      customType: type,
      customName: '',
      customDescription: '',
      customCategories: [],
      customCategoryNames: [],
      customCategoryIndex: -1,
      customCategoryId: null,
      customCategoryName: '',
      customClassifying: false,
      customSaving: false,
      customResult: null,
      customConfidenceText: '',
      customTypeMismatchText: ''
    })
    this.loadCustomCategories(type)
  },

  onCustomClose() {
    if (this.data.customSaving || this.data.customClassifying) {
      return
    }
    this.setData({ customVisible: false, customResult: null })
  },

  onCustomTypeChange(e) {
    if (this.data.customSaving || this.data.customClassifying) {
      return
    }
    const type = Number(e.currentTarget.dataset.type)
    if (type === this.data.customType) {
      return
    }
    this.setData({
      customType: type,
      customResult: null,
      customConfidenceText: '',
      customTypeMismatchText: '',
      customCategoryIndex: -1,
      customCategoryId: null,
      customCategoryName: ''
    })
    this.loadCustomCategories(type)
  },

  onCustomNameInput(e) {
    this.setData({ customName: (e.detail && e.detail.value) || '' })
  },

  onCustomDescInput(e) {
    this.setData({ customDescription: (e.detail && e.detail.value) || '' })
  },

  /**
   * 分类按类型缓存；切换类型只重新过滤，不重复请求。
   * 分类接口失败时保留手动选择入口并由 toast 提示，不阻断页面。
   */
  loadCustomCategories(type) {
    const that = this
    const cached = this._categoriesByType && this._categoriesByType[type]
    if (cached) {
      this.applyCustomCategories(cached, null)
      return Promise.resolve(cached)
    }
    return studentApi.listTagCategories(type).then(function (data) {
      const list = data || []
      that._categoriesByType = that._categoriesByType || {}
      that._categoriesByType[type] = list
      if (that.data.customType === type) {
        that.applyCustomCategories(list, null)
      }
      return list
    }).catch(function () {
      wx.showToast({ title: '分类加载失败，请重试', icon: 'none' })
      return []
    })
  },

  applyCustomCategories(list, preferredId) {
    const names = []
    let index = -1
    for (let i = 0; i < list.length; i++) {
      names.push(list[i].categoryName)
      if (preferredId && list[i].id === preferredId) {
        index = i
      }
    }
    const category = index >= 0 ? list[index] : null
    this.setData({
      customCategories: list,
      customCategoryNames: names,
      customCategoryIndex: index,
      customCategoryId: category ? category.id : (preferredId || null),
      customCategoryName: category
        ? category.categoryName
        : (preferredId ? this.data.customCategoryName : '')
    })
  },

  onCategoryChange(e) {
    const index = Number(e.detail && e.detail.value)
    const category = this.data.customCategories[index]
    if (!category) {
      return
    }
    this.setData({
      customCategoryIndex: index,
      customCategoryId: category.id,
      customCategoryName: category.categoryName
    })
  },

  validateCustomInput() {
    const name = (this.data.customName || '').trim()
    if (!name) {
      wx.showToast({ title: '请输入标签名称', icon: 'none' })
      return null
    }
    if (name.length > 50) {
      wx.showToast({ title: '标签名称不能超过50个字符', icon: 'none' })
      return null
    }
    if ((this.data.customDescription || '').length > 255) {
      wx.showToast({ title: '标签说明不能超过255个字符', icon: 'none' })
      return null
    }
    return name
  },

  onClassify() {
    if (this.data.customClassifying || this.data.customSaving) {
      return
    }
    const name = this.validateCustomInput()
    if (!name) {
      return
    }
    const that = this
    this.setData({ customClassifying: true })
    studentApi.classifyCustomTag({
      tagName: name,
      tagType: this.data.customType,
      description: this.data.customDescription
    }).then(function (result) {
      if (that._unloaded || !result) {
        return
      }
      const type = result.tagType === TAG_TYPE_SKILL ? TAG_TYPE_SKILL : TAG_TYPE_INTEREST
      const confidence = typeof result.confidence === 'number'
        ? Math.round(result.confidence * 100) + '%' : ''
      that.setData({
        customResult: result,
        customType: type,
        customConfidenceText: result.aiAvailable ? confidence : '',
        customTypeMismatchText: result.typeMismatch
          ? 'AI 判断该标签更接近' + (type === TAG_TYPE_SKILL ? '技能' : '兴趣')
          : ''
      })
      const list = (that._categoriesByType && that._categoriesByType[type]) || []
      if (list.length) {
        that.applyCustomCategories(list, result.categoryId)
      } else {
        // 分类还没加载完时先记住 AI 推荐，加载完成后按 ID 对齐
        that.setData({
          customCategoryId: result.categoryId || null,
          customCategoryName: result.categoryName || ''
        })
        that.loadCustomCategories(type).then(function (loaded) {
          if (loaded && loaded.length) {
            that.applyCustomCategories(loaded, result.categoryId)
          }
        })
      }
    }).catch(function (err) {
      // AI 服务失败不阻断手动选择分类
      if (!that._unloaded) {
        wx.showToast({ title: (err && err.message) || 'AI 识别失败，请手动选择分类', icon: 'none' })
      }
    }).then(function () {
      if (!that._unloaded) {
        that.setData({ customClassifying: false })
      }
    })
  },

  onCustomSave() {
    this.submitCustom(false)
  },

  onUseSuggested() {
    if (!this.data.customResult || !this.data.customResult.suggestedExistingTagId) {
      return
    }
    this.submitCustom(true)
  },

  submitCustom(confirmSimilar) {
    if (this.data.customSaving || this.data.customClassifying) {
      return
    }
    const name = this.validateCustomInput()
    if (!name) {
      return
    }
    if (!this.data.customCategoryId) {
      wx.showToast({ title: '请选择标签分类', icon: 'none' })
      return
    }
    const that = this
    let confirmRequired = false
    this.setData({ customSaving: true })

    studentApi.saveCustomTag({
      tagName: name,
      tagType: this.data.customType,
      categoryId: this.data.customCategoryId,
      description: this.data.customDescription,
      confirmSimilar: !!confirmSimilar
    }).then(function (result) {
      if (that._unloaded || !result) {
        return
      }
      if (result.result === 'CONFIRM_REQUIRED') {
        confirmRequired = true
        that.setData({ customSaving: false })
        wx.showModal({
          title: '存在相似标签',
          content: result.message + '，仍要创建吗？',
          confirmText: '仍要创建',
          success: function (res) {
            if (res.confirm) {
              that.submitCustom(true)
            }
          }
        })
        return
      }
      let toast = '标签已提交审核'
      if (result.result === 'REUSED_EXISTING') {
        toast = '已添加现有标签'
      } else if (result.result === 'ALREADY_PENDING') {
        toast = '该标签仍在审核中，已添加'
      }
      wx.showToast({ title: toast, icon: 'success' })
      that.setData({ customVisible: false, customResult: null, dirty: false })
      that.disableLeaveGuard()
      // 成功后刷新列表，让待审核标签与最新关联状态可见
      that.loadAll()
      return result
    }).catch(function () {
      // 后端业务错误已由 request.js 展示，保留弹窗便于修改
    }).then(function () {
      if (!that._unloaded && !confirmRequired) {
        that.setData({ customSaving: false })
      }
    })
  }
}))
