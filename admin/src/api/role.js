import request from '@/utils/request'

export function listRoles() {
  return request.get('/system/role/list')
}

export const roleCatalog = organization => request.get('/system/role/catalog', {params:{organization}})
export const roleHistory = user => request.get('/system/role/history/'+user)
