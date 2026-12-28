/**
 * 日期时间选择器统一工具。
 *
 * 所有活动时间字段统一使用 'YYYY-MM-DD HH:mm'，后端也按该格式接收/返回。
 * 同格式字符串可直接按字典序比较，避免前端自行解析时区造成偏移。
 */

export const DATETIME_FORMAT = 'YYYY-MM-DD HH:mm'

function at(daysFromNow, hour, minute) {
  const date = new Date()
  date.setDate(date.getDate() + daysFromNow)
  date.setHours(hour, minute, 0, 0)
  return date
}

/** 常用时间快捷项，减少手动输入 */
export function datetimeShortcuts() {
  return [
    { text: '今天 09:00', value: () => at(0, 9, 0) },
    { text: '今天 14:00', value: () => at(0, 14, 0) },
    { text: '明天 09:00', value: () => at(1, 9, 0) },
    { text: '一周后 09:00', value: () => at(7, 9, 0) },
    { text: '现在', value: () => new Date() }
  ]
}

/**
 * 返回指定字段违反的时间关系提示；无问题返回空字符串。
 * 规则与后端 ActivityServiceImpl.validateTimes 保持一致，不新增业务约束。
 */
export function timeFieldError(field, form) {
  const startTime = form.startTime || ''
  const endTime = form.endTime || ''
  const signupStartTime = form.signupStartTime || ''
  const signupEndTime = form.signupEndTime || ''

  if (field === 'signupStartTime' && signupEndTime && signupStartTime >= signupEndTime) {
    return '报名开始时间必须早于报名截止时间'
  }
  if (field === 'signupEndTime') {
    if (signupStartTime && signupEndTime <= signupStartTime) {
      return '报名截止时间必须晚于报名开始时间'
    }
    if (startTime && signupEndTime > startTime) {
      return '报名截止时间不能晚于活动开始时间'
    }
  }
  if (field === 'startTime') {
    if (endTime && startTime >= endTime) {
      return '活动开始时间必须早于活动结束时间'
    }
    if (signupEndTime && signupEndTime > startTime) {
      return '活动开始时间不能早于报名截止时间'
    }
  }
  if (field === 'endTime' && startTime && endTime <= startTime) {
    return '活动结束时间必须晚于活动开始时间'
  }
  return ''
}

/** 表单整体时间关系校验（提交前兜底）；返回第一条错误 */
export function firstTimeError(form) {
  return (
    timeFieldError('signupStartTime', form) ||
    timeFieldError('signupEndTime', form) ||
    timeFieldError('startTime', form) ||
    timeFieldError('endTime', form)
  )
}

/** 格式化下载文件名中的时间戳 */
export function downloadTimestamp(date = new Date()) {
  const pad = (n) => String(n).padStart(2, '0')
  return (
    date.getFullYear() +
    pad(date.getMonth() + 1) +
    pad(date.getDate()) +
    pad(date.getHours()) +
    pad(date.getMinutes()) +
    pad(date.getSeconds())
  )
}
