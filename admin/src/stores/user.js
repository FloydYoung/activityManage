import { invalidateRequests } from '@/utils/request'
import { defineStore } from 'pinia'
import { login as loginApi, logout as logoutApi, getInfo as getInfoApi, switchWorkspace, switchOrganization as switchOrganizationApi } from '@/api/auth'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    version: 0,
    switching: false,
    userInfo: null
  }),
  getters: {
    organizationContext: state => state.userInfo?.organizationContext,
    workOrganization: state => {
      const ctx = state.userInfo?.organizationContext
      return ctx?.organizations.find(org => org.organizationId === ctx.currentOrganizationId)
    },
    isLoggedIn: (state) => !!state.token,
    roles: (state) => (state.userInfo && state.userInfo.roles) || [],
    realName: (state) => (state.userInfo && state.userInfo.realName) || ''
  },
  actions: {
    async login(username, password) {
      invalidateRequests()
      const data = await loginApi({ username, password })
      this.token = data.token
      localStorage.setItem('token', data.token)
      await this.fetchInfo()
    },
    async fetchInfo() {
      if (this.switching) return this.userInfo
      const version = ++this.version
      try {
        const info = await getInfoApi()
        if (version === this.version) this.userInfo = info
      } catch (error) {
        if (version === this.version) this.userInfo = null
        throw error
      }
      return this.userInfo
    },
    async switchOrganization(id, workspace = false) {
      if (this.switching) throw new Error('正在切换工作空间')
      invalidateRequests()
      this.switching = true
      const version = ++this.version
      try {
        await (workspace ? switchWorkspace(id) : switchOrganizationApi(id))
        const info = await getInfoApi()
        if (version === this.version) {
          this.userInfo = info
          localStorage.setItem('workspaceChanged', String(Date.now()))
        }
      } catch (error) {
        // 请求超时时服务端可能已切换，重新确认身份后再恢复业务页面。
        if (version === this.version) {
          this.userInfo = null
          const info = await getInfoApi()
          if (version === this.version) this.userInfo = info
        }
        throw error
      } finally {
        this.switching = false
      }
    },
    async logout() {
      try {
        await logoutApi()
      } catch (e) {
        // 忽略退出接口异常
      } finally {
        this.reset()
      }
    },
    reset() {
      invalidateRequests()
      this.version++
      this.token = ''
      this.userInfo = null
      localStorage.removeItem('token')
    }
  }
})
