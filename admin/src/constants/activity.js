// 活动状态常量（与后端 ActivityStatus 保持一致，切勿自行改值）
export const ACTIVITY_STATUS = {
  DRAFT: 0, // 草稿
  PENDING: 1, // 待审核
  PUBLISHED: 2, // 已发布
  IN_PROGRESS: 3, // 进行中
  ENDED: 4, // 已结束
  CANCELLED: 5, // 已取消
  ARCHIVED: 6 // 已归档
}

const STATUS_META = {
  [ACTIVITY_STATUS.DRAFT]: { label: '草稿', tag: 'info' },
  [ACTIVITY_STATUS.PENDING]: { label: '待审核', tag: 'warning' },
  [ACTIVITY_STATUS.PUBLISHED]: { label: '已发布', tag: 'success' },
  [ACTIVITY_STATUS.IN_PROGRESS]: { label: '进行中', tag: 'primary' },
  [ACTIVITY_STATUS.ENDED]: { label: '已结束', tag: 'info' },
  [ACTIVITY_STATUS.CANCELLED]: { label: '已取消', tag: 'danger' },
  [ACTIVITY_STATUS.ARCHIVED]: { label: '已归档', tag: 'info' }
}

// 状态下拉选项（按数值升序）
export const ACTIVITY_STATUS_OPTIONS = Object.keys(ACTIVITY_STATUS).map((key) => ({
  value: ACTIVITY_STATUS[key],
  label: STATUS_META[ACTIVITY_STATUS[key]].label
}))

export function statusName(status) {
  const meta = STATUS_META[status]
  return meta ? meta.label : '未知'
}

/** 成长画像按类型编码统计，这些编码不允许修改或删除（可停用） */
export const PROTECTED_TYPE_CODES = ['COMPETITION', 'LECTURE', 'SPORTS', 'VOLUNTEER']

export function statusTagType(status) {
  const meta = STATUS_META[status]
  return meta ? meta.tag : 'info'
}
