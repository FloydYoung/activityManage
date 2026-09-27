import request from '@/utils/request'

export function listGrades(majorId) {
  return request.get('/system/grade/list', { params: majorId ? { majorId } : {} })
}

export function addGrade(data) {
  return request.post('/system/grade', data)
}

export function updateGrade(id, data) {
  return request.put(`/system/grade/${id}`, data)
}

export function deleteGrade(id) {
  return request.delete(`/system/grade/${id}`)
}
