<template>
  <div class="app-shell" :data-center="userStore.userInfo?.workspace">
    <header class="app-header">
      <div class="header-inner">
        <div class="brand" role="button" tabindex="0" @click="goHome" @keyup.enter="goHome">
          <img class="brand-mark" src="/assets/branding/campus-activities.svg" alt="" />
          <span class="brand-text">
            <strong>高校学生活动管理系统</strong>
            <small>{{ custom ? centers[userStore.userInfo.workspace]+" · 有效" : roleLabel }}</small>
          </span>
        </div>

        <nav class="primary-nav" aria-label="主导航">
          <button
            v-for="item in visibleModules"
            :key="item.key"
            type="button"
            class="nav-item"
            :class="{ active: activeModuleKey === item.key }"
            @click="goModule(item)"
          >
            <el-icon><component :is="item.icon" /></el-icon>
            <span>{{ item.title }}</span>
          </button>
        </nav>

        <div class="header-right">
          <el-dropdown v-if="userStore.userInfo?.workspaces?.length" trigger="click" @command="selectWorkspace">
            <el-button type="primary" plain :loading="switching || userStore.switching">
              <span :title="roleLabel" style="max-width:145px;overflow:hidden;text-overflow:ellipsis">{{ roleLabel }}</span> <el-icon><ArrowDown /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-for="id in userStore.userInfo.workspaces" :key="id"
                  :command="id" :disabled="id === userStore.userInfo.workspace">
                  {{ centers[id] }} {{ id === userStore.userInfo.workspace ? '✓' : '' }}
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <WorkOrganization v-if="userStore.organizationContext?.organizations.length" />
          <el-badge v-if="canReadNotices" :value="unreadCount" :hidden="unreadCount === 0" :max="99" class="notice-bell">
            <button type="button" class="icon-button" aria-label="站内通知" @click="router.push('/notice')">
              <el-icon><Bell /></el-icon>
            </button>
          </el-badge>

          <el-dropdown trigger="click" @command="handleCommand">
            <button type="button" class="user-chip">
              <span class="avatar">{{ avatarText }}</span>
              <span class="user-meta">
                <strong>{{ userStore.realName || userStore.userInfo?.username || '用户' }}</strong>
                <small>{{ userStore.workOrganization?.orgName || '管理端' }}</small>
              </span>
              <el-icon class="chevron"><ArrowDown /></el-icon>
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="password">修改密码</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>

      <div v-if="activeModule && activeModule.children.length > 1" class="secondary-nav">
        <div class="secondary-inner">
          <button
            v-for="child in activeModule.children"
            :key="child.path"
            type="button"
            class="subnav-item"
            :class="{ active: isChildActive(child) }"
            @click="router.push(child.path)"
          >
            {{ child.title }}
          </button>
        </div>
      </div>
    </header>

    <main class="app-main" v-loading="switching || userStore.switching" element-loading-text="正在加载工作空间">
      <el-result v-if="!userStore.userInfo && !userStore.switching" icon="warning" title="无法确认当前工作空间">
        <template #extra><el-button type="primary" @click="userStore.fetchInfo()">重新加载</el-button></template>
      </el-result>
      <div class="page-container">
        <div class="context-line" v-if="routeAllowed && route.path !== '/dashboard' && !userStore.switching">
          <el-button link @click="goHome">{{ roleLabel }}</el-button>
          <template v-if="activeModule?.children.some(isChildActive)"> / {{ activeModule.title }}</template>
          / <strong>{{ pageTitle }}</strong>
          <el-button v-if="route.meta.nav && route.meta.nav !== route.path && canAccessRoleTarget({path:route.meta.nav}, userStore)" link type="primary" @click="router.push(route.meta.nav)">返回列表</el-button>
        </div>
        <el-result v-if="userStore.userInfo && !userStore.switching && !routeAllowed" icon="warning" title="当前工作空间无权访问此页面">
          <template #extra><el-button @click="goHome">返回工作台</el-button></template>
        </el-result>
        <CustomHome v-if="custom && route.path==='/dashboard' && routeAllowed && !switching && !userStore.switching" :key="organizationKey" />
        <router-view v-else-if="userStore.userInfo && !switching && !userStore.switching && routeAllowed" :key="organizationKey + (custom ? route.fullPath : '') + (route.meta.module === 'funds' || route.name === 'ActivityAttendance' ? route.fullPath : userStore.userInfo.workspace === 'OWNER' ? route.path + ':' + (route.query.view || '') + ':' + (route.query.id || route.query.applicationId || '') : userStore.userInfo.workspace === 'SYSTEM' ? route.path : '')" />
      </div>
    </main>
  </div>
