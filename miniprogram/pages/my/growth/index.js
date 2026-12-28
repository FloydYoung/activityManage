/**
 * 成长发展（独立页面）
 *
 * 真实接口：
 *   GET /api/student/growth/profile  六维成长画像（雷达图 + 活动参与环形图）
 *   GET /api/student/profile         原有画像（活动类型分布，保留旧口径）
 *
 * 本页只负责展示；评分、占比、年级平均均由后端计算，前端不重新评分。
 */

const auth = require('../../../utils/auth')
const studentApi = require('../../../api/student')

function toNumberOrNull(value) {
  if (value === null || value === undefined || value === '') {
    return null
  }
  const number = Number(value)
  return isFinite(number) ? number : null
}

function displayScore(value) {
  const number = Number(value)
  if (!isFinite(number)) {
    return ''
  }
  return String(Math.round(number * 100) / 100)
}

function indicatorUnit(name) {
  if (name.indexOf('类型') >= 0) {
    return ' 种'
  }
  if (name.indexOf('月份') >= 0) {
    return ' 个月'
  }
  return ' 场'
}

function normalizeIndicators(indicators) {
  return (indicators || []).map(function (item) {
    const name = item.name || '统计指标'
    const unit = indicatorUnit(name)
    const value = Number(item.value) || 0
    const target = Number(item.target) || 0
    return {
      name: name,
      valueText: name + '：' + value + unit,
      targetText: target + unit
    }
  })
}

function normalizeGrowth(data, fallbackYear) {
  const source = data || {}
  const gradeAverage = source.gradeAverage || {
    available: false,
    sampleCount: 0,
    dimensions: []
  }
  const gradeAvailable = !!gradeAverage.available
  const gradeMap = {}
  const gradeDimensions = gradeAverage.dimensions || []
  gradeDimensions.forEach(function (item) {
    if (!item || !item.code || item.score === null || item.score === undefined) {
      return
    }
    const score = toNumberOrNull(item.score)
    if (score !== null) {
      gradeMap[item.code] = score
    }
  })

  const dimensions = (source.dimensions || []).map(function (item) {
    const score = toNumberOrNull(item.score)
    const hasScore = !!item.available && score !== null
    const gradeScore = gradeAvailable && gradeMap[item.code] !== undefined
      ? gradeMap[item.code]
      : null
    return {
      code: item.code,
      name: item.name || '未命名维度',
      score: score,
      hasScore: hasScore,
      scoreText: hasScore ? displayScore(score) : '',
      available: !!item.available,
      gradeScore: gradeScore,
      gradeScoreText: gradeScore !== null ? displayScore(gradeScore) : '',
      indicatorRows: hasScore ? normalizeIndicators(item.indicators) : [],
      note: item.note || ''
    }
  })

  const distribution = (source.activityTypeDistribution || []).map(function (item, index) {
    return {
      key: item.typeId !== null && item.typeId !== undefined ? 't' + item.typeId : 'u' + index,
      typeId: item.typeId,
      typeName: item.typeName || '未分类',
      activityCount: Number(item.activityCount) || 0,
      percentage: Number(item.percentage) || 0
    }
  })

  const dataStatus = source.dataStatus || (dimensions.some(function (item) {
    return item.hasScore
  }) ? 'PARTIAL' : 'EMPTY')

  return {
    year: source.year || fallbackYear,
    grade: source.grade || '',
    totalParticipatedActivities: Number(source.totalParticipatedActivities) || 0,
    activityTypeCount: Number(source.activityTypeCount) || 0,
    dimensions: dimensions,
    validDimensionCount: dimensions.filter(function (item) {
      return item.hasScore
    }).length,
    gradeAverage: gradeAverage,
    gradeAvailable: gradeAvailable,
    activityTypeDistribution: distribution,
    dataStatus: dataStatus,
    isEmpty: dataStatus === 'EMPTY'
  }
}

const pageGuard = require('../../../utils/page-guard')

Page(pageGuard({
  data: {
    growthYear: new Date().getFullYear(),

    /** 六维成长画像 */
    growth: null,
    growthLoading: true,
    growthError: '',
    growthLoaded: false,

    /** 原有画像中的活动类型分布（有效报名 + 活动已结束） */
    typeDistribution: [],
    hasTypeData: false,
    legacyLoading: true,
    legacyError: '',
    legacyLoaded: false
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.setData({ growthYear: new Date().getFullYear() })
    this.loadGrowth()
    this.loadLegacyDistribution()
  },

  /** 从其它页面返回时刷新，但避免与首次加载/下拉刷新重复请求 */
  onShow() {
    if (this.data.growthLoaded && !this.data.growthLoading) {
      this.loadGrowth()
    }
    if (this.data.legacyLoaded && !this.data.legacyLoading) {
      this.loadLegacyDistribution()
    }
  },

  onPullDownRefresh() {
    Promise.all([this.loadGrowth(), this.loadLegacyDistribution()]).then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onUnload() {
    // 丢弃页面卸载后的迟到响应，避免请求竞态
    this.growthReqSeq = (this.growthReqSeq || 0) + 1
    this.legacyReqSeq = (this.legacyReqSeq || 0) + 1
  },

  loadGrowth() {
    const that = this
    const seq = (this.growthReqSeq || 0) + 1
    this.growthReqSeq = seq
    this.setData({ growthLoading: true, growthError: '' })

    return studentApi.growthProfile(this.data.growthYear).then(function (data) {
      if (seq !== that.growthReqSeq) {
        return
      }
      that.setData({
        growthLoading: false,
        growthLoaded: true,
        growth: normalizeGrowth(data, that.data.growthYear),
        growthError: ''
      })
    }).catch(function (err) {
      if (seq !== that.growthReqSeq) {
        return
      }
      that.setData({
        growthLoading: false,
        growthLoaded: true,
        growthError: (err && err.message) || '成长画像加载失败，请稍后重试'
      })
    })
  },

  loadLegacyDistribution() {
    const that = this
    const seq = (this.legacyReqSeq || 0) + 1
    this.legacyReqSeq = seq
    this.setData({ legacyLoading: true, legacyError: '' })

    return studentApi.profile().then(function (data) {
      if (seq !== that.legacyReqSeq) {
        return
      }
      const source = data || {}
      that.setData({
        legacyLoading: false,
        legacyLoaded: true,
        legacyError: '',
        typeDistribution: that.buildDistribution(source.typeDistribution),
        hasTypeData: (source.typeDistribution || []).length > 0
      })
    }).catch(function (err) {
      if (seq !== that.legacyReqSeq) {
        return
      }
      that.setData({
        legacyLoading: false,
        legacyLoaded: true,
        legacyError: (err && err.message) || '活动类型分布加载失败，请稍后重试'
      })
    })
  },

  /** 仅把后端 count 换算成相对宽度用于条形展示，不重新统计 */
  buildDistribution(list) {
    const rows = list || []
    let max = 0
    for (let i = 0; i < rows.length; i++) {
      if (rows[i].count > max) {
        max = rows[i].count
      }
    }
    return rows.map(function (item) {
      const count = item.count || 0
      const percent = max > 0 ? Math.max(12, Math.round(count * 100 / max)) : 0
      return {
        typeId: item.typeId,
        typeName: item.typeName || '未分类',
        count: count,
        percent: percent
      }
    })
  },

  onGrowthRetry() {
    this.loadGrowth()
  },

  onLegacyRetry() {
    this.loadLegacyDistribution()
  }
}))
