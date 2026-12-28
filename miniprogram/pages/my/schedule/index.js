/**
 * 我的课表
 *
 * 真实接口（后端契约实读 ScheduleController）：
 *   GET  /api/student/schedule                        本人标准课程
 *   POST /api/student/schedule/import                 multipart 字段名 file
 *   GET  /api/student/schedule/import/{id}/errors     某次导入的失败单元格明细
 *
 * 展示规则与 Web 端课表保持一致（12 节次 × 周一至周日；同一格内的多条课程
 * 由单双周拆分产生），不新增也没有修改任何课表数据。
 *
 * 移动端适配：课程块加宽加高，块内直接展示课程名、教室、教师、周次（含单双周）
 * 与「+N」角标；节次区间重叠的课程合并为一个块，避免相互覆盖。点击课程块后用
 * 弹窗列出该时间段的全部课程（星期 / 节次 / 教师 / 教室 / 周次 / 校区 / 课程代码），
 * 长课程名在块内最多两行，完整名称在弹窗中可读。
 */

const auth = require('../../../utils/auth')
const scheduleApi = require('../../../api/schedule')
const format = require('../../../utils/format')

const SECTION_COUNT = 12
const WEEKDAYS = [
  { value: 1, label: '周一' },
  { value: 2, label: '周二' },
  { value: 3, label: '周三' },
  { value: 4, label: '周四' },
  { value: 5, label: '周五' },
  { value: 6, label: '周六' },
  { value: 7, label: '周日' }
]

/**
 * 手机端栅格尺寸（rpx）。
 * 比 Web 端更宽更高：优先保证课程名、教室、教师可读，宁可横向滚动，
 * 也不把 7 天压缩到一屏导致文字不可辨认。
 */
const CELL_W = 200
const CELL_H = 200
const HEAD_H = 64
/** 课程块与网格线之间留出的缝隙 */
const BLOCK_GAP = 8

/** 星期中文名（课程详情弹窗使用） */
const WEEKDAY_LABEL = {}
WEEKDAYS.forEach(function (day) {
  WEEKDAY_LABEL[day.value] = day.label
})

/** 与 Web 端一致的导入限制 */
const ALLOWED_EXT = ['xls', 'xlsx', 'html', 'htm']
const MAX_SIZE = 10 * 1024 * 1024

const SECTIONS = []
for (let i = 1; i <= SECTION_COUNT; i++) {
  SECTIONS.push(i)
}

const pageGuard = require('../../../utils/page-guard')

