/**
 * 页面级访问守卫（首次改密）
 *
 * 目的：在业务页面 onLoad/onShow 执行之前完成判断，不依赖业务请求返回 403 后再跳转，
 * 避免通过分享、小程序码、页面直达或页面返回进入业务页时先闪现业务内容。
 *
 * 判断顺序（同步读取本地登录态与用户信息，不做延迟跳转）：
 *   1. 登录页、改密页放行；这两个页面不挂载本守卫。
 *   2. 本地无 token：按原有流程回到登录页。
 *   3. 有 token 但本地没有可信用户信息：登录态不可判断，清除后回到登录页，
 *      不放行任何业务页面（也不默认按“无需改密”处理）。
 *   4. 用户 mustChangePassword=true：统一 reLaunch 到首次改密页。
 *   5. 其余情况放行，执行页面原有的 onLoad/onShow。
 *
 * 请求层 utils/request.js 的 403 处理保留，两者互为补充：
 * 页面级守卫负责展示前拦截，请求层负责登录态/状态在运行期间变化时的兜底。
 */

const storage = require('./storage')
const userStore = require('../store/user')

const LOGIN_ROUTE = 'pages/login/index'
const PASSWORD_ROUTE = 'pages/my/password/index'
const LOGIN_URL = '/pages/login/index'
const PASSWORD_URL = '/pages/my/password/index?first=1'

function currentRoute(page) {
  if (page && page.route) {
    return page.route
  }
  const pages = getCurrentPages()
  return pages.length ? pages[pages.length - 1].route : ''
}

function isPublicRoute(route) {
  return route === LOGIN_ROUTE || route === PASSWORD_ROUTE
}

/**
 * 判断当前页面是否允许展示。
 * 返回 false 时已经发起跳转，调用方必须中止页面原有生命周期。
 */
function checkAccess(page) {
  if (isPublicRoute(currentRoute(page))) {
    return true
  }
  if (!storage.getToken()) {
    wx.reLaunch({ url: LOGIN_URL })
    return false
  }
  const user = userStore.getUser()
  if (!user) {
    // token 存在但用户信息缺失：无法确认改密状态，不能默认放行。
    // 清除登录态回到登录页，由用户重新登录获取可信状态。
    userStore.clearUser()
    wx.reLaunch({ url: LOGIN_URL })
    return false
  }
  if (user.mustChangePassword) {
    wx.reLaunch({ url: PASSWORD_URL })
    return false
  }
  return true
}

/**
 * 包装页面配置：在 onLoad/onShow 前执行 checkAccess。
 * 被拦截时不再执行页面原有生命周期，业务数据与内容都不会渲染。
 */
function guardPage(options) {
  const originalOnLoad = options.onLoad
  const originalOnShow = options.onShow

  options.onLoad = function (query) {
    if (!checkAccess(this)) {
      this.__pageGuardBlocked = true
      return
    }
    if (originalOnLoad) {
      originalOnLoad.call(this, query)
    }
  }

  options.onShow = function () {
    // onLoad 已被拦截（正在 reLaunch），本次 onShow 不再重复跳转
    if (this.__pageGuardBlocked) {
      return
    }
    if (!checkAccess(this)) {
      this.__pageGuardBlocked = true
      return
    }
    if (originalOnShow) {
      originalOnShow.apply(this, arguments)
    }
  }

  return options
}

// 页面以 `const pageGuard = require(...); Page(pageGuard({...}))` 方式调用，
// 因此模块本身必须可直接调用；同时保留命名导出，兼容测试与内部引用。
guardPage.guardPage = guardPage
guardPage.checkAccess = checkAccess
guardPage.isPublicRoute = isPublicRoute
guardPage.LOGIN_ROUTE = LOGIN_ROUTE
guardPage.PASSWORD_ROUTE = PASSWORD_ROUTE
guardPage.LOGIN_URL = LOGIN_URL
guardPage.PASSWORD_URL = PASSWORD_URL

module.exports = guardPage
