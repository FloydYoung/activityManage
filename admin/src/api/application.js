import request from '@/utils/request'

const base = '/activity-application'
export const configureScope = (id, revision, body) => request.put(base + '/' + id + '/participation', body, { params: { revision } })
export const participationOptions = host => request.get(base + '/participation-options', { params: { host } })
export const list = params => request.get(base, { params })
export const routes = (id, revision) => request.get(base + '/' + id + '/routes', { params: { revision } })
export const detail = id => request.get(base + '/' + id)
export const owners = (host, ids, keyword) => request.get(base + '/owners', {
  params: { host, others: ids.join(',') || undefined, keyword }
})
export const save = (id, revision, form) => id
  ? request.put(base + '/' + id, form, { params: { revision } })
  : request.post(base, form)
export const action = (id, revision, op) => request.post(base + '/' + id + '/' + op, null, { params: { revision } })
export const remove = (id, revision, file) => request.delete(base + '/' + id + '/files/' + file, { params: { revision } })
export const download = (id, file) => request.get(base + '/' + id + '/files/' + file, { responseType: 'blob' })
export function upload(id, revision, category, file) {
  const data = new FormData()
  data.append('category', category)
  data.append('file', file)
  return request.post(base + '/' + id + '/files', data, { params: { revision } })
}
