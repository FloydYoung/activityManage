import request from '@/utils/request'
export const inspectHealth = params => request.get('/system/health', { params })
