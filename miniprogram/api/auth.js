/**
 * 认证接口（全部复用现有后端接口，未新增任何小程序专用业务 API）
 *
 * - POST /api/auth/wx-login  微信登录（仅提交 code）
 * - POST /api/auth/wx-bind   微信首次绑定（提交 code + 已有系统账号的用户名密码）
 * - GET  /api/auth/info      当前登录用户信息
 * - POST /api/auth/logout    退出登录
 *
 * 客户端只提交 code / username / password，不提交也不允许提交
 * userId / studentId / role / openid。
 */

const request = require('../utils/request')

/** 微信登录 */
function wxLogin(code) {
  return request.post('/api/auth/wx-login', { code: code }, { auth: false, showError: false })
}

/** 微信首次绑定（绑定成功后直接返回 token） */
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

/** 退出登录（后端按 token 删除 Redis 登录态） */
function logout() {
  return request.post('/api/auth/logout', {}, { showError: false })
}

module.exports = { wxLogin, wxBind, getInfo, logout }
