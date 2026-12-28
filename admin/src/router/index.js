import { customPages } from '@/permissions/custom'
import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { canAccessRoleTarget, moneyPages, moneyLink } from '@/permissions/roleAccess'

const ADMIN = 'ADMIN'
const OWNER = 'ACTIVITY_OWNER'
const STUDENT = 'STUDENT'
const ALL = [ADMIN, OWNER, STUDENT]

/**
 * 路由角色声明：
 * - meta.roles 仅用于前端路由守卫，阻止无权限角色直接输入 URL 打开页面；
 * - 不改变任何后端 API 权限，接口仍按 JWT/角色/数据归属在后端校验；
 * - meta.module / meta.nav 仅用于顶部导航选中状态，不影响路由匹配。
 */
const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/password',
    name: 'Password',
    component: () => import('@/views/password/index.vue'),
    meta: { title: '修改密码' }
  },
  {
    path: '/403',
    name: 'Forbidden',
    component: () => import('@/views/error/403.vue'),
    meta: { title: '无权访问' }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      ...customPages.filter(p=>p.path.startsWith('/custom/')).map(p=>({
        path:p.path.slice(1),name:'custom-'+(p.feature||'access'),
        component:p.feature?()=>import('@/views/custom/Business.vue'):()=>import('@/views/custom/Home.vue'),
        meta:{...p,nav:p.path}
      })),
      ...moneyPages.map(p => ({
        path:p.path.slice(1), name:p.path.slice(1),
        component:p.tab ? () => import('@/views/fund/Expenses.vue') : () => import('@/views/fund/index.vue'),
        meta:{...p,roles:[ADMIN,OWNER],module:'funds',nav:p.path}
      })),
      {
        path: 'workspace',
        name: 'OrganizationWorkspace',
        component: () => import('@/views/system/organization/workspace.vue'),
        meta: { title: '我的组织', module: 'workspace' }
      },
      {
        path: 'exceptions', name:'BusinessExceptions',
        component:()=>import('@/views/system/exception/index.vue'),
        meta:{title:'业务异常',roles:[ADMIN,OWNER],module:'workbench',nav:'/exceptions'}
      },
      {
        path: 'todo',
        name: 'MyTodo',
        component: () => import('@/views/system/todo/index.vue'),
        meta: { title: '我的待办', roles:[ADMIN,OWNER], module:'workbench', nav:'/todo' }
      },
      {
        path:'quality',name:'ActivityQuality',component:()=>import('@/views/activity/Quality.vue'),
        meta:{title:'活动质量分析',roles:[ADMIN,OWNER],module:'activity',nav:'/quality'}
      },
      {
        path:'amendments',name:'Amendments',component:()=>import('@/views/activity/Amendments.vue'),
        meta:{title:'活动变更',roles:[ADMIN,OWNER],module:'activity',nav:'/amendments'}
      },
      {
        path: 'special-grants', name: 'SpecialGrants',
        component: () => import('@/views/activity/SpecialGrants.vue'),
        meta: { title: '专项授权', roles: [ADMIN], module: 'workbench', nav: '/special-grants' }
      },
      {
        path: 'organization-statistics', name: 'OrganizationStatistics',
        component: () => import('@/views/dashboard/Workspace.vue'),
        meta: { title: '活动统计', roles: [ADMIN], module: 'workbench', nav: '/organization-statistics' }
      },
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/Workspace.vue'),
        meta: { title: '工作台', roles: ALL, module: 'workbench', nav: '/dashboard' }
      },
      {
        path: 'notice',
        name: 'Notice',
        component: () => import('@/views/notice/index.vue'),
        meta: { title: '我的通知', roles: ALL, module: 'notice', nav: '/notice' }
      },
      {
        path: 'announcement',
        name: 'Announcement',
        component: () => import('@/views/announcement/index.vue'),
        meta: { title: '公告管理', roles: [ADMIN], module: 'notice', nav: '/announcement' }
      },
      {
        path: 'system/major',
        name: 'Major',
        component: () => import('@/views/system/major/index.vue'),
        meta: { title: '专业管理', roles: [ADMIN], module: 'students', nav: '/system/major' }
      },
      {
        path: 'system/grade',
        name: 'Grade',
        component: () => import('@/views/system/grade/index.vue'),
        meta: { title: '年级管理', roles: [ADMIN], module: 'students', nav: '/system/grade' }
      },
      {
        path: 'system/class',
        name: 'Class',
        component: () => import('@/views/system/class/index.vue'),
        meta: { title: '班级管理', roles: [ADMIN], module: 'students', nav: '/system/class' }
      },
      {
        path: 'system/student',
        name: 'Student',
        component: () => import('@/views/system/student/index.vue'),
        meta: { title: '学生综合管理', roles: [ADMIN], module: 'students', nav: '/system/student' }
      },
      {
        path: 'system/student/import',
        name: 'StudentImport',
        component: () => import('@/views/system/student/import/index.vue'),
        meta: { title: '学生批量导入', roles: [ADMIN], module: 'students', nav: '/system/student' }
      },
      {
        path: 'system/student/:id',
        name: 'StudentDetail',
        component: () => import('@/views/system/student/detail.vue'),
        meta: { title: '学生账号与学籍', roles: [ADMIN], module: 'students', nav: '/system/student' }
      },
      {
        path: 'system/organization',
        name: 'Organization',
        component: () => import('@/views/system/organization/index.vue'),
        meta: { title: '组织架构', roles: [ADMIN], module: 'system', nav: '/system/organization' }
      },
      {
        path: 'system/user',
        name: 'User',
        component: () => import('@/views/system/user/index.vue'),
        meta: { title: '系统用户', roles: [ADMIN], module: 'system', nav: '/system/user' }
      },
      {
        path:'expenses', name:'Expenses',component:()=>import('@/views/fund/Expenses.vue'),
        meta:{title:'采购与报销',roles:[ADMIN,OWNER],module:'funds',nav:'/expenses'}
      },
      {
        path: 'funds',
        name: 'Funds',
        component: () => import('@/views/fund/index.vue'),
        meta: { title: '活动经费', roles: [ADMIN,OWNER], module:'funds', nav:'/funds' }
      },
      {
        path: 'venues',
        name: 'Venues',
        component: () => import('@/views/venue/index.vue'),
        meta: { title: '场地管理', roles: [ADMIN,OWNER], module: 'resources', nav: '/venues' }
      },
      {
        path: 'execution', name: 'Execution',
        component: () => import('@/views/activity/Execution.vue'),
        meta: { title:'活动总结与成果验收',roles:[ADMIN,OWNER],module:'activity',nav:'/execution' }
      },
      {
        path: 'applications',
        name: 'ActivityApplications',
        component: () => import('@/views/activity/applications.vue'),
        meta: { title: '活动立项', roles: [ADMIN, OWNER], module: 'activity', nav: '/applications' }
      },
      {
        path: 'activity',
        name: 'Activity',
        component: () => import('@/views/activity/index.vue'),
        meta: { title: '活动列表', roles: ALL, module: 'activity', nav: '/activity' }
      },
      {
        path: 'activity/create',
        name: 'ActivityCreate',
        component: () => import('@/views/activity/form.vue'),
        meta: { title: '活动创建', roles: [ADMIN, OWNER], module: 'activity', nav: '/activity' }
      },
      {
        path: 'activity/edit/:id',
        name: 'ActivityEdit',
        component: () => import('@/views/activity/form.vue'),
        meta: { title: '活动编辑', roles: [ADMIN, OWNER], module: 'activity', nav: '/activity' }
      },
      {
        path: 'activity/conditions/:id',
        name: 'ActivityConditions',
        component: () => import('@/views/activity/conditions.vue'),
        meta: { title: '活动条件配置', roles: [ADMIN, OWNER], module: 'activity', nav: '/activity' }
      },
      {
        path: 'activity/lifecycle/:id',
        name: 'ActivityLifecycle',
        component: () => import('@/views/activity/lifecycle.vue'),
        meta: { title:'全生命周期档案', roles:[ADMIN,OWNER], module:'activity', nav:'/activity' }
      },
      {
        path: 'activity/attendance/:id',
        name: 'ActivityAttendance',
        component: () => import('@/views/activity/AttendanceBoard.vue'),
        meta: { title: '签到管理', roles: ALL, module: 'activity', nav: '/activity' }
      },
      {
        path: 'activity/detail/:id',
        name: 'ActivityDetail',
        component: () => import('@/views/activity/detail.vue'),
        meta: { title: '活动详情', roles: ALL, module: 'activity', nav: '/activity' }
      },
      {
        path: 'student/activity',
        name: 'MyActivity',
        component: () => import('@/views/student/activity.vue'),
        meta: { title: '我的活动', roles: [STUDENT], module: 'activity', nav: '/student/activity' }
      },
      {
        path: 'student/schedule',
        name: 'MySchedule',
        component: () => import('@/views/student/schedule.vue'),
        meta: { title: '我的课表', roles: [STUDENT], module: 'activity', nav: '/student/schedule' }
      },
      {
        path: 'student/tag',
        name: 'MyTag',
        component: () => import('@/views/student/tag.vue'),
        meta: { title: '我的标签', roles: [STUDENT], module: 'mine', nav: '/student/tag' }
      },
      {
        path: 'student/profile',
        name: 'MyProfile',
        component: () => import('@/views/student/profile.vue'),
        meta: { title: '我的画像', roles: [STUDENT], module: 'mine', nav: '/student/profile' }
      },
      {
        path: 'student/recommend',
        name: 'MyRecommend',
        component: () => import('@/views/student/recommend.vue'),
        meta: { title: '推荐活动', roles: [STUDENT], module: 'activity', nav: '/student/recommend' }
      },
      {
        path: 'system/activity-type',
        name: 'ActivityType',
        component: () => import('@/views/activity/type/index.vue'),
        meta: { title: '活动类型', roles: [ADMIN], module: 'activity', nav: '/system/activity-type' }
      },
      { path: 'platform/roles', component: () => import('@/views/system/Platform.vue'), meta: { title: '系统角色管理', roles: [ADMIN], module: 'platform', nav: '/platform/roles' } },
      { path: 'platform/org-roles', component: () => import('@/views/system/Platform.vue'), meta: { title: '组织角色管理', roles: [ADMIN], module: 'platform', nav: '/platform/org-roles' } },
      { path:'platform/members', redirect:'/platform/grants' },
      { path: 'platform/assign', component: () => import('@/views/system/user/GlobalAssignment.vue'), meta: { title: '用户角色分配', roles: [ADMIN], module: 'platform', nav: '/platform/assign' } },
      { path: 'platform/grants', component: () => import('@/views/system/OrganizationGrants.vue'), meta: { title: '组织角色授权', roles: [ADMIN], module: 'platform', nav: '/platform/grants' } },
      { path: 'platform/alerts', component: () => import('@/views/system/exception/index.vue'), meta: { title: '异常提醒设置', roles: [ADMIN], module: 'platform', nav: '/platform/alerts' } },
      { path: 'platform/project', component: () => import('@/views/system/Platform.vue'), meta: { title: '立项审批规则', roles: [ADMIN], module: 'platform', nav: '/platform/project' } },
      { path: 'platform/audit', component: () => import('@/views/system/Platform.vue'), meta: { title: '活动审核规则', roles: [ADMIN], module: 'platform', nav: '/platform/audit' } },
      { path: 'platform/finance', component: () => import('@/views/system/Platform.vue'), meta: { title: '财务审批规则', roles: [ADMIN], module: 'platform', nav: '/platform/finance' } },
      { path: 'platform/venue', component: () => import('@/views/venue/index.vue'), meta: { title: '场地规则', roles: [ADMIN], module: 'platform', nav: '/platform/venue' } },
      { path: 'platform/acceptance', component: () => import('@/views/activity/Execution.vue'), meta: { title: '验收规则', roles: [ADMIN], module: 'platform', nav: '/platform/acceptance' } },
      { path: 'platform/integrity', component: () => import('@/views/system/student/index.vue'), meta: { title: '数据完整性检查', roles: [ADMIN], module: 'platform', nav: '/platform/integrity' } },
      { path: 'platform/history', component: () => import('@/views/system/Platform.vue'), meta: { title: '操作审计', roles: [ADMIN], module: 'platform', nav: '/platform/history' } },
      { path: 'system/health', name: 'SystemHealth', component: () => import('@/views/system/health/index.vue'), meta: { title: '配置健康检查', roles: [ADMIN], module: 'system', nav: '/system/health' } },
      {
        path: 'system/tag',
        name: 'Tag',
        component: () => import('@/views/system/tag/index.vue'),
        meta: { title: '标签管理', roles: [ADMIN], module: 'system', nav: '/system/tag' }
      },
      {
        path: 'ai/planner',
        name: 'AiPlanner',
        component: () => import('@/views/ai/planner.vue'),
        meta: { title: 'AI 活动策划', roles: [ADMIN, OWNER], module: 'activity', nav: '/ai/planner' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/404.vue'),
    meta: { title: '404' }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const userStore = useUserStore()
  const token = localStorage.getItem('token')

  // 已登录访问 /login 跳首页
  if (to.path === '/login') {
    if (token) {
      return { path: '/' }
    }
    return true
  }

  // 未登录访问管理页跳登录页
  if (!token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  // 刷新后恢复用户信息（角色/姓名），保持登录态
  if (!userStore.userInfo) {
    try {
      await userStore.fetchInfo()
    } catch (e) {
      if (!userStore.switching) {
        userStore.reset()
        return { path: '/login', query: { redirect: to.fullPath } }
      }
      return false
    }
  }

  // 首次登录/管理员重置后必须修改密码；改密完成后不再停留在改密页
  if (userStore.userInfo?.mustChangePassword && to.path !== '/password') {
    return { path: '/password' }
  }
  // 已登录用户可主动进入修改密码页（顶部用户菜单入口）；
  // 强制改密仍由上面的 mustChangePassword 分支兜底。

  // 前端路由角色守卫：无权限时进入 403，不渲染目标页面。
  // 这是展示层防线，后端接口权限与数据归属校验保持不变。
  if (!userStore.userInfo) return false
  if (to.meta.module && userStore.roles.includes(STUDENT)) return { path: '/403' }
  if (to.path === '/dashboard' && !userStore.userInfo.workspace) return { path: '/workspace' }
  if (['Funds','Expenses'].includes(to.name) && userStore.userInfo.workspace !== 'SYSTEM') {
    const path = moneyLink(userStore, to.meta.nav)
    return path ? {path, query:to.query, replace:true} : '/403'
  }
  const requiredRoles = to.meta?.roles
  if (to.meta.module && to.name !== 'OrganizationWorkspace') {
    const allowed = canAccessRoleTarget({ path: to.path, nav: to.meta?.nav, roles: requiredRoles, name: to.name }, userStore)
    if (!allowed) {
      return { path: '/403', query: { from: to.fullPath } }
    }
  }

  return true
})

export default router
