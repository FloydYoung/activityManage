const config = require('../../config/index')
const auth = require('../../utils/auth')
const userStore = require('../../store/user')

Page({
  data: {
    // wx = 微信一键登录，bind = 绑定已有系统账号
    mode: 'wx',
    username: '',
    password: '',
    loading: false,
    errorMessage: '',
    envName: config.name,
    notBoundHint: auth.NOT_BOUND_MESSAGE
  },

  onLoad() {
    // 已登录直接进入首页
    if (auth.isLogin()) {
      wx.switchTab({ url: '/pages/home/index' })
    }
  },

  onUsernameInput(e) {
    this.setData({ username: e.detail.value, errorMessage: '' })
  },

  onPasswordInput(e) {
    this.setData({ password: e.detail.value, errorMessage: '' })
  },

  goBind() {
    this.setData({ mode: 'bind', errorMessage: '' })
  },

  goWx() {
    this.setData({ mode: 'wx', errorMessage: '', password: '' })
  },

  /** 微信一键登录 */
  onWxLogin() {
    if (this.data.loading) {
      return
    }
    const that = this
    this.setData({ loading: true, errorMessage: '' })

    auth.wxLogin().then(function (user) {
      that.afterLogin(user)
    }).catch(function (err) {
      that.setData({ loading: false })
      if (auth.isNotBound(err)) {
        // 该微信还没绑定过系统账号：引导到绑定表单
        that.setData({
          mode: 'bind',
          errorMessage: '该微信尚未绑定系统账号，请先绑定已有账号'
        })
        return
      }
      that.setData({ errorMessage: err.message || '微信登录失败' })
    })
  },

  /** 绑定已有系统账号并登录 */
  onBindAccount() {
    if (this.data.loading) {
      return
    }
    const username = (this.data.username || '').trim()
    const password = this.data.password || ''
    if (!username) {
      this.setData({ errorMessage: '请输入用户名' })
      return
    }
    if (!password) {
      this.setData({ errorMessage: '请输入密码' })
      return
    }

    const that = this
    this.setData({ loading: true, errorMessage: '' })

    auth.bindAccount(username, password).then(function (user) {
      that.setData({ password: '' })
      that.afterLogin(user)
    }).catch(function (err) {
      that.setData({ loading: false, password: '', errorMessage: err.message || '绑定失败' })
    })
  },

  /** 登录成功后的角色分流 */
  afterLogin(user) {
    const that = this

    // 第二层保护：后端已拒绝 ADMIN 的 wx-bind / wx-login，这里再兜一次
    if (!user || userStore.isAdmin()) {
      auth.logout().then(function () {
        that.setData({
          loading: false,
          mode: 'wx',
          password: '',
          errorMessage: auth.ADMIN_REJECT_MESSAGE
        })
      })
      return
    }

    wx.switchTab({ url: '/pages/home/index' })
  }
})
