/**
 * 综合成长雷达图（原生 Canvas 2D，无第三方依赖）
 *
 * 数据全部来自后端 GrowthProfileVO.dimensions / gradeAverage：
 *   - 个人分数：dimensions[].score，available=false 或 score=null 不绘制；
 *   - 年级平均：gradeAverage.available=true 时读取 gradeAverage.dimensions[].score；
 *   - 前端只做坐标换算，不重新计算任何评分。
 *
 * 缺失维度不会被补成 0 分：有效维度不足 3 个时直接不绘制雷达图；
 * 3～5 个有效维度时只连接有效点，不闭合多边形。
 */

const DIM_META = [
  { code: 'participation_breadth', name: '参与广度' },
  { code: 'participation_depth', name: '参与深度' },
  { code: 'practice_ability', name: '实践能力' },
  { code: 'innovation_exploration', name: '创新探索' },
  { code: 'cultural_literacy', name: '文化素养' },
  { code: 'social_responsibility', name: '社会责任' }
]

const PERSONAL_COLOR = '#1f7a5a'
const PERSONAL_FILL = 'rgba(31, 122, 90, 0.14)'
const GRADE_COLOR = '#9aa1ac'
const GRADE_FILL = 'rgba(154, 161, 172, 0.10)'
const AXIS_COLOR = '#e3e7ee'
const GRID_COLOR = '#eef1f5'
const GRID_OUTER_COLOR = '#dfe4ea'
const LABEL_COLOR = '#5f6875'
const LABEL_MUTED = '#b4bac4'

Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 后端 dimensions 数组，按固定六维顺序取值 */
    dimensions: { type: Array, value: [] },
    /** 后端 gradeAverage 对象 */
    gradeAverage: { type: Object, value: null }
  },

  data: {
    validCount: 0,
    gradeAvailable: false
  },

  observers: {
    'dimensions, gradeAverage': function (dimensions, gradeAverage) {
      this.prepare(dimensions, gradeAverage)
    }
  },

  lifetimes: {
    ready() {
      this._detached = false
      this.prepare(this.data.dimensions, this.data.gradeAverage)
    },
    detached() {
      this._detached = true
      if (this._drawTimer) {
        clearTimeout(this._drawTimer)
        this._drawTimer = null
      }
      if (this._retryTimer) {
        clearTimeout(this._retryTimer)
        this._retryTimer = null
      }
    }
  },

  methods: {
    prepare(dimensions, gradeAverage) {
      const dims = this.normalizeDimensions(dimensions)
      const validCount = dims.filter(function (item) { return item.available }).length
      const gradeAvailable = !!(gradeAverage && gradeAverage.available)

      this._dims = dims
      this._gradeScores = this.normalizeGradeScores(gradeAverage)
      this._gradeAvailable = gradeAvailable
      this._retry = 0

      const that = this
      this.setData({ validCount: validCount, gradeAvailable: gradeAvailable }, function () {
        that.scheduleDraw()
      })
    },

    normalizeDimensions(raw) {
      const byCode = {}
      const list = raw || []
      list.forEach(function (item) {
        if (item && item.code) {
          byCode[item.code] = item
        }
      })
      return DIM_META.map(function (meta) {
        const item = byCode[meta.code] || {}
        const score = item.score === null || item.score === undefined ? null : Number(item.score)
        const validScore = score !== null && isFinite(score)
        const available = !!item.available && validScore
        return {
          code: meta.code,
          name: item.name || meta.name,
          score: validScore ? score : null,
          available: available
        }
      })
    },

    normalizeGradeScores(gradeAverage) {
      const map = {}
      if (!gradeAverage || !gradeAverage.available) {
        return map
      }
      const list = gradeAverage.dimensions || []
      list.forEach(function (item) {
        if (!item || !item.code || item.score === null || item.score === undefined) {
          return
        }
        const score = Number(item.score)
        if (isFinite(score)) {
          map[item.code] = score
        }
      })
      return map
    },

    scheduleDraw() {
      if (this._drawTimer) {
        clearTimeout(this._drawTimer)
      }
      if (this._detached || this.data.validCount < 3) {
        return
      }
      const that = this
      // 等 wx:if 对应的 canvas 节点完成渲染后再查询
      this._drawTimer = setTimeout(function () {
        that._drawTimer = null
        that.draw()
      }, 30)
    },

    draw() {
      if (this._detached || this.data.validCount < 3) {
        return
      }
      const that = this
      const query = this.createSelectorQuery()
      query.select('#growthRadar').fields({ node: true, size: true }).exec(function (res) {
        const info = res && res[0]
        if (!info || !info.node || !info.width || !info.height) {
          if ((that._retry = (that._retry || 0) + 1) <= 2) {
            that._retryTimer = setTimeout(function () { that.draw() }, 60)
          }
          return
        }
        that._retry = 0
        try {
          const dpr = (wx.getWindowInfo && wx.getWindowInfo().pixelRatio) || 2
          const canvas = info.node
          const width = info.width
          const height = info.height
          canvas.width = width * dpr
          canvas.height = height * dpr
          const ctx = canvas.getContext('2d')
          ctx.scale(dpr, dpr)
          that.drawChart(ctx, width, height)
        } catch (e) {
          // Canvas 不可用时保持页面其余内容可用，不抛出阻断渲染
        }
      })
    },

    drawChart(ctx, width, height) {
      const cx = width / 2
      const cy = height / 2
      const radius = Math.min(width, height) * 0.34
      const labelRadius = radius + 20
      const dims = this._dims || []

      ctx.clearRect(0, 0, width, height)

      // 1. 0/20/40/60/80/100 网格
      const levels = [0.2, 0.4, 0.6, 0.8, 1]
      for (let l = 0; l < levels.length; l++) {
        const levelRadius = radius * levels[l]
        this.tracePolygon(ctx, cx, cy, levelRadius, true)
        ctx.strokeStyle = levels[l] === 1 ? GRID_OUTER_COLOR : GRID_COLOR
        ctx.lineWidth = 1
        ctx.stroke()
      }

      // 2. 六条轴线
      for (let i = 0; i < dims.length; i++) {
        const outer = this.axisPoint(cx, cy, radius, i)
        ctx.beginPath()
        ctx.moveTo(cx, cy)
        ctx.lineTo(outer.x, outer.y)
        ctx.strokeStyle = AXIS_COLOR
        ctx.lineWidth = 1
        ctx.stroke()
      }

      // 3. 年级平均（灰色虚线；只连接有值的维度）
      if (this._gradeAvailable) {
        const gradePoints = []
        for (let i = 0; i < dims.length; i++) {
          const score = this._gradeScores[dims[i].code]
          if (score !== undefined) {
            gradePoints.push(this.scorePoint(cx, cy, radius, i, score))
          }
        }
        if (gradePoints.length >= 2) {
          this.tracePoints(ctx, gradePoints, gradePoints.length === dims.length)
          if (gradePoints.length === dims.length) {
            ctx.fillStyle = GRADE_FILL
            ctx.fill()
          }
          if (ctx.setLineDash) {
            ctx.setLineDash([4, 4])
          }
          ctx.strokeStyle = GRADE_COLOR
          ctx.lineWidth = 1.5
          ctx.stroke()
          if (ctx.setLineDash) {
            ctx.setLineDash([])
          }
          gradePoints.forEach(function (point) {
            ctx.beginPath()
            ctx.arc(point.x, point.y, 2.5, 0, Math.PI * 2)
            ctx.fillStyle = GRADE_COLOR
            ctx.fill()
          })
        }
      }

      // 4. 个人分数（深绿实线；缺失维度不补 0、不闭合）
      const personalPoints = []
      for (let i = 0; i < dims.length; i++) {
        if (dims[i].available) {
          personalPoints.push(this.scorePoint(cx, cy, radius, i, dims[i].score))
        }
      }
      if (personalPoints.length >= 2) {
        this.tracePoints(ctx, personalPoints, personalPoints.length === dims.length)
        if (personalPoints.length === dims.length) {
          ctx.fillStyle = PERSONAL_FILL
          ctx.fill()
        }
        ctx.strokeStyle = PERSONAL_COLOR
        ctx.lineWidth = 2
        ctx.lineJoin = 'round'
        ctx.lineCap = 'round'
        ctx.stroke()
      }
      personalPoints.forEach(function (point) {
        ctx.beginPath()
        ctx.arc(point.x, point.y, 3.5, 0, Math.PI * 2)
        ctx.fillStyle = PERSONAL_COLOR
        ctx.fill()
        ctx.strokeStyle = '#ffffff'
        ctx.lineWidth = 1.5
        ctx.stroke()
      })

      // 5. 0/20/40/60/80/100 刻度数字（沿顶部轴线，放在图形之上保证可读）
      ctx.font = '9px sans-serif'
      ctx.textAlign = 'left'
      ctx.textBaseline = 'middle'
      ctx.fillStyle = '#a7adb8'
      ctx.fillText('0', cx + 4, cy)
      for (let t = 1; t <= 5; t++) {
        const point = this.axisPoint(cx, cy, radius * t / 5, 0)
        ctx.fillText(String(t * 20), point.x + 4, point.y)
      }

      // 6. 维度名称放在最上层，避免被网格覆盖
      ctx.font = '11px sans-serif'
      ctx.textBaseline = 'middle'
      for (let i = 0; i < dims.length; i++) {
        const point = this.axisPoint(cx, cy, labelRadius, i)
        const cos = Math.cos(this.axisAngle(i))
        const sin = Math.sin(this.axisAngle(i))
        ctx.fillStyle = dims[i].available ? LABEL_COLOR : LABEL_MUTED
        ctx.textAlign = cos > 0.3 ? 'left' : (cos < -0.3 ? 'right' : 'center')
        const y = sin > 0.3 ? point.y + 2 : (sin < -0.3 ? point.y - 2 : point.y)
        ctx.fillText(dims[i].name, point.x, y)
      }
    },

    axisAngle(index) {
      return -Math.PI / 2 + index * Math.PI / 3
    },

    axisPoint(cx, cy, radius, index) {
      const angle = this.axisAngle(index)
      return {
        x: cx + Math.cos(angle) * radius,
        y: cy + Math.sin(angle) * radius
      }
    },

    scorePoint(cx, cy, radius, index, score) {
      const value = Math.max(0, Math.min(100, Number(score)))
      return this.axisPoint(cx, cy, radius * value / 100, index)
    },

    tracePolygon(ctx, cx, cy, radius, close) {
      ctx.beginPath()
      for (let i = 0; i < 6; i++) {
        const point = this.axisPoint(cx, cy, radius, i)
        if (i === 0) {
          ctx.moveTo(point.x, point.y)
        } else {
          ctx.lineTo(point.x, point.y)
        }
      }
      if (close) {
        ctx.closePath()
      }
    },

    tracePoints(ctx, points, close) {
      ctx.beginPath()
      points.forEach(function (point, index) {
        if (index === 0) {
          ctx.moveTo(point.x, point.y)
        } else {
          ctx.lineTo(point.x, point.y)
        }
      })
      if (close) {
        ctx.closePath()
      }
    }
  }
})
