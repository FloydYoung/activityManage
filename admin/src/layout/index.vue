<template>
  <el-container class="layout">
    <el-aside width="220px" class="aside">
      <div class="logo">信工活动管理系统</div>
      <el-menu
        :default-active="activeMenu"
        router
        background-color="#001529"
        text-color="#bfcbd9"
        active-text-color="#409EFF"
      >
        <template v-for="item in visibleMenus" :key="item.path">
          <el-sub-menu v-if="item.children" :index="item.path">
            <template #title>
              <el-icon><component :is="item.icon" /></el-icon>
              <span>{{ item.title }}</span>
            </template>
            <el-menu-item v-for="child in item.children" :key="child.path" :index="child.path">
              {{ child.title }}
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="item.path">
            <el-icon><component :is="item.icon" /></el-icon>
            <span>{{ item.title }}</span>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item v-for="(item, idx) in breadcrumbs" :key="idx">{{ item }}</el-breadcrumb-item>
        </el-breadcrumb>
        <el-dropdown @command="handleCommand">
          <span class="user-info">
            <el-icon><User /></el-icon>
            {{ userStore.realName || userStore.userInfo?.username }}
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>
      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

// 菜单配置：roles 为空表示所有已登录角色可见；前端仅做展示，真正鉴权在后端
const menus = [
  { path: '/dashboard', title: '首页', icon: 'HomeFilled', roles: ['ADMIN', 'ACTIVITY_OWNER', 'STUDENT'] },
  {
    path: '/system',
    title: '组织架构',
    icon: 'OfficeBuilding',
    roles: ['ADMIN'],
    children: [
      { path: '/system/major', title: '专业管理' },
      { path: '/system/grade', title: '年级管理' },
      { path: '/system/class', title: '班级管理' },
      { path: '/system/student', title: '学生管理' }
    ]
  },
  {
    path: '/activity',
    title: '活动管理',
    icon: 'Calendar',
    roles: ['ADMIN', 'ACTIVITY_OWNER', 'STUDENT'],
    children: [
      { path: '/activity', title: '活动列表' },
      { path: '/student/recommend', title: '推荐活动', roles: ['STUDENT'] },
      { path: '/student/activity', title: '我的活动', roles: ['STUDENT'] },
      { path: '/student/schedule', title: '我的课表', roles: ['STUDENT'] },
      { path: '/system/activity-type', title: '活动类型' }
    ]
  },
  {
    path: '/my',
    title: '我的',
    icon: 'Star',
    roles: ['STUDENT'],
    children: [
      { path: '/student/tag', title: '我的标签' },
      { path: '/student/profile', title: '我的画像' }
    ]
  },
  { path: '/system/user', title: '系统用户', icon: 'User', roles: ['ADMIN'] }
]

function hasRole(item, roles) {
  if (!item.roles) return true
  return roles.some((r) => item.roles.includes(r))
}

const visibleMenus = computed(() => {
  const roles = userStore.roles
  return menus
    .filter((m) => hasRole(m, roles))
    .map((m) => (m.children ? { ...m, children: m.children.filter((c) => hasRole(c, roles)) } : m))
})

const activeMenu = computed(() => route.path)

const breadcrumbs = computed(() =>
  route.matched.filter((r) => r.meta && r.meta.title).map((r) => r.meta.title)
)

async function handleCommand(command) {
  if (command === 'logout') {
    await userStore.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}
</script>

<style scoped>
.layout {
  height: 100vh;
}
.aside {
  background-color: #001529;
  overflow-x: hidden;
}
.logo {
  height: 60px;
  line-height: 60px;
  text-align: center;
  color: #fff;
  font-size: 16px;
  font-weight: 600;
}
.aside :deep(.el-menu) {
  border-right: none;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e6e6e6;
  background: #fff;
}
.user-info {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  font-size: 14px;
  color: #333;
}
.main {
  background: #f0f2f5;
}
</style>
