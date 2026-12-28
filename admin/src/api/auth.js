import request from '@/utils/request'

export function login(data) {
  return request.post('/auth/login', data)
}

export function logout() {
  return request.post('/auth/logout')
}

export function getInfo() {
  return request.get('/auth/info')
}

export function switchWorkspace(id) {
  return request.put('/auth/workspace/' + encodeURIComponent(id))
}

export function switchOrganization(organizationId) {
  return request.put('/auth/current-organization', { organizationId })
}

export function getOrganizationScope() {
  return request.get('/auth/organization-scope')
}

/** 当前用户修改密码；首次登录强制改密也使用此接口 */
export function changePassword(data) {
  return request.put('/auth/password', data)
}
