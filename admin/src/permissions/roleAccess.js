import {isCustomWorkspace, customAllowed, customMenus} from './custom.js'
export const centers = {
  CUSTOM_GLOBAL:'自定义系统角色', CUSTOM_ORGANIZATION:'自定义组织角色',
  SYSTEM: '平台管理中心', SCHOOL: '校级活动管理中心', COLLEGE: '学院管理中心',
  DEPARTMENT: '系级管理中心', FUNCTIONAL_DEPARTMENT: '职能部门活动管理中心',
  OWNER: '活动负责人中心', FINANCE: '财务管理中心'
}

const common = ['/dashboard', '/todo', '/exceptions', '/notice']
const activity = ['/quality','/amendments','/activity', '/applications', '/execution', '/venues']
const approve = 'FINANCE_APPROVER', manage = 'FINANCE_MANAGER'
export const moneyPages = [
  ['owner/funds','我的预算审批进度','OWNER'],
  ['owner/purchase','采购申请','OWNER','PURCHASE'],
  ['owner/invoice','发票上传','OWNER','INVOICE'],
  ['owner/claim','待提交报销','OWNER','CLAIM'],
  ['finance/review','经费审批',approve],
  ['finance/adjust','预算调整审批',approve],
  ['finance/disburse','经费拨付',manage],
  ['finance/purchase','采购审批',approve,'PURCHASE'],
  ['finance/invoice','发票管理',manage,'INVOICE'],
  ['finance/claim','报销审批',approve,'CLAIM'],
  ['finance/pay','财务核销',manage,'CLAIM'],
  ['finance/ledger','财务台账',manage],
  ['finance/close','财务结算',manage,'CLOSE']
].map(([url,title,grant,tab])=>({path:'/'+url,title,grant,tab}))

export function moneyMenus(store) {
  const id = store.userInfo?.workspace
  return moneyPages.filter(p => id === 'OWNER' ? p.grant === 'OWNER' :
    id === 'FINANCE' && store.organizationContext?.currentRoles?.includes(p.grant))
}

// 通知、异常和历史待办仍使用原有链接，由守卫转到当前身份的业务页。
export function moneyLink(store, path) {
  const menus = moneyMenus(store)
  if (path === '/funds' && menus.some(p=>p.path==='/finance/ledger')) return '/finance/ledger'
  return menus.find(p => Boolean(p.tab) === (path === '/expenses'))?.path
}
const scoped = [...activity, '/special-grants', '/organization-statistics']
const platform = [
  ['首页','平台首页','HomeFilled',[['/dashboard','运行概览']]],
  ['组织','组织架构','School',[['/system/organization','组织架构'],['/system/major','专业归属'],['/system/grade','年级'],['/system/class','班级']]],
  ['账号','账号管理','User',[['/system/user','用户账号'],['/system/student','学生账号']]],
  ['权限','角色与权限','Key',[['/platform/roles','系统角色管理'],['/platform/org-roles','组织角色管理'],['/platform/assign','用户角色分配'],['/platform/grants','组织角色授权'],['/special-grants','专项授权']]],
  ['配置','系统配置','Setting',[['/system/activity-type','活动类型'],['/system/tag','标签管理'],['/platform/alerts','异常提醒设置'],['/announcement','通知公告']]],
  ['规则','业务规则','Tickets',[['/platform/project','立项审批规则'],['/platform/audit','活动审核规则'],['/platform/finance','财务审批规则'],['/platform/venue','场地规则'],['/platform/acceptance','验收规则']]],
  ['数据','数据管理','DataAnalysis',[['/system/health','配置健康检查'],['/platform/integrity','数据完整性检查']]],
  ['审计','操作审计','Document',[['/platform/history','组织授权历史']]]
].map(([key,title,icon,items])=>({key,title,icon,children:items.map(([path,title])=>({path,title}))}))

const pages = {
  SYSTEM: platform.flatMap(m=>m.children.map(c=>c.path)),
  SCHOOL: scoped, COLLEGE: scoped, DEPARTMENT: scoped, FUNCTIONAL_DEPARTMENT: [...activity, "/special-grants"],
  OWNER: [...activity, '/ai/planner'],
  FINANCE: ['/quality']
}

