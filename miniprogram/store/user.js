/**
 * 当前用户状态（内存态 + 本地持久化镜像）
 *
 * 用户信息来源只有一处：后端 GET /api/auth/info。
 * 角色永远以后端返回的 roles 为准，前端不推断、不缓存过期的角色。
 */

const storage = require('../utils/storage')

const ROLE_ADMIN = 'ADMIN'
const ROLE_OWNER = 'ACTIVITY_OWNER'
const ROLE_STUDENT = 'STUDENT'

const ROLE_LABELS = {
  ADMIN: '学院管理员',
  ACTIVITY_OWNER: '活动负责人',
  STUDENT: '学生'
}

// 内存态：一次运行期间共享
let currentUser = storage.getUser()

function getUser() {
  return currentUser
}

function setUser(user) {
  currentUser = user || null
  storage.setUser(currentUser)
  return currentUser
}

function clearUser() {
  currentUser = null
  storage.clearAuth()
}

function getRoles() {
  return (currentUser && currentUser.roles) || []
}

function hasRole(role) {
  return getRoles().indexOf(role) >= 0
}

/** 是否为学院管理员（小程序不开放给 ADMIN） */
function isAdmin() {
  return hasRole(ROLE_ADMIN)
}

/**
 * 决定进入哪一套首页。
 *
 * 当前库内不存在同时拥有 STUDENT 与 ACTIVITY_OWNER 的用户，因此这里按
 * 「含 ACTIVITY_OWNER 即负责人首页，否则学生首页」处理；多角色切换留待
 * 出现真实双角色用户时再设计。
 */
function homeRole() {
  if (isAdmin()) {
    return ROLE_ADMIN
  }
  return hasRole(ROLE_OWNER) ? ROLE_OWNER : ROLE_STUDENT
}

function roleLabels() {
  return getRoles().map(function (r) {
    return ROLE_LABELS[r] || r
  })
}

module.exports = {
  ROLE_ADMIN,
  ROLE_OWNER,
  ROLE_STUDENT,
  ROLE_LABELS,
  getUser,
  setUser,
  clearUser,
  getRoles,
  hasRole,
  isAdmin,
  homeRole,
  roleLabels
}
