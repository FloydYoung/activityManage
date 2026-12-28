// 组织编码全局唯一，可区分同名学院或系中的同名专业。
export function majorLabel(major) {
  const path = [major.collegeName || '未分配', major.departmentName, major.majorName].filter(Boolean)
  return path.join(' / ') + (major.organizationCode ? ' · ' + major.organizationCode : '')
}
