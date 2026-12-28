const config = require('../../config/index')
const auth = require('../../utils/auth')
const userStore = require('../../store/user')

Page({
  data: {
    username: '',
    password: '',
    loading: false,
    errorMessage: '',
    envName: config.name
  },

  onLoad() {
    // 已有登录会话时按是否强制改密分流；token 失效由 request 拦截器统一处理
    if (auth.isLogin()) {
      auth.loadUserInfo().then(function (user) {
        if (user && user.mustChangePassword) {
          wx.navigateTo({ url: '/pages/my/password/index?first=1' })
        } else {
          wx.switchTab({ url: '/pages/home/index' })
        }
      }).catch(function () {
        wx.switchTab({ url: '/pages/home/index' })
      })
    }
  },

  onUsernameInput(e) {
    this.setData({ username: e.detail.value, errorMessage: '' })
  },

  onPasswordInput(e) {
    this.setData({ password: e.detail.value, errorMessage: '' })
  },

  /** 账号密码登录（主登录方式） */
  onLogin() {
    if (this.data.loading) {
      return
    }
    const username = (this.data.username || '').trim()
    const password = this.data.password || ''
    if (!username) {
      this.setData({ errorMessage: '请输入账号' })
      return
    }
    if (!password) {
      this.setData({ errorMessage: '请输入密码' })
      return
    }

    const that = this
    this.setData({ loading: true, errorMessage: '' })

    auth.loginWithPassword(username, password).then(function (result) {
      that.setData({ loading: false, password: '' })
      // 微信绑定只做非阻断提示，不影响本次登录
      if (result.bindingMessage) {
        wx.showToast({ title: result.bindingMessage, icon: 'none', duration: 2500 })
      }
      that.afterLogin(result.user)
    }).catch(function (err) {
      that.setData({ loading: false, password: '', errorMessage: err.message || '登录失败' })
    })
  },

  /** 登录成功后的角色分流 */
  afterLogin(user) {
    const that = this

    // 后端已拒绝 ADMIN 与无小程序权限账号，这里再兜一次
    if (!user || userStore.isAdmin()) {
      auth.logout().then(function () {
        that.setData({
          loading: false,
          password: '',
          errorMessage: auth.ADMIN_REJECT_MESSAGE
        })
      })
      return
    }

    if (user.mustChangePassword) {
      wx.navigateTo({ url: '/pages/my/password/index?first=1' })
      return
    }

    wx.switchTab({ url: '/pages/home/index' })
  }
})
