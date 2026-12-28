import request from '@/utils/request'

const base='/venue'
export const catalog=()=>request.get(base)
export const save=(kind,value)=>request.post(base+(kind==='room'?'/room':'/dictionary/'+kind),value)
export const remove=(kind,id)=>request.delete(base+'/'+kind+'/'+id)
export const availability=query=>request.post(base+'/availability',query)
export const calendar=params=>request.get(base+'/calendar',{params})
export const block=data=>request.post(base+'/block',data)
export const release=(venue,id)=>request.delete(base+'/block/'+venue+'/'+id)
export const change=(id,data)=>request.put(base+'/booking/'+id,data)
export const history=id=>request.get(base+'/history/'+id)
