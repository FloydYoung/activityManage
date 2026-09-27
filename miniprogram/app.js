const config = require('./config/index')
const auth = require('./utils/auth')
const userStore = require('./store/user')

App({
  globalData: {
    env: config.env,
    baseUrl: config.baseUrl
  },

  onLaunch() {
    // 有本地 token 时后台校验一次登录态：失效会被 request 拦截器清理并回到登录页
    if (auth.isLogin()) {
      auth.loadUserInfo().catch(function () {
        // 401 / 网络异常均不阻塞启动，交由页面自行判断登录态
        return null
      })
    }
  },

  onShow() {
    // 占位：后续可在此做登录态续期或前后台切换处理
  },

  /** 供页面复用的角色判断 */
  isAdmin() {
    return userStore.isAdmin()
  }
})
