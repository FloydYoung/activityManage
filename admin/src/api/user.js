import request from '@/utils/request'

export function pageUser(params) {
  return request.get('/system/user/page', { params })
}

export function getUser(id) {
  return request.get(`/system/user/${id}`)
}

export function addUser(data) {
  return request.post('/system/user', data)
}

export function updateUser(id, data) {
  return request.put(`/system/user/${id}`, data)
}

export function updateUserStatus(id, status) {
  return request.put(`/system/user/${id}/status`, { status })
}

export function resetUserPassword(id, password) {
  return request.put(`/system/user/${id}/password`, { password })
}

export function getUserRoles(id) {
  return request.get(`/system/user/${id}/roles`)
}

export function assignUserRoles(id, roleIds, previousRoleIds) {
  return request.put(`/system/user/${id}/roles`, { roleIds, previousRoleIds })
}

export function deleteUser(id) {
  return request.delete(`/system/user/${id}`)
}
