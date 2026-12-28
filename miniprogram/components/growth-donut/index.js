/**
 * 活动类型参与饼图（原生 Canvas 2D 环形图，无第三方依赖）
 *
 * 数据全部来自后端 activityTypeDistribution / totalParticipatedActivities：
 *   - 不重新计算类型数量或占比；
 *   - 只做颜色分配、Canvas 坐标换算和点击高亮；
 *   - 空数组或总数为 0 时显示空状态，不绘制空圆环。
 */

const COLORS = [
  '#1f7a5a',
  '#4f9f7f',
  '#8bc7ae',
  '#c9a227',
  '#7a8fa6',
  '#b47b5e',
  '#6b8e6b',
  '#a3a3a3'
]

function formatPercent(value) {
  const number = Number(value)
  if (!isFinite(number)) {
    return '0%'
  }
  return String(Math.round(number * 100) / 100) + '%'
}

Component({
  options: { styleIsolation: 'apply-shared' },

  properties: {
    /** 后端 activityTypeDistribution */
    items: { type: Array, value: [] },
    /** 后端 totalParticipatedActivities */
    total: { type: Number, value: 0 }
  },

  data: {
    hasData: false,
    segments: [],
    activeIndex: -1
  },

  observers: {
    'items, total': function (items, total) {
      this.prepare(items, total)
    }
  },

  lifetimes: {
    ready() {
      this._detached = false
      this.prepare(this.data.items, this.data.total)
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
    prepare(items, total) {
      const list = items || []
      const segments = list.map(function (item, index) {
        const typeId = item.typeId
        return {
          key: typeId !== null && typeId !== undefined ? 't' + typeId : 'u' + index,
          typeId: typeId,
          typeName: item.typeName || '未分类',
          activityCount: Number(item.activityCount) || 0,
          percentage: Number(item.percentage) || 0,
          percentageText: formatPercent(item.percentage),
          color: COLORS[index % COLORS.length]
        }
      })
      const sum = segments.reduce(function (totalCount, item) {
        return totalCount + item.activityCount
      }, 0)
      const resolvedTotal = Number(total) > 0 ? Number(total) : sum
      const hasData = segments.length > 0 && resolvedTotal > 0

      this._segments = segments
      this._total = resolvedTotal
      this._retry = 0

      const that = this
      this.setData({ segments: segments, hasData: hasData, activeIndex: -1 }, function () {
        that.scheduleDraw()
      })
    },

    onLegendTap(e) {
      const index = Number(e.currentTarget.dataset.index)
      if (!isFinite(index)) {
        return
      }
      this.setActive(index === this.data.activeIndex ? -1 : index)
    },

    onCanvasTap(e) {
      if (!this.data.hasData || !this._rect) {
        return
      }
      const touch = (e.changedTouches && e.changedTouches[0]) ||
        (e.touches && e.touches[0])
      let x
      let y
      if (touch && typeof touch.x === 'number') {
        // Canvas 触摸事件的 x/y 为画布内坐标
        x = touch.x
        y = touch.y
      } else if (touch && typeof touch.clientX === 'number') {
        x = touch.clientX - this._rect.left
        y = touch.clientY - this._rect.top
      } else if (e.detail && typeof e.detail.x === 'number') {
        x = e.detail.x
        y = e.detail.y
      } else {
        return
      }

      const cx = this._rect.width / 2
      const cy = this._rect.height / 2
      const geometry = this.geometry(this._rect)
      const distance = Math.sqrt(Math.pow(x - cx, 2) + Math.pow(y - cy, 2))
      if (distance < geometry.inner - 2 || distance > geometry.outer + 8) {
        this.setActive(-1)
        return
      }

      let angle = Math.atan2(y - cy, x - cx) + Math.PI / 2
      if (angle < 0) {
        angle += Math.PI * 2
      }
      let accumulated = 0
      for (let i = 0; i < this._segments.length; i++) {
        const portion = this._segments[i].activityCount / this._total * Math.PI * 2
        if (angle >= accumulated && angle < accumulated + portion) {
          this.setActive(i === this.data.activeIndex ? -1 : i)
          return
        }
        accumulated += portion
      }
    },

    setActive(index) {
      if (index === this.data.activeIndex) {
        return
      }
      const that = this
      this.setData({ activeIndex: index }, function () {
        that.scheduleDraw()
      })
    },

    scheduleDraw() {
      if (this._drawTimer) {
        clearTimeout(this._drawTimer)
      }
      if (this._detached || !this.data.hasData) {
        return
      }
      const that = this
      this._drawTimer = setTimeout(function () {
        that._drawTimer = null
        that.draw()
      }, 30)
    },

    draw() {
      if (this._detached || !this.data.hasData) {
        return
      }
      const that = this
      const query = this.createSelectorQuery()
      query.select('#growthDonut').fields({ node: true, size: true, rect: true }).exec(function (res) {
        const info = res && res[0]
        if (!info || !info.node || !info.width || !info.height) {
          if ((that._retry = (that._retry || 0) + 1) <= 2) {
            that._retryTimer = setTimeout(function () { that.draw() }, 60)
          }
          return
        }
        that._retry = 0
        that._rect = {
          left: info.left || 0,
          top: info.top || 0,
          width: info.width,
          height: info.height
        }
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
          // Canvas 不可用时保留图例和空状态能力，不阻断页面
        }
      })
    },

    geometry(rect) {
      const outer = Math.min(rect.width, rect.height) * 0.36
      return {
        outer: outer,
        inner: outer * 0.58
      }
    },

    drawChart(ctx, width, height) {
      const cx = width / 2
      const cy = height / 2
      const geometry = this.geometry({ width: width, height: height })
      const segments = this._segments
      const active = this.data.activeIndex
      let start = -Math.PI / 2

      ctx.clearRect(0, 0, width, height)

      for (let i = 0; i < segments.length; i++) {
        const portion = segments[i].activityCount / this._total * Math.PI * 2
        if (portion <= 0) {
          continue
        }
        const end = start + portion
        const radius = geometry.outer + (active === i ? 3 : 0)

        ctx.globalAlpha = active >= 0 && active !== i ? 0.35 : 1
        ctx.beginPath()
        ctx.arc(cx, cy, radius, start, end)
        ctx.arc(cx, cy, geometry.inner, end, start, true)
        ctx.closePath()
        ctx.fillStyle = segments[i].color
        ctx.fill()
        // 白色描边形成 2px 间隙，避免相邻色块粘连
        ctx.strokeStyle = '#ffffff'
        ctx.lineWidth = 2
        ctx.stroke()
        start = end
      }

      ctx.globalAlpha = 1
      ctx.textAlign = 'center'
      ctx.textBaseline = 'middle'
      ctx.fillStyle = '#1f7a5a'
      ctx.font = 'bold 22px sans-serif'
      ctx.fillText(String(this._total), cx, cy - 6)
      ctx.fillStyle = '#8a929e'
      ctx.font = '10px sans-serif'
      ctx.fillText('场有效参与', cx, cy + 16)
    }
  }
})
