const groups = [
  ['home','工作台','HomeFilled',[['/dashboard','我的首页'],['/custom/access','我的权限']]],
  ['activity','活动管理','Calendar',[
    ['/custom/activity','活动查询','activity'],['/custom/application','立项查询','application'],
    ['/custom/amendment','活动变更','amendment'],['/custom/execution','执行记录','execution'],
    ['/custom/lifecycle','生命周期摘要','lifecycle'],['/ai/planner','AI 活动策划','planner']]],
  ['live','参与管理','Tickets',[
    ['/custom/participation','报名与考勤统计','participation'],['/custom/student','学生查询','student'],
    ['/custom/registration','报名名单','registration'],['/custom/attendance','签到管理','attendance'],
    ['/custom/feedback','评价反馈','feedback']]],
  ['venues','场地资源','OfficeBuilding',[['/custom/venue','场地查询','venue']]],
  ['analysis','统计分析','DataAnalysis',[['/custom/alert','业务异常','alert'],['/custom/statistics','活动统计','statistics'],['/quality','活动质量分析','quality']]]
]
export const customGroups=groups.map(([key,title,icon,list])=>({key,title,icon,
  children:list.map(([path,title,feature])=>({path,title,feature,module:key,permission:feature && feature+':view'}))}))
export const customPages=customGroups.flatMap(g=>g.children)
export const labels=Object.fromEntries(customPages.filter(p=>p.permission).map(p=>[p.permission,p.title]))
Object.assign(labels,{
  'home:notice':'本人公告','attendance:sessions':'签到场次历史','student:profile':'学生活动记录','student:export':'班级汇总导出',
  'venue:create':'新增场地','venue:update':'编辑场地','venue:disable':'场地启停','venue:block':'维修及关闭','venue:usage':'使用统计',
  'execution:upload':'上传成果','execution:download':'下载成果','execution:manage':'追加执行记录','application:plan':'实施方案',
  'alert:history':'异常处理历史','statistics:export':'年度统计导出','amendment:receipts':'变更通知统计',
  'home:view':'首页活动概览','statistics:organization':'组织统计','activity:update':'编辑本人活动草稿',
  'activity:export':'导出活动','attendance:export':'导出签到','registration:export':'导出报名','application:history':'审批历史',
  'venue:calendar':'场地日历','venue:booking':'预约记录','attendance:history':'操作历史','feedback:analyze':'AI 评价分析'})
export const ranges={SELF:'仅本人负责的数据',CURRENT_ORGANIZATION:'仅当前组织',ORGANIZATION_AND_DESCENDANTS:'当前组织及下级组织'}
export function isCustomWorkspace(store){
  return ['CUSTOM_GLOBAL','CUSTOM_ORGANIZATION'].includes(store.userInfo?.workspace)
}
export function hasPermission(store,code){
  const u=store.userInfo
  if(!isCustomWorkspace(store)||!u.workspaces?.includes(u.workspace)||store.roles.includes('STUDENT'))return false
  const org=u.workspace==='CUSTOM_GLOBAL'?null:u.organizationContext?.currentOrganizationId
  if(u.workspace==='CUSTOM_ORGANIZATION'&&!org)return false
  const valid=c=>u.customGrants?.some(g=>g.permission===c&&g.organizationId===org&&(!g.endsAt||g.endsAt>Date.now()))
  if(!Object.hasOwn(labels,code)||!valid(code))return false
  if(code.endsWith(':view'))return u.pagePermissions?.includes(code)
  return u.actionPermissions?.includes(code)&&hasPermission(store,code.split(':')[0]+':view')
}
export function customAllowed(store,path){
  const page=customPages.find(p=>p.path===path)
  return !!page&&(!page.permission||hasPermission(store,page.permission))
}
export const customNames=store=>[...new Set(store.userInfo?.customGrants?.map(g=>g.roleName))].join('、')
export function customMenus(store){
  return customGroups.map(g=>({...g,children:g.children.filter(p=>customAllowed(store,p.path))})).filter(g=>g.children.length)
}
