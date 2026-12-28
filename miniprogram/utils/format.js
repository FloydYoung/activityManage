/**
 * 展示层格式化工具
 *
 * 后端时间统一输出 'yyyy-MM-dd HH:mm:ss' 字符串，这里只做展示转换，
 * 不改变任何后端字段。所有页面/组件共用，避免各处自行拼字符串。
 */

const config = require('../config/index')

const TIME_PATTERN = /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/

/** 活动状态：与后端 ActivityStatus 一一对应 */
const STATUS_LABEL = {
  0: '草稿',
  1: '待审核',
  2: '已发布',
  3: '进行中',
  4: '已结束',
  5: '已取消',
  6: '已归档'
}

/**
 * 安全解析后端时间字符串。
 * iOS 的 new Date() 不识别 'YYYY-MM-DD HH:mm:ss'，必须改用 '/' 分隔。
 */
function toTimestamp(value) {
  if (!value) {
    return null
  }
  const text = String(value).trim().replace(/-/g, '/').replace('T', ' ')
  const time = new Date(text).getTime()
  return isNaN(time) ? null : time
}

function matchParts(value) {
  if (!value) {
    return null
  }
  const m = TIME_PATTERN.exec(String(value))
  if (!m) {
    return null
  }
  return { year: m[1], month: m[2], day: m[3], hour: m[4], minute: m[5] }
}

/** '10-01 09:00' */
function shortDateTime(value) {
  const p = matchParts(value)
  return p ? p.month + '-' + p.day + ' ' + p.hour + ':' + p.minute : ''
}

/** '2026-10-01 09:00' */
function fullDateTime(value) {
  const p = matchParts(value)
  return p ? p.year + '-' + p.month + '-' + p.day + ' ' + p.hour + ':' + p.minute : ''
}

/** '2026-10-01' */
function dateOnly(value) {
  const p = matchParts(value)
  return p ? p.year + '-' + p.month + '-' + p.day : ''
}

/** 活动时间：同一天显示 '10-01 09:00-11:00'，跨天显示 '10-01 09:00 - 10-02 11:00' */
function activityTime(activity) {
  if (!activity) {
    return ''
  }
  const start = shortDateTime(activity.startTime)
  if (!start) {
    return '时间待定'
  }
  const end = shortDateTime(activity.endTime)
  if (!end) {
    return start
  }
  if (dateOnly(activity.startTime) === dateOnly(activity.endTime)) {
    const e = matchParts(activity.endTime)
    return start + '-' + e.hour + ':' + e.minute
  }
  return start + ' - ' + end
}

/** 时间区间（详情页用，带年份与完整分钟） */
function timeRange(startValue, endValue) {
  const start = fullDateTime(startValue)
  if (!start) {
    return '未设置'
  }
  const end = fullDateTime(endValue)
  return end ? start + ' ~ ' + end : start
}

/**
 * 卡片状态标签。
 *
 * 「已发布」的活动按报名窗口细分为 报名未开始 / 报名中 / 报名已截止，
 * 比直接显示后端状态名对学生更有意义；其余状态与后端 ActivityStatus 一致。
 */
function activityStatus(activity) {
  if (!activity) {
    return { text: '', theme: 'tag' }
  }
  const status = activity.status
  if (status === 6) {
    return { text: '已归档', theme: 'tag' }
  }
  if (status === 5) {
    return { text: '已取消', theme: 'tag tag-danger' }
  }
  if (status === 4) {
    return { text: '已结束', theme: 'tag' }
  }
  if (status === 0) {
    return { text: '草稿', theme: 'tag' }
  }
  if (status === 1) {
    return { text: '待审核', theme: 'tag tag-warning' }
  }
  if (status === 3) {
    return { text: '进行中', theme: 'tag tag-success' }
  }

  // status === 2（已发布）：按报名开放时间细分
  const now = Date.now()
  const start = toTimestamp(activity.signupStartTime)
  const end = toTimestamp(activity.signupEndTime)
  if (start !== null && now < start) {
    return { text: '报名未开始', theme: 'tag tag-primary' }
  }
  if (end !== null && now >= end + 60000) {
    return { text: '报名已截止', theme: 'tag tag-warning' }
  }
  return { text: '报名中', theme: 'tag tag-primary' }
}

/**
 * 距活动开始的时间提示（首页「我报名的即将开始的活动」）。
 * 只依据后端下发的 startTime 计算，不使用固定文案：
 *   即将开始（1 小时内）/ 今天开始 / 明天开始 / N天后开始
 */
function startHint(startTime) {
  const ts = toTimestamp(startTime)
  if (ts === null) {
    return ''
  }
  const now = Date.now()
  if (ts <= now) {
    return '即将开始'
  }
  if (ts - now <= 3600000) {
    return '即将开始'
  }
  const start = new Date(ts)
  const today = new Date(now)
  const startDay = new Date(start.getFullYear(), start.getMonth(), start.getDate()).getTime()
  const todayDay = new Date(today.getFullYear(), today.getMonth(), today.getDate()).getTime()
  // 用日历日差值，避免 23:59 → 00:01 被算成「0 天后」
  const days = Math.round((startDay - todayDay) / 86400000)
  if (days <= 0) {
    return '今天开始'
  }
  if (days === 1) {
    return '明天开始'
  }
  return days + '天后开始'
}

/**
 * 报名状态标签（与活动状态分开处理）。
 *
 * 只依据后端下发的 status / signupStartTime / signupEndTime 计算：
 *   - 报名中 / N天后截止 / 今天截止 / 报名已截止 / 报名未开始
 *   - 活动非报名期时直接展示活动状态含义（已结束/已取消/已归档/未发布）
 * 不推测名额、不编造热度。
 */
