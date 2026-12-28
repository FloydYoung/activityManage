/**
 * 认证接口
 *
 * - POST /api/auth/mini-login 小程序账号密码登录（主登录方式；code 仅用于首次绑定，可为空）
 * - POST /api/auth/wx-login   微信登录（旧入口，保留兼容，登录页不再使用）
 * - POST /api/auth/wx-bind    微信首次绑定（旧入口，保留兼容，登录页不再使用）
 * - GET  /api/auth/info       当前登录用户信息
 * - POST /api/auth/logout     退出登录
 *
 * 客户端只提交 code / username / password，不提交也不允许提交
 * userId / studentId / role / openid。
 */

const request = require('../utils/request')

/** 小程序账号密码登录（code 仅用于首次绑定，获取失败时传空字符串即可） */
function miniLogin(username, password, code) {
  return request.post(
    '/api/auth/mini-login',
    { username: username, password: password, code: code || '' },
    { auth: false, showError: false }
  )
}

/** 微信登录（旧入口） */
function wxLogin(code) {
  return request.post('/api/auth/wx-login', { code: code }, { auth: false, showError: false })
}

/** 微信首次绑定（旧入口，绑定成功后直接返回 token） */
function wxBind(code, username, password) {
  return request.post(
    '/api/auth/wx-bind',
    { code: code, username: username, password: password },
    { auth: false, showError: false }
  )
}

/** 当前登录用户信息 */
function getInfo() {
  return request.get('/api/auth/info', {}, { showError: false })
}

/** 当前用户修改密码（首次登录强制改密也使用此接口） */
function changePassword(oldPassword, newPassword) {
  return request.put('/api/auth/password', {
    oldPassword: oldPassword,
    newPassword: newPassword
  })
}

/** 退出登录（后端按 token 删除 Redis 登录态） */
function logout() {
  return request.post('/api/auth/logout', {}, { showError: false })
}

module.exports = { miniLogin, wxLogin, wxBind, getInfo, changePassword, logout }
