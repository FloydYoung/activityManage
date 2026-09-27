import request from '@/utils/request'

export function pageStudent(params) {
  return request.get('/system/student/page', { params })
}

export function addStudent(data) {
  return request.post('/system/student', data)
}

export function updateStudent(id, data) {
  return request.put(`/system/student/${id}`, data)
}

export function deleteStudent(id) {
  return request.delete(`/system/student/${id}`)
}
