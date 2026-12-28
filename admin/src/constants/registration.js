// 报名状态常量（与后端 RegistrationStatus 保持一致，切勿自行改值）
export const REGISTRATION_STATUS = {
  CANCELLED: 0, // 已取消
  REGISTERED: 1, // 已报名（有效）
  PENDING_CONFIRM: 2 // 待确认（活动延期后）
}

const STATUS_META = {
  [REGISTRATION_STATUS.CANCELLED]: { label: '已取消', tag: 'info' },
  [REGISTRATION_STATUS.REGISTERED]: { label: '已报名', tag: 'success' },
  [REGISTRATION_STATUS.PENDING_CONFIRM]: { label: '待确认', tag: 'warning' }
}

export const REGISTRATION_STATUS_OPTIONS = [
  { value: REGISTRATION_STATUS.REGISTERED, label: '已报名' },
  { value: REGISTRATION_STATUS.PENDING_CONFIRM, label: '待确认' },
  { value: REGISTRATION_STATUS.CANCELLED, label: '已取消' }
]

export function registrationStatusName(status) {
  // 与后端 RegistrationStatus.statusName 保持一致
  if (status === null || status === undefined) return '未报名'
  const meta = STATUS_META[status]
  return meta ? meta.label : '未知'
}

export function registrationStatusTag(status) {
  const meta = STATUS_META[status]
  return meta ? meta.tag : 'info'
}
