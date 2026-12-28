import request from '@/utils/request'

export const getLifecycle = id => request.get('/activity/'+id+'/lifecycle')
export async function lifecycleFile(module,id,file){
  const base='/'+module+'/'+id
  if(module==='results'){
    const url=await request.get('/execution/'+id+'/results/'+file)
    return request.get(url.replace(/^\/api/,''),{responseType:'blob'})
  }
  return request.get(base+'/files/'+file,{responseType:'blob'})
}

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

/** 按当前筛选条件导出 Excel（后端返回 xlsx 文件流） */
export function exportActivities(params) {
  return request.get('/activity/export', {
    params,
    responseType: 'blob',
    timeout: 60000
  })
}

export function getActivityDetail(id) {
  return request.get(`/activity/${id}`)
}

// ==================== 活动负责人 ====================

/** 启用的组织及当前用户有权选择的主办组织 */
export function activityOrganizationOptions() {
  return request.get('/activity/organization/options')
}

export function qualifiedOwners(hostOrganizationId, undertakingIds, keyword) {
  return request.get('/activity/organization/owners', {
    params: {
      hostOrganizationId,
      undertakingOrganizationIds: undertakingIds?.length ? undertakingIds.join(',') : undefined,
      keyword: keyword || undefined
    }
  })
}

export function listActivityOwnerCandidates(params) {
  return request.get('/activity/owner/candidates', { params })
}

/** 管理员指派/更换活动负责人 */
export function changeActivityOwner(id, data) {
  return request.put(`/activity/${id}/owner`, data)
}

/** 负责人变更历史 */
export function getActivityOwnerHistory(id) {
  return request.get(`/activity/${id}/owner/history`)
}

export function createActivity(data) {
  return request.post('/activity', data)
}

export function updateActivity(id, data) {
  return request.put(`/activity/${id}`, data)
}

/** 存量活动 AI 兴趣标签补全保存：只更新兴趣标签关联，不改活动其他字段/状态 */
export function updateActivityInterestTags(id, interestTagIds) {
  return request.put(`/activity/${id}/interest-tags`, { interestTagIds })
}

// ==================== 活动海报 ====================

/** 上传海报文件（multipart/form-data）；返回 { fileId, url, ... }，尚未绑定活动 */
export function uploadActivityPoster(formData) {
  return request.post('/activity/poster/upload', formData)
}

/** 绑定或替换活动海报 */
export function attachActivityPoster(id, fileId) {
  return request.put(`/activity/${id}/poster`, { fileId })
}

/** 移除活动海报 */
export function removeActivityPoster(id) {
  return request.delete(`/activity/${id}/poster`)
}

/** 删除尚未绑定活动的海报上传（清理孤儿文件） */
export function deleteUnattachedPoster(fileId) {
  return request.delete(`/activity/poster/${fileId}`)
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

export const publishActivity = id => request.post(`/activity/${id}/publish`)

export function submitActivity(id) {
  return request.post(`/activity/${id}/submit`)
}

export function auditActivity(id, data) {
  return request.post(`/activity/${id}/audit`, data)
}

export function cancelActivity(id, data) {
  return request.post(`/activity/${id}/cancel`, data)
}

/** 活动延期：保存变更前后时间与原因，并处理受影响报名 */
export function postponeActivity(id, data) {
  return request.post(`/activity/${id}/postpone`, data)
}

/** 关键信息变更（地点/时间/报名时间/人数/报名条件） */
export function changeActivityKeyInfo(id, data) {
  return request.post(`/activity/${id}/change`, data)
}

/** 归档已结束或已取消的活动 */
export function archiveActivity(id) {
  return request.post(`/activity/${id}/archive`)
}

/** 活动变更历史（变更类型/字段/前后值/操作人/时间） */
export function getActivityChanges(id) {
  return request.get(`/activity/${id}/changes`)
}

/** 活动统计（ADMIN 全量，负责人仅本人创建） */
export function getActivityStats() {
  return request.get('/activity/stats')
}

// ==================== 标签（技能/兴趣） ====================

export function listTags(tagType) {
  return request.get('/activity/tag/list', { params: tagType ? { tagType } : {} })
}

export const getPreparation = id => request.get(`/activity/${id}/preparation`)
export const changePreparation = (id, command) => request.post(`/activity/${id}/preparation`, command)