</template>

<script setup>
import { computed, ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Bell, ArrowDown } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import WorkOrganization from './WorkOrganization.vue'
import { getUnreadCount } from '@/api/notice'
import { invalidateRequests } from '@/utils/request'
import { provide } from 'vue'
import CustomHome from '@/views/custom/Home.vue'
import {isCustomWorkspace,customNames} from '@/permissions/custom'
import { canAccessRoleTarget, centers, workspaceMenus } from '@/permissions/roleAccess'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const organizationKey = computed(() => {
  const ctx = userStore.organizationContext
  return [userStore.userInfo?.userId, userStore.userInfo?.workspace, ctx?.currentOrganizationId, ctx?.dataScope, JSON.stringify(userStore.userInfo?.customGrants||[]), ...(ctx?.currentRoles || [])].join(':')
})

const custom=computed(()=>isCustomWorkspace(userStore))
const canReadNotices = computed(() => !!userStore.userInfo?.workspace && !custom.value)

const modules = [
  {
    key: 'workbench',
    title: '工作台',
    icon: 'HomeFilled',
    children: [{ path: '/dashboard', title: '综合工作台' },
      { path: '/special-grants', title: '专项授权与协同' },
      { path: '/organization-statistics', title: '活动统计' },
      { path: '/todo', title: '我的待办' },
      { path: '/exceptions', title: '业务异常' }]
  },
  {
    key: 'funds', title: '财务管理', icon: 'Wallet',
    children: [{path:'/funds', title:'经费台账'},
      {path:'/expenses',title:'采购与报销'}]
  },
  {
    key: 'resources',
    title: '资源管理',
    icon: 'OfficeBuilding',
    children: [{ path: '/venues', title: '场地管理' }]
  },
  {
    key: 'activity',
    title: '活动管理',
    icon: 'Calendar',
    children: [
      { path: '/execution', title: '活动总结与成果验收' },
      { path: '/applications', title: '活动立项' },
      { path: '/quality', title: '活动质量分析' },
      { path: '/amendments', title: '活动变更' },
      { path: '/activity', title: '活动列表', matchPrefix: true },
      { path: '/system/activity-type', title: '活动类型' },
      { path: '/ai/planner', title: 'AI 活动策划' },
    ]
  },
  {
    key: 'students',
    title: '学生管理',
    icon: 'UserFilled',
    children: [
      { path: '/system/student', title: '学生综合管理', matchPrefix: true },
      { path: '/system/major', title: '专业管理' },
      { path: '/system/grade', title: '年级管理' },
      { path: '/system/class', title: '班级管理' }
    ]
  },
  {
    key: 'notice',
    title: '通知',
    icon: 'Bell',
    children: [
      { path: '/notice', title: '我的通知' },
      { path: '/announcement', title: '公告管理' }
    ]
  },
  {
    key: 'system',
    title: '系统管理',
    icon: 'Setting',
    children: [
      { path: '/system/user', title: '系统用户' },
      { path: '/system/organization', title: '组织架构' },
      { path: '/system/tag', title: '标签管理' }
      ,{ path: '/system/health', title: '配置健康检查' }
    ]
  },
]

const visibleModules = computed(() => workspaceMenus(modules,userStore))
provide('workspaceMenus', visibleModules)
const switching = ref(false)
const routeAllowed = computed(() => (route.name === 'OrganizationWorkspace' && !userStore.roles.includes('STUDENT')) ||
  canAccessRoleTarget({path:route.path,nav:route.meta.nav,name:route.name},userStore))
watch(organizationKey, (key, old) => {
  invalidateRequests()
  if (!userStore.switching && old && userStore.userInfo) ElMessage.warning('工作组织或授权已变化，已重新加载当前权限')
  unreadCount.value = 0
  if (userStore.userInfo) router.replace(userStore.roles.includes('STUDENT') ? '/403' : userStore.userInfo.workspace ? '/dashboard' : '/workspace')
}, { flush: 'sync' })
async function selectWorkspace(id) {
  if (switching.value || userStore.switching) return
  switching.value = true
  try {
    await userStore.switchOrganization(id, true)
    await router.replace('/dashboard')
  } catch {
    if (userStore.userInfo) await router.replace(userStore.userInfo.workspace ? '/dashboard' : '/workspace')
  } finally {
    switching.value = false
  }
}

