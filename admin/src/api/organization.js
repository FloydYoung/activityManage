import request from '@/utils/request'

const base = '/organization'

export const getOrganizationTree = () => request.get(base + '/tree')
export const getOrganization = id => request.get(base + '/' + id)
export const addOrganization = data => request.post(base, data)
export const updateOrganization = (id, data) => request.put(base + '/' + id, data)
export const setOrganizationStatus = (id, status) => request.put(base + '/' + id + '/status', { status })
export const deleteOrganization = id => request.delete(base + '/' + id)
