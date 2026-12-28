const roleNames = { FINANCE_APPROVER: '财务审批人员', FINANCE_MANAGER: '财务管理人员', ADMIN: '组织管理员', ACTIVITY_OWNER: '活动负责人' }

export function organizationRoles(org) {
  if (!org) return '未选择'
  if (org.academic) return '学生（学籍归属）'
  return org.roles.map(code => roleNames[code] || code).join(' / ') || '未授予组织角色'
}
