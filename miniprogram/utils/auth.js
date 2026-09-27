/**
 * 登录状态管理
 *
 * 完整链路（与用户名密码登录最终进入同一套认证体系）：
 *   wx.login() → code → POST /api/auth/wx-login → 后端 JWT + Redis LoginUser
 *   → 本地保存 token → 之后所有 /api/** 请求带 Authorization: Bearer <token>
 *
 * 本地不保存密码，也不把 openid 当作业务身份。
 */

const storage = require('./storage')
const userStore = require('../store/user')
const authApi = require('../api/auth')

/** 必须与后端 WxAuthServiceImpl 的提示文案保持一致（后端已有测试固化这两句话） */
const NOT_BOUND_MESSAGE = '该微信尚未绑定系统账号'
const ADMIN_REJECT_MESSAGE = '当前账号请使用 Web 管理端'

/** 调用 wx.login 取一次性 code */
function wxCode() {
  return new Promise(function (resolve, reject) {
    wx.login({
      success(res) {
        if (res && res.code) {
          resolve(res.code)
        } else {
          reject(new Error('获取微信登录凭证失败'))
        }
      },
      fail() {
        reject(new Error('获取微信登录凭证失败'))
      }
    })
  })
}

/** 判断错误是否为「该微信尚未绑定系统账号」 */
function isNotBound(err) {
  return !!err && err.code === 600 && err.message === NOT_BOUND_MESSAGE
}

/** 判断错误是否为「ADMIN 请使用 Web 管理端」 */
function isAdminRejected(err) {
  return !!err && err.message === ADMIN_REJECT_MESSAGE
}

/** 拉取当前登录用户信息（唯一可信来源） */
function loadUserInfo() {
  return authApi.getInfo().then(function (info) {
    return userStore.setUser(info)
  })
}

/** 微信登录：成功后保存 token 并拉取用户信息 */
function wxLogin() {
  return wxCode().then(function (code) {
    return authApi.wxLogin(code)
  }).then(function (data) {
    storage.setToken(data.token)
    return loadUserInfo()
  })
}

/** 首次绑定：微信身份 + 已有系统账号的用户名密码，成功后直接登录 */
function bindAccount(username, password) {
  return wxCode().then(function (code) {
    return authApi.wxBind(code, username, password)
  }).then(function (data) {
    storage.setToken(data.token)
    return loadUserInfo()
  })
}

/** 退出登录：通知后端删除 Redis 登录态，再清除本地状态 */
function logout() {
  return authApi.logout().catch(function () {
    // 后端失败（如 token 已过期）不应阻止本地退出
    return null
  }).then(function () {
    storage.clearAuth()
    userStore.clearUser()
  })
}

function getToken() {
  return storage.getToken()
}

function isLogin() {
  return !!storage.getToken()
}

function getUserInfo() {
  return userStore.getUser()
}

module.exports = {
  NOT_BOUND_MESSAGE,
  ADMIN_REJECT_MESSAGE,
  wxCode,
  isNotBound,
  isAdminRejected,
  loadUserInfo,
  wxLogin,
  bindAccount,
  logout,
  getToken,
  isLogin,
  getUserInfo
}