const activeModule = computed(() => {
  const byMeta = visibleModules.value.find((m) => m.key === route.meta.module)

  const byPath = visibleModules.value.find((m) => m.children.some((c) => isChildActive(c)))
  return byPath || byMeta || visibleModules.value[0] || null
})

const activeModuleKey = computed(() => (activeModule.value ? activeModule.value.key : ''))

function isChildActive(child) {
  if (userStore.userInfo?.workspace === 'OWNER') {
    const path = route.meta.nav || route.path
    const view = route.query.view
    if (view && visibleModules.value.some(m=>m.children.some(c=>c.path===path+'?view='+view)))
      return child.path===path+'?view='+view
  }
  if (route.meta.nav) return route.meta.nav === child.path
  if (route.path === child.path) return true
  return !!child.matchPrefix && route.path.startsWith(child.path + '/')
}

function goHome() {
  router.push('/dashboard')
}

function goModule(module) {
  if (!module.children.length) return
  const current = module.children.find((c) => isChildActive(c))
  router.push(current ? current.path : module.children[0].path)
}

const roleLabel = computed(() => custom.value ? customNames(userStore)||centers[userStore.userInfo.workspace] : centers[userStore.userInfo?.workspace] || '选择工作空间')

const avatarText = computed(() => {
  const name = userStore.realName || userStore.userInfo?.username || '用户'
  return String(name).slice(0, 1)
})

// 未读通知数：进入页面加载，切页刷新，每 60 秒轮询一次（失败静默，不打断业务）
const unreadCount = ref(0)
let unreadTimer = null

async function refreshUnread() {
  if (!canReadNotices.value) return
  try {
    const key = organizationKey.value
    const count = await getUnreadCount()
    if (key === organizationKey.value) unreadCount.value = count || 0
  } catch (e) {
    // 通知接口失败不影响业务页面
  }
}

watch([() => route.path, organizationKey], refreshUnread)

let expiryTimer
watch(organizationKey,()=>{
  clearTimeout(expiryTimer)
  const ends=(userStore.userInfo?.customGrants||[]).map(g=>g.endsAt).filter(t=>t>Date.now())
  if(ends.length)expiryTimer=setTimeout(()=>{
    if(!userStore.token||userStore.switching)return
    invalidateRequests()
    userStore.userInfo=null
    userStore.fetchInfo().catch(()=>{})
  },Math.min(2147483647, Math.max(1500,Math.min(...ends)-Date.now()+150)))
},{immediate:true})
let checking = false
async function refreshContext(event) {
  if (checking || userStore.switching || !userStore.token || document.hidden) return
  checking = true
  try {
    const denied=event?.type==='workspace-denied' && custom.value
    if(denied) invalidateRequests()
    await userStore.fetchInfo()
    if(denied && custom.value && route.path!=='/dashboard') await router.replace('/dashboard')
  } catch {
    if (!userStore.switching) userStore.userInfo = null
  } finally { checking = false }
}
function accountChanged(event) {
  if (event.key === 'workspaceChanged' && userStore.token && !userStore.switching) {
    invalidateRequests()
    userStore.userInfo = null
    userStore.fetchInfo().catch(() => {})
  }
  if (event.key === 'token' && event.newValue !== userStore.token) window.location.reload()
}
const pageTitle = computed(() => {
  const child = activeModule.value?.children.find(isChildActive)
  return child?.path.split('?')[0] === route.path ? child.title : route.meta.title
})
watch(pageTitle, title => { document.title = (title ? title + ' · ' : '') + '高校学生活动管理系统' }, { immediate:true })

onMounted(() => {
  refreshUnread()
  window.addEventListener('workspace-denied', refreshContext)
  window.addEventListener('storage', accountChanged)
  document.addEventListener('visibilitychange', refreshContext)
  unreadTimer = setInterval(() => {
    refreshUnread()
    refreshContext()
  }, 60000)
})

onBeforeUnmount(() => {
  window.removeEventListener('workspace-denied', refreshContext)
  window.removeEventListener('storage', accountChanged)
  document.removeEventListener('visibilitychange', refreshContext)
  clearTimeout(expiryTimer)
  if (unreadTimer) clearInterval(unreadTimer)
})

async function handleCommand(command) {
  if (command === 'password') {
    router.push('/password')
    return
  }
  if (command === 'logout') {
    await userStore.logout()
    ElMessage.success('已退出登录')
    router.push('/login')
  }
}
</script>