// nav 仅用于同一业务的详情、编辑子路由，不能用父菜单模块代替页面授权。
export function canAccessRoleTarget(target, store) {
  const id = store.userInfo?.workspace
  if(isCustomWorkspace(store))return !store.roles.includes('STUDENT') && store.userInfo.workspaces?.includes(id) && customAllowed(store,target.path)
  if (!Object.hasOwn(pages,id) || store.roles.includes('STUDENT') || !store.userInfo?.workspaces?.includes(id)) return false
  const ctx = store.organizationContext
  if (id === 'SYSTEM' && !store.roles.includes('ADMIN')) return false
  if (id === 'OWNER' && !store.roles.includes('ACTIVITY_OWNER')) return false
  if (!['SYSTEM','OWNER'].includes(id)) {
    if (!ctx?.currentOrganizationId) return false
    if (id === 'FINANCE' ? !moneyMenus(store).length : !ctx.currentRoles?.includes('ADMIN')) return false
  }
  // 例外审批只展示快照明确授权的当前节点，后台再次校验。
  if (id === 'SYSTEM') return pages.SYSTEM.includes(target.nav || target.path) ||
    ['/notice','/applications','/amendments','/todo'].includes(target.path)
  if (target.name === 'ActivityLifecycle') return true
  const path = target.nav || target.path
  return moneyMenus(store).some(p=>p.path===path) || common.includes(path) || pages[id].includes(path)
}

function ownerMenus(store) {
  const groups = [
    ['home','工作台',[['/dashboard','我的首页'],['/todo','我的待办'],['/notice','消息通知'],['/exceptions','业务异常']]],
    ['project','活动立项',[['/applications','我的立项申请'],...(store.organizationContext?.currentRoles?.includes('ACTIVITY_OWNER') ? [['/applications?view=create','新建立项申请']] : []),['/ai/planner','AI 活动策划']]],
    ['activity','我的活动',[['/activity','活动管理'],['/activity?view=publish','待确认发布'],['/amendments','活动变更与通知'],['/venues','场地预约']]],
    ['prepare','活动筹备',[['/activity?view=prepare','筹备中的活动与清单'],['/owner/purchase','采购申请']]],
    ['live','活动开展',[['/activity?view=registration','报名管理'],['/activity?view=attendance','签到管理'],['/execution?view=live','活动执行记录']]],
    ['summary','总结与成果',[['/execution?view=mine','待提交总结'],['/execution','总结与成果材料'],['/execution?view=progress','验收进度与补充'],['/activity?view=feedback','AI 活动反馈分析'],['/quality','活动质量分析']]],
    ['funds','经费与报销',[...moneyMenus(store).filter(p=>p.tab!=='PURCHASE').map(p=>[p.path,p.title]),['/owner/claim?view=records','我的报销记录']]]
  ]
  const icons={home:'HomeFilled',project:'Tickets',activity:'Calendar',prepare:'List',live:'Clock',summary:'Document',funds:'Wallet'}
  return groups.map(([key,title,items])=>({key,title,icon:icons[key],children:items
    .filter(([path])=>canAccessRoleTarget({path:path.split('?')[0]},store))
    .map(([path,title])=>({path,title}))})).filter(m=>m.children.length)
}

export function workspaceMenus(modules, store) {
  const id = store.userInfo?.workspace
  const labels = {
    '/quality': id === 'FINANCE' ? '经费执行分析' : '活动质量分析',
    '/amendments': id === 'OWNER' ? '我的变更与通知' : '活动变更审批',
    '/dashboard': centers[id]?.replace('中心','工作台'),
    '/activity': ({OWNER:'我的活动与报名签到', SCHOOL:'全校活动', COLLEGE:'学院活动', DEPARTMENT:'系级活动'})[id],
    '/applications': id === 'OWNER' ? '我的立项申请' : '立项审批',
    '/system/user': '系统用户与角色授权',
    '/organization-statistics': ({SCHOOL:'全校活动统计',COLLEGE:'学院活动统计',DEPARTMENT:'本系活动统计'})[id],
    '/execution': id === 'OWNER' ? '执行与活动总结' : id === 'DEPARTMENT' ? '执行与成果验收' : id === 'SCHOOL' ? '成果验收与复核' : '活动总结与成果验收',
    '/venues': id === 'OWNER' ? '场地申请' : ['COLLEGE','DEPARTMENT','FUNCTIONAL_DEPARTMENT'].includes(id) ? '场地预约查询' : '场地管理',
    '/funds': id === 'OWNER' ? '经费申请' : '经费台账',
    '/expenses': id === 'OWNER' ? '采购、发票与报销申请' : '采购、发票与报销'
  }
  if (!canAccessRoleTarget({path:'/dashboard'},store)) return []
  if(isCustomWorkspace(store))return customMenus(store)
  if (id === 'SYSTEM') return platform
  if (id === 'OWNER') return ownerMenus(store)
  return modules.map(m => ({
    ...m, title: id === 'FINANCE' && m.key === 'activity' ? '经费分析' :
      id === 'OWNER' && m.key === 'activity' ? '我的活动' :
      id === 'OWNER' && m.key === 'funds' ? '经费与报销申请' : m.title,
    children: m.key === 'funds' && id !== 'SYSTEM' ? moneyMenus(store) : m.children.filter(c => canAccessRoleTarget(c,store))
      .map(c => ({...c, title: labels[c.path] || c.title}))
  })).filter(m => m.children.length)
}
