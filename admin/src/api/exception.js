import request from '@/utils/request'

const base='/exceptions'
export const list=params=>request.get(base,{params})
export const detail=id=>request.get(base+'/'+id)
export const handle=(id,data)=>request.put(base+'/'+id,data)
export const config=()=>request.get(base+'/config')
export const save=data=>request.put(base+'/config',data)
export const scan=code=>request.post(base+'/scan',null,{params:{code},timeout:120000})
