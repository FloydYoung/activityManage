import request from '@/utils/request'

export const listTodos = params => request.get('/todo/list', { params })
export const todoStatistics = params => request.get('/todo/statistics', { params })
