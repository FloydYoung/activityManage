import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录' }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页' }
      },
      {
        path: 'system/major',
        name: 'Major',
        component: () => import('@/views/system/major/index.vue'),
        meta: { title: '专业管理' }
      },
      {
        path: 'system/grade',
        name: 'Grade',
        component: () => import('@/views/system/grade/index.vue'),
        meta: { title: '年级管理' }
      },
      {
        path: 'system/class',
        name: 'Class',
        component: () => import('@/views/system/class/index.vue'),
        meta: { title: '班级管理' }
      },
      {
        path: 'system/student',
        name: 'Student',
        component: () => import('@/views/system/student/index.vue'),
        meta: { title: '学生管理' }
      },
      {
        path: 'system/user',
        name: 'User',
        component: () => import('@/views/system/user/index.vue'),
        meta: { title: '系统用户' }
      },
      {
        path: 'activity',
        name: 'Activity',
        component: () => import('@/views/activity/index.vue'),
        meta: { title: '活动列表' }
      },
      {
        path: 'activity/create',
        name: 'ActivityCreate',
        component: () => import('@/views/activity/form.vue'),
        meta: { title: '活动创建' }
      },
      {
        path: 'activity/edit/:id',
        name: 'ActivityEdit',
        component: () => import('@/views/activity/form.vue'),
        meta: { title: '活动编辑' }
      },
      {
        path: 'activity/conditions/:id',
        name: 'ActivityConditions',
        component: () => import('@/views/activity/conditions.vue'),
        meta: { title: '活动条件配置' }
      },
      {
        path: 'activity/detail/:id',
        name: 'ActivityDetail',
        component: () => import('@/views/activity/detail.vue'),
        meta: { title: '活动详情' }
      },
      {
        path: 'student/activity',
        name: 'MyActivity',
        component: () => import('@/views/student/activity.vue'),
        meta: { title: '我的活动' }
      },
      {
        path: 'student/schedule',
        name: 'MySchedule',
        component: () => import('@/views/student/schedule.vue'),
        meta: { title: '我的课表' }
      },
      {
        path: 'student/tag',
        name: 'MyTag',
        component: () => import('@/views/student/tag.vue'),
        meta: { title: '我的标签' }
      },
      {
        path: 'student/profile',
        name: 'MyProfile',
        component: () => import('@/views/student/profile.vue'),
        meta: { title: '我的画像' }
      },
      {
        path: 'student/recommend',
        name: 'MyRecommend',
        component: () => import('@/views/student/recommend.vue'),
        meta: { title: '推荐活动' }
      },
      {
        path: 'system/activity-type',
        name: 'ActivityType',
        component: () => import('@/views/activity/type/index.vue'),
        meta: { title: '活动类型' }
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
      return false
    }
  }
  return true
})

export default router
