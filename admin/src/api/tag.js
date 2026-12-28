import request from '@/utils/request'

// 标签管理（系统管理，仅 ADMIN）

export function pageTags(params) {
  return request.get('/system/tag/page', { params })
}

export function getTag(id) {
  return request.get(`/system/tag/${id}`)
}

export function addTag(data) {
  return request.post('/system/tag', data)
}

export function updateTag(id, data) {
  return request.put(`/system/tag/${id}`, data)
}

export function deleteTag(id) {
  return request.delete(`/system/tag/${id}`)
}

// 审核学生自定义标签：reviewStatus 1=通过并启用，2=驳回并停用
export function reviewTag(id, reviewStatus) {
  return request.post(`/system/tag/${id}/review`, { reviewStatus })
}

// 标签一级分类

export function listTagCategories(tagType) {
  return request.get('/system/tag/category/list', {
    params: tagType ? { tagType } : {}
  })
}

export function addTagCategory(data) {
  return request.post('/system/tag/category', data)
}

export function updateTagCategory(id, data) {
  return request.put(`/system/tag/category/${id}`, data)
}

export function deleteTagCategory(id) {
  return request.delete(`/system/tag/category/${id}`)
}
