import { onBeforeUnmount, ref, watch } from 'vue'

export const assignmentFilters = {
  scope: String, source: String, userId: [Number, String], directoryId: [Number, String],
  baseId: [Number, String], organizationId: [Number, String], assignmentId: [Number, String]
}

export const statuses = {
  PENDING: ['未生效', 'info'], ACTIVE: ['生效中', 'success'], EXPIRING: ['即将到期', 'warning'],
  EXPIRED: ['已过期', 'danger'], DISABLED: ['已停用', 'info'], REVOKED: ['已撤销', 'info']
}
export const types = { SCHOOL: '学校', COLLEGE: '二级学院', DEPARTMENT: '系', FUNCTIONAL_DEPARTMENT: '校级职能部门' }
export const ranges = {
  GLOBAL: '全局数据', ORGANIZATION_AND_DESCENDANTS: '当前组织及下级组织',
  CURRENT_ORGANIZATION: '当前组织', SELF: '本人数据'
}
export const minute = (value, empty = '未记录') => value ? String(value).replace('T', ' ').slice(0, 16) : empty
export const period = row => minute(row.startsAt, row.source === 'BUILT_IN' ? '授予时' : '立即') + ' 至 ' + minute(row.endsAt, '长期')

// 每个抽屉/列表维护独立的分页游标。快速切换用户或组织时丢弃已过时的请求。
export function useAssignmentPage(api, params) {
  const page = ref(1), size = ref(10), total = ref(0), rows = ref([])
  const loading = ref(false), failed = ref(false)
  let sequence = 0
  onBeforeUnmount(() => { sequence++ })
  async function reload() {
    const request = ++sequence
    loading.value = true
    failed.value = false
    try {
      const result = await api({ ...params(), page: page.value, size: size.value })
      if (request !== sequence) return
      total.value = result.total
      if (page.value > 1 && (page.value - 1) * size.value >= total.value) {
        page.value = Math.max(1, Math.ceil(total.value / size.value))
        return reload()
      }
      rows.value = result.rows
    } catch {
      if (request === sequence) {
        failed.value = true
        rows.value = []
        total.value = 0
      }
    } finally {
      if (request === sequence) loading.value = false
    }
  }
  function search() {
    rows.value = []
    page.value = 1
    return reload()
  }
  watch(params, search, { immediate: true })
  return { page, size, total, rows, loading, failed, reload, search }
}
