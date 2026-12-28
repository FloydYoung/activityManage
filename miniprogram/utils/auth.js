/**
 * 登录状态管理
 *
 * 主登录方式（账号密码）：
 *   输入学生账号 + 密码 → POST /api/auth/mini-login
 *   → 后端校验账号密码 / 状态 / 角色，首次登录顺带完成一次微信绑定
 *   → 返回与 Web 端完全相同的 JWT + Redis LoginUser
 *   → 本地保存 token，之后所有 /api/** 请求带 Authorization: Bearer <token>
 *
 * 微信 code 只用于首次绑定，不参与登录判定：
 *   即使 wx.login() 的 code 每次都变、开发者工具重编译或本地缓存被清除，
 *   再次用同一个账号密码登录也不会重复绑定或要求创建新账号。
 *
 * 本地不保存密码，也不把 openid 当作业务身份。
 */

const storage = require('./storage')
const userStore = require('../store/user')
const authApi = require('../api/auth')

/** 旧微信入口的提示文案（后端仍有测试固化这两句话） */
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

/** 判断错误是否为「该微信尚未绑定系统账号」（仅旧微信登录入口使用） */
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

/**
 * 账号密码登录（主登录方式）。
 *
 * code 仅用于首次绑定：wx.login 失败时不阻断登录，后端会跳过绑定并照常返回 token。
 *
 * @returns {Promise<{user: Object, bindingMessage: String}>}
 */
function loginWithPassword(username, password) {
  return wxCode().catch(function () {
    return ''
  }).then(function (code) {
    return authApi.miniLogin(username, password, code)
  }).then(function (data) {
    storage.setToken(data.token)
    return loadUserInfo().then(function (user) {
      return {
        user: user,
        bindingMessage: data.bindingMessage || ''
      }
    })
  })
}

/** 微信登录（旧入口，登录页不再使用） */
function wxLogin() {
  return wxCode().then(function (code) {
    return authApi.wxLogin(code)
  }).then(function (data) {
    storage.setToken(data.token)
    return loadUserInfo()
  })
}

/** 微信首次绑定（旧入口，登录页不再使用） */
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
  loginWithPassword,
  wxLogin,
  bindAccount,
  logout,
  getToken,
  isLogin,
  getUserInfo
}
