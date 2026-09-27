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
 * 移动端适配：桌面端用宽表格并排展示一个格内的多条课程，手机宽度放不下，
 * 因此格内只显示课程名与「+N」角标，点击后用弹窗列出该时间段的全部课程
 * （教师 / 教室 / 周次 / 单双周），信息不丢失。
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

/** 与 admin 端课表一致的栅格尺寸（rpx） */
const CELL_W = 170
const CELL_H = 112
const HEAD_H = 64
/** 课程块与网格线之间留出的缝隙 */
const BLOCK_GAP = 6

/** 与 Web 端一致的导入限制 */
const ALLOWED_EXT = ['xls', 'xlsx', 'html', 'htm']
const MAX_SIZE = 10 * 1024 * 1024

const SECTIONS = []
for (let i = 1; i <= SECTION_COUNT; i++) {
  SECTIONS.push(i)
}

Page({
  data: {
    sections: SECTIONS,
    weekdays: WEEKDAYS,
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
   * 按「星期-开始节-结束节」聚合为网格块。
   * 同一个格子里的多条课程（教务系统按单双周拆分）合并在同一块内展示。
   */
  buildBlocks(courses) {
    const map = {}
    const order = []
    for (let i = 0; i < courses.length; i++) {
      const c = courses[i]
      const key = c.weekday + '-' + c.startSection + '-' + c.endSection
      if (!map[key]) {
        map[key] = []
        order.push(key)
      }
      map[key].push(c)
    }
    return order.map(function (key) {
      const parts = key.split('-')
      const weekday = Number(parts[0])
      const startSection = Number(parts[1])
      const endSection = Number(parts[2])
      const list = map[key]
      const span = endSection - startSection + 1
      return {
        key: key,
        list: list,
        title: list[0].courseName || '未命名课程',
        extra: list.length > 1 ? '+' + (list.length - 1) : '',
        style: 'left:' + ((weekday - 1) * CELL_W) + 'rpx;' +
          'top:' + (HEAD_H + (startSection - 1) * CELL_H) + 'rpx;' +
          'width:' + (CELL_W - BLOCK_GAP) + 'rpx;' +
          'height:' + (span * CELL_H - BLOCK_GAP) + 'rpx;'
      }
    })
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
      parts.push('教师：' + (c.teacherName || '—'))
      parts.push('教室：' + (c.classroom || '—'))
      const week = format.weekText(c)
      if (week) {
        parts.push('周次：' + week)
      }
      parts.push('节次：' + format.sectionText(c.startSection, c.endSection))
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
        const ext = (file.name.split('.').pop() || '').toLowerCase()
        if (ALLOWED_EXT.indexOf(ext) < 0) {
          wx.showToast({ title: '仅支持 .xls/.xlsx/.html/.htm 课表文件', icon: 'none' })
          return
        }
        if (file.size > MAX_SIZE) {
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
    const that = this
    this.setData({ importing: true })
    wx.showLoading({ title: '正在导入…', mask: true })

    scheduleApi.importSchedule(filePath).then(function (res) {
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
    }).then(function () {
      wx.hideLoading()
      that.setData({ importing: false })
    })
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
})
