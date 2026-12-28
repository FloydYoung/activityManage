import request from '@/utils/request'

export function listMajors(params) {
  return request.get('/system/major/list', { params })
}

export function getMajor(id) {
  return request.get(`/system/major/${id}`)
}

export function addMajor(data) {
  return request.post('/system/major', data)
}

export function updateMajor(id, data) {
  return request.put(`/system/major/${id}`, data)
}

export function deleteMajor(id) {
  return request.delete(`/system/major/${id}`)
}
