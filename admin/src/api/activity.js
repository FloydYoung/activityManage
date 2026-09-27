import request from '@/utils/request'

// ==================== 活动类型 ====================

export function pageActivityTypes(params) {
  return request.get('/activity/type/page', { params })
}

export function getActivityType(id) {
  return request.get(`/activity/type/${id}`)
}

export function addActivityType(data) {
  return request.post('/activity/type', data)
}

export function updateActivityType(id, data) {
  return request.put(`/activity/type/${id}`, data)
}

export function deleteActivityType(id) {
  return request.delete(`/activity/type/${id}`)
}

// ==================== 活动 ====================

export function pageActivities(params) {
  return request.get('/activity/page', { params })
}

export function getActivityDetail(id) {
  return request.get(`/activity/${id}`)
}

export function createActivity(data) {
  return request.post('/activity', data)
}

export function updateActivity(id, data) {
  return request.put(`/activity/${id}`, data)
}

// ==================== 活动条件 ====================

// 条件配置页所需的专业/年级/班级/技能字典
// （组织管理字典接口 /system/** 仅 ADMIN 可用，负责人直接调用会 403）
export function getConditionOptions() {
  return request.get('/activity/condition/options')
}

export function saveActivityConditions(id, data) {
  return request.put(`/activity/${id}/conditions`, data)
}

// ==================== 活动流程 ====================

export function deleteActivity(id) {
  return request.delete(`/activity/${id}`)
}

export function submitActivity(id) {
  return request.post(`/activity/${id}/submit`)
}

export function auditActivity(id, data) {
  return request.post(`/activity/${id}/audit`, data)
}

export function cancelActivity(id, data) {
  return request.post(`/activity/${id}/cancel`, data)
}

// ==================== 标签（技能/兴趣） ====================

export function listTags(tagType) {
  return request.get('/activity/tag/list', { params: tagType ? { tagType } : {} })
}
