import request from '@/utils/request'
const base = '/funds'
export const ledger = () => request.get(base)
export const detail = id => request.get(base+'/'+id)
export const sources = () => request.get(base+'/sources')
export const rules = () => request.get(base+'/rules')
export const saveRule = rule => request.post(base+'/rules',rule)
export const decide = (id,data) => request.post(base+'/'+id+'/decision',data)
export const pay = (id,data) => request.post(base+'/'+id+'/payments',data)
export const download = (id,file) => request.get(base+'/'+id+'/files/'+file,{responseType:'blob'})
export function submit(form,file) {
  const body = new FormData()
  body.append('data',new Blob([JSON.stringify(form)],{type:'application/json'}))
  if(file) body.append('file',file)
  return request.post(base,body)
}
