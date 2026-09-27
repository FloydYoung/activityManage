import { defineStore } from 'pinia'
import { login as loginApi, logout as logoutApi, getInfo as getInfoApi } from '@/api/auth'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    userInfo: null
  }),
  getters: {
    isLoggedIn: (state) => !!state.token,
    roles: (state) => (state.userInfo && state.userInfo.roles) || [],
    realName: (state) => (state.userInfo && state.userInfo.realName) || ''
  },
  actions: {
    async login(username, password) {
      const data = await loginApi({ username, password })
      this.token = data.token
      localStorage.setItem('token', data.token)
      await this.fetchInfo()
    },
    async fetchInfo() {
      this.userInfo = await getInfoApi()
      return this.userInfo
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
      this.token = ''
      this.userInfo = null
      localStorage.removeItem('token')
    }
  }
})