Page(pageGuard({
  data: {
    sections: SECTIONS,
    weekdays: WEEKDAYS,
    /** 网格尺寸统一由 JS 下发，标题、节次列与课程块共用同一组数值，保证对齐 */
    cellWidth: CELL_W,
    cellHeight: CELL_H,
    headHeight: HEAD_H,
    canvasWidth: WEEKDAYS.length * CELL_W,
    canvasHeight: HEAD_H + SECTION_COUNT * CELL_H,

    courses: [],
    courseCount: 0,
    blocks: [],

    loading: true,
    errorMessage: '',
    importing: false
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.loadSchedule()
  },

  onPullDownRefresh() {
    this.loadSchedule().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  onRetry() {
    this.loadSchedule()
  },

  loadSchedule() {
    const that = this
    this.setData({ loading: true, errorMessage: '' })
    return scheduleApi.mySchedule().then(function (rows) {
      const courses = rows || []
      that.setData({
        loading: false,
        courses: courses,
        courseCount: courses.length,
        blocks: that.buildBlocks(courses)
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '课表加载失败，请稍后重试'
      })
    })
  },

  /**
   * 按星期聚合课程块。
   *
   * 1. 同一星期内按开始节次排序；
   * 2. 节次区间重叠（或完全相同）的课程合并为一个块，块高覆盖并集区间，
   *    避免两个绝对定位的课程块相互覆盖；
   * 3. 同格多条课程（单双周拆分、同一时段不同课程）在块内用「+N」提示，
   *    点击后弹窗逐条列出完整信息。
   */
  buildBlocks(courses) {
    const byDay = {}
    const source = courses || []
    for (let i = 0; i < source.length; i++) {
      const c = source[i]
      const day = Number(c.weekday)
      if (!day || !Number(c.startSection)) {
        continue
      }
      if (!byDay[day]) {
        byDay[day] = []
      }
      byDay[day].push(c)
    }

    const that = this
    const blocks = []
    Object.keys(byDay).map(Number).sort(function (a, b) {
      return a - b
    }).forEach(function (day) {
      const list = byDay[day].slice().sort(function (a, b) {
        const startDiff = Number(a.startSection) - Number(b.startSection)
        return startDiff !== 0 ? startDiff : Number(a.endSection) - Number(b.endSection)
      })

      let cluster = []
      let clusterEnd = 0
      const flush = function () {
        if (cluster.length) {
          blocks.push(that.toBlock(day, cluster))
        }
        cluster = []
      }

      list.forEach(function (c) {
        const start = Number(c.startSection)
        const end = Number(c.endSection) || start
        if (!cluster.length || start > clusterEnd) {
          flush()
          cluster = [c]
          clusterEnd = end
        } else {
          cluster.push(c)
          if (end > clusterEnd) {
            clusterEnd = end
          }
        }
      })
      flush()
    })
    return blocks
  },

  /** 单个课程块：几何信息 + 首选课程摘要（完整信息在弹窗中查看） */
  toBlock(weekday, list) {
    let startSection = Number(list[0].startSection)
    let endSection = Number(list[0].endSection) || startSection
    list.forEach(function (c) {
      const start = Number(c.startSection)
      const end = Number(c.endSection) || start
      startSection = Math.min(startSection, start)
      endSection = Math.max(endSection, end)
    })
    const span = endSection - startSection + 1
    const first = list[0]
    return {
      key: weekday + '-' + startSection + '-' + endSection,
      weekday: weekday,
      startSection: startSection,
      endSection: endSection,
      list: list,
      title: first.courseName || '未命名课程',
      extra: list.length > 1 ? '+' + (list.length - 1) : '',
      weeks: format.weekText(first),
      placeText: first.classroom || '教室未填',
      teacherText: first.teacherName || '教师未填',
      style: 'left:' + ((weekday - 1) * CELL_W) + 'rpx;' +
        'top:' + (HEAD_H + (startSection - 1) * CELL_H) + 'rpx;' +
        'width:' + (CELL_W - BLOCK_GAP) + 'rpx;' +
        'height:' + (span * CELL_H - BLOCK_GAP) + 'rpx;'
    }
  },

  /** 点击课程块：列出该时间段的全部课程（多条时逐条列出） */
  onBlockTap(e) {
    const key = e.currentTarget.dataset.key
    const blocks = this.data.blocks
    let target = null
    for (let i = 0; i < blocks.length; i++) {
      if (blocks[i].key === key) {
        target = blocks[i]
        break
      }
    }
    if (!target) {
      return
    }
    const lines = target.list.map(function (c) {
      const parts = [c.courseName || '未命名课程']
      parts.push('星期：' + (WEEKDAY_LABEL[c.weekday] || '—') +
        ' · ' + (format.sectionText(c.startSection, c.endSection) || '节次未填'))
      parts.push('教师：' + (c.teacherName || '—') + ' · 教室：' + (c.classroom || '—'))
      const week = format.weekText(c)
      if (week) {
        parts.push('周次：' + week)
      }
      if (c.campus) {
        parts.push('校区：' + c.campus)
      }
      if (c.courseCode) {
        parts.push('课程代码：' + c.courseCode)
      }
      return parts.join('\n')
    })
    wx.showModal({
      title: target.list.length > 1 ? '该时间段共 ' + target.list.length + ' 门课程' : '课程详情',
      content: lines.join('\n\n'),
      showCancel: false,
      confirmText: '知道了'
    })
  },

  // ---------- 课表导入 ----------

  onImport() {
    if (this.data.importing) {
      return
    }
    const that = this
    wx.chooseMessageFile({
      count: 1,
      type: 'file',
      success(res) {
        const file = res.tempFiles && res.tempFiles[0]
        if (!file) {
          return
        }
        // 以文件名判断扩展名；极少数环境 name 缺失时回退到临时路径
        const fileName = file.name || file.path || ''
        const ext = (fileName.split('.').pop() || '').toLowerCase()
        if (ALLOWED_EXT.indexOf(ext) < 0) {
          wx.showToast({ title: '仅支持 .xls/.xlsx/.html/.htm 课表文件', icon: 'none' })
          return
        }
        if (file.size && file.size > MAX_SIZE) {
          wx.showToast({ title: '文件大小不能超过 10MB', icon: 'none' })
          return
        }
        if (that.data.courses.length) {
          wx.showModal({
            title: '提示',
            content: '重新导入将整体覆盖现有课表，确定继续吗？',
            success(confirm) {
              if (confirm.confirm) {
                that.doImport(file.path)
              }
            }
          })
          return
        }
        that.doImport(file.path)
      }
    })
  },

  doImport(filePath) {
    if (this.data.importing) {
      return
    }
    const that = this
    this.setData({ importing: true })
    wx.showLoading({ title: '正在导入…', mask: true })

    const finish = function () {
      // 结果弹窗出现前必须先收起 loading 遮罩，否则弹窗会被遮挡
      wx.hideLoading()
      that.setData({ importing: false })
    }

    scheduleApi.importSchedule(filePath).then(function (res) {
      wx.hideLoading()
      // 导入成功后刷新网格；等待失败明细期间网格仍可展示旧数据
      that.loadSchedule()
      if (res && res.failCount > 0 && res.importId) {
        return scheduleApi.importErrors(res.importId).then(function (rows) {
          that.showImportResult(res, rows || [])
        }).catch(function () {
          that.showImportResult(res, [])
        })
      }
      that.showImportResult(res, [])
    }).catch(function () {
      // 失败原因已由 request.js 原样展示
    }).then(finish)
  },

  /** 导入结果：成功/部分成功/失败 + 失败单元格明细（最多展示 5 条） */
  showImportResult(res, errors) {
    const data = res || {}
    let content = '共解析 ' + (data.totalCount || 0) + ' 个课程单元格：成功 ' +
      (data.successCount || 0) + ' 个，失败 ' + (data.failCount || 0) + ' 个。'
    if (!data.failCount && data.errorMessage) {
      content = data.errorMessage
    }
    if (errors.length) {
      const shown = errors.slice(0, 5).map(function (e) {
        return '第 ' + (e.rowNum || '-') + ' 行：' + (e.errorMessage || e.errorType || '解析失败')
      })
      content += '\n\n失败明细：\n' + shown.join('\n')
      if (errors.length > 5) {
        content += '\n…共 ' + errors.length + ' 条'
      }
    }
    wx.showModal({
      title: data.statusName || '导入结果',
      content: content,
      showCancel: false,
      confirmText: '知道了'
    })
  }
}))