function registrationStatus(activity) {
  if (!activity) {
    return { text: '', theme: 'tag' }
  }
  const status = activity.status
  if (status === 5) {
    return { text: '活动已取消', theme: 'tag tag-danger' }
  }
  if (status === 6) {
    return { text: '已归档', theme: 'tag' }
  }
  if (status === 4) {
    return { text: '已结束', theme: 'tag' }
  }
  if (status === 0) {
    return { text: '未发布', theme: 'tag' }
  }
  if (status === 1) {
    return { text: '待审核', theme: 'tag tag-warning' }
  }

  const now = Date.now()
  const start = toTimestamp(activity.signupStartTime)
  const end = toTimestamp(activity.signupEndTime)
  if (start !== null && now < start) {
    return { text: '报名未开始', theme: 'tag' }
  }
  if (end !== null && now >= end + 60000) {
    return { text: '报名已截止', theme: 'tag' }
  }
  if (end !== null) {
    const days = Math.ceil((end - now) / 86400000)
    if (days <= 1) {
      return { text: '今天截止', theme: 'tag tag-warning' }
    }
    if (days <= 3) {
      return { text: days + '天后截止', theme: 'tag tag-warning' }
    }
  }
  return { text: '报名中', theme: 'tag tag-primary' }
}

/** 后端状态名（详情页展示「活动状态」用） */
function statusLabel(activity) {
  if (!activity) {
    return ''
  }
  return STATUS_LABEL[activity.status] || '未知'
}

/** 人数限制文案（后端 0 表示不限） */
function quotaText(maxParticipants) {
  if (maxParticipants === null || maxParticipants === undefined || maxParticipants === 0) {
    return '不限'
  }
  return maxParticipants + ' 人'
}

/**
 * 报名条件摘要。
 * 后端条件对象同时返回 ID 与名称，这里只用名称展示，拿不到名称时回退为「不限」。
 */
function conditionSummary(conditions) {
  const data = conditions || {}
  const groups = [
    { label: '专业要求', values: data.majorNames },
    { label: '年级要求', values: data.gradeNames },
    { label: '班级要求', values: data.classNames },
    { label: '技能要求', values: data.skillNames }
  ]
  const items = []
  let limited = false
  for (let i = 0; i < groups.length; i++) {
    const values = groups[i].values || []
    if (values.length) {
      limited = true
    }
    items.push({
      label: groups[i].label,
      value: values.length ? values.join('、') : '不限'
    })
  }
  return { items: items, limited: limited }
}

/* ============================================================
 * 以下为「我的报名 / 我的活动记录 / 课表 / 评价」展示工具
 * 只做展示转换，判定口径一律以后端返回的字段为准，不重新计算业务规则。
 * ============================================================ */

/** 课表周次文案：第3周 / 3-16周 / 3-16周(单) / 3-16周(双) —— 与 Web 端课表口径一致 */
function weekText(course) {
  if (!course) {
    return ''
  }
  const startWeek = course.startWeek
  const endWeek = course.endWeek
  if (!startWeek || !endWeek) {
    return ''
  }
  const range = startWeek === endWeek ? '第' + startWeek + '周' : startWeek + '-' + endWeek + '周'
  if (course.weekType === 1) {
    return range + '(单)'
  }
  if (course.weekType === 2) {
    return range + '(双)'
  }
  return range
}

/** 课表节次文案：第1-2节 / 第3节 */
function sectionText(startSection, endSection) {
  if (!startSection) {
    return ''
  }
  if (!endSection || endSection === startSection) {
    return '第' + startSection + '节'
  }
  return '第' + startSection + '-' + endSection + '节'
}

/**
 * 评分星串（用于列表只读展示）。
 * 后端 rating 为 null 表示未评价，此处返回空串，由调用方决定显示「未评价」。
 */
function ratingStars(rating) {
  if (rating === null || rating === undefined) {
    return ''
  }
  let text = ''
  for (let i = 1; i <= 5; i++) {
    text += i <= rating ? '★' : '☆'
  }
  return text
}

/** 评分文案：5 分 / 未评价 */
function ratingText(rating) {
  if (rating === null || rating === undefined) {
    return '未评价'
  }
  return rating + ' 分'
}

/** 签到文案：已签到 / 未签到（依据后端 checkTime 是否存在） */
function checkinText(checkTime) {
  return checkTime ? '已签到' : '未签到'
}

/** 报名状态文案（依据后端 registrationStatus：1=已报名，2=待确认，0=已取消） */
function registrationText(status) {
  if (status === 1) {
    return '已报名'
  }
  if (status === 2) {
    return '待确认'
  }
  return '已取消'
}

/** 补全文件访问地址：后端返回受控文件 /api/files/...（可能带签名查询参数），需拼上当前环境 BaseURL */
function fileUrl(url) {
  if (!url) {
    return ''
  }
  if (/^https?:\/\//i.test(url)) {
    return url
  }
  return config.baseUrl + url
}

function scopeText(scopes) {
  return (scopes || []).map(item => item.scopeType === 'SCHOOL' ? '全校' : item.name)
    .filter(Boolean).join('、')
}

module.exports = {
  scopeText,
  toTimestamp,
  shortDateTime,
  fullDateTime,
  dateOnly,
  activityTime,
  timeRange,
  activityStatus,
  registrationStatus,
  statusLabel,
  startHint,
  quotaText,
  conditionSummary,
  weekText,
  sectionText,
  ratingStars,
  ratingText,
  checkinText,
  registrationText,
  fileUrl
}
