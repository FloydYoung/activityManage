/**
 * 本地存储封装
 *
 * 只持久化「登录态」与「用户展示信息」。
 * 严禁在此保存密码，也不保存 openid —— 业务身份始终由 JWT 对应的后端用户决定。
 */

const TOKEN_KEY = 'am_token'
const USER_KEY = 'am_user'

function getToken() {
  return wx.getStorageSync(TOKEN_KEY) || ''
}

function setToken(token) {
  wx.setStorageSync(TOKEN_KEY, token || '')
}

function getUser() {
  return wx.getStorageSync(USER_KEY) || null
}

function setUser(user) {
  wx.setStorageSync(USER_KEY, user || null)
}

/** 清除登录态（token + 用户信息） */
function clearAuth() {
  wx.removeStorageSync(TOKEN_KEY)
  wx.removeStorageSync(USER_KEY)
}

module.exports = {
  TOKEN_KEY,
  USER_KEY,
  getToken,
  setToken,
  getUser,
  setUser,
  clearAuth
}
