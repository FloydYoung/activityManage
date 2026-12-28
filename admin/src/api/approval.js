import request from '@/utils/request'

const base = '/activity-approval'
export const rules = () => request.get(base + '/rules')
export const saveRule = rule => request.post(base + '/rules', rule)
export const inbox = params => request.get(base + '/inbox', { params })
export const decide = (id, decision) => request.post(base + '/' + id + '/decision', decision)
