const auth = require('../../../utils/auth')
const authApi = require('../../../api/auth')
const storage = require('../../../utils/storage')

Page({
  data: {
    oldPassword: '',
    newPassword: '',
    confirmPassword: '',
    loading: false,
    errorMessage: ''
  },

  onLoad() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
    }
  },

  onInput(e) {
    const field = e.currentTarget.dataset.field
    const value = e.detail.value
    const patch = { errorMessage: '' }
    patch[field] = value
    this.setData(patch)
  },

  onSubmit() {
    if (this.data.loading) {
      return
    }
    const oldPassword = this.data.oldPassword
    const newPassword = this.data.newPassword
    const confirmPassword = this.data.confirmPassword
    if (!oldPassword) {
      this.setData({ errorMessage: '请输入原密码' })
      return
    }
    if (!newPassword || newPassword.length < 6) {
      this.setData({ errorMessage: '新密码至少6位' })
      return
    }
    if (newPassword !== confirmPassword) {
      this.setData({ errorMessage: '两次输入的新密码不一致' })
      return
    }
    if (oldPassword === newPassword) {
      this.setData({ errorMessage: '新密码不能与原密码相同' })
      return
    }

    const that = this
    this.setData({ loading: true, errorMessage: '' })
    authApi.changePassword(oldPassword, newPassword).then(function (data) {
      storage.setToken(data.token)
      return auth.loadUserInfo().then(function () {
        that.setData({ loading: false, oldPassword: '', newPassword: '', confirmPassword: '' })
        wx.showToast({ title: '密码修改成功', icon: 'success' })
        wx.switchTab({ url: '/pages/home/index' })
      })
    }).catch(function (err) {
      that.setData({
        loading: false,
        errorMessage: (err && err.message) || '密码修改失败'
      })
    })
  }
})