<style scoped>
.app-shell { --center-color: #2462ad }
.app-shell[data-center="SYSTEM"] { --center-color: #47567c }
.app-shell[data-center="FINANCE"] { --center-color: #08786f }
.app-shell .brand-text small { color: var(--center-color); font-weight: 600 }
.context-line { display:flex; align-items:center; gap:9px; flex-wrap:wrap; color:#65758b; font-size:13px; margin-bottom:12px; border-left:3px solid var(--center-color); padding-left:10px }
.context-line strong {color:var(--center-color)}
.app-shell {
  min-height: 100vh;
  background: var(--app-bg);
}

.app-header {
  position: sticky;
  top: 0;
  z-index: 30;
  background: rgba(255, 255, 255, 0.96);
  border-bottom: 1px solid var(--app-border);
  backdrop-filter: blur(10px);
}

.header-inner {
  max-width: 1440px;
  height: 64px;
  margin: 0 auto;
  padding: 0 24px;
  display: flex;
  align-items: center;
  gap: 28px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
  cursor: pointer;
  outline: none;
}

.brand-mark {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: block;
  box-shadow: 0 4px 10px rgba(77, 106, 131, 0.14);
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand-text strong {
  color: var(--app-text);
  font-size: 15px;
  font-weight: 650;
  letter-spacing: 0.2px;
}

.brand-text small {
  margin-top: 2px;
  color: var(--app-text-muted);
  font-size: 10px;
  letter-spacing: 0.4px;
}

.primary-nav {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 4px;
  height: 100%;
  overflow-x: auto;
  scrollbar-width: none;
}

.primary-nav::-webkit-scrollbar {
  display: none;
}

.nav-item {
  position: relative;
  height: 100%;
  padding: 0 14px;
  border: 0;
  background: transparent;
  color: var(--app-text-secondary);
  font-size: 14px;
  font-weight: 500;
  white-space: nowrap;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  transition: color 0.16s ease;
}

.nav-item:hover {
  color: var(--brand-700);
}

.nav-item.active {
  color: var(--brand-700);
  font-weight: 600;
}

.nav-item.active::after {
  content: '';
  position: absolute;
  left: 12px;
  right: 12px;
  bottom: 0;
  height: 2px;
  border-radius: 2px;
  background: var(--brand-700);
}

.header-right {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-shrink: 0;
}

.notice-bell {
  display: flex;
  align-items: center;
}

.icon-button {
  width: 36px;
  height: 36px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  color: var(--app-text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease;
}

.icon-button:hover {
  color: var(--brand-700);
  background: var(--brand-50);
}

.user-chip {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 5px 8px 5px 5px;
  border: 1px solid var(--app-border);
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  color: var(--app-text);
}

.user-chip:hover {
  border-color: var(--app-border-strong);
  background: #fbfdfc;
}

.avatar {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: var(--brand-50);
  color: var(--brand-700);
  font-size: 13px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.user-meta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  line-height: 1.25;
  max-width: 130px;
}

.user-meta strong {
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 130px;
}

.user-meta small {
  margin-top: 1px;
  color: var(--app-text-muted);
  font-size: 10px;
  white-space: nowrap;
}

.chevron {
  color: var(--app-text-muted);
  font-size: 12px;
}

.secondary-nav {
  border-top: 1px solid var(--app-border);
  background: #fbfdfc;
}

.secondary-inner {
  max-width: 1440px;
  margin: 0 auto;
  padding: 0 24px;
  height: 46px;
  display: flex;
  align-items: center;
  gap: 6px;
  overflow-x: auto;
  scrollbar-width: none;
}

.secondary-inner::-webkit-scrollbar {
  display: none;
}

.subnav-item {
  border: 0;
  background: transparent;
  color: var(--app-text-secondary);
  font-size: 13px;
  padding: 7px 13px;
  border-radius: 8px;
  white-space: nowrap;
  cursor: pointer;
  transition: background 0.16s ease, color 0.16s ease;
}

.subnav-item:hover {
  color: var(--brand-700);
  background: var(--brand-50);
}

.subnav-item.active {
  color: var(--brand-700);
  background: var(--brand-50);
  font-weight: 600;
}

.app-main {
  padding: 24px;
}

@media (max-width: 1180px) {
  .header-inner {
    gap: 14px;
  }
  .brand-text small {
    display: none;
  }
  .user-meta {
    display: none;
  }
  .nav-item {
    padding: 0 10px;
  }
}

@media (max-width: 820px) {
  .brand-text {
    display: none;
  }
  .header-inner {
    padding: 0 14px;
  }
  .secondary-inner {
    padding: 0 14px;
  }
  .app-main {
    padding: 14px;
  }
}
</style>
