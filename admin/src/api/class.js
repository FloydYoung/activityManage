import request from '@/utils/request'

export function listClasses(gradeId) {
  return request.get('/system/class/list', { params: gradeId ? { gradeId } : {} })
}

export function addClass(data) {
  return request.post('/system/class', data)
}

export function updateClass(id, data) {
  return request.put(`/system/class/${id}`, data)
}

export function deleteClass(id) {
  return request.delete(`/system/class/${id}`)
}
