/**
 * 小程序运行配置
 *
 * 后端沿用 Web 端同一套 API（HTTP 状态码通常为 200，业务结果在 body.code），
 * 这里只负责切换 BaseURL，不改变任何后端契约。
 *
 * 注意：
 * - dev 使用 http://127.0.0.1:8081，需在微信开发者工具中勾选
 *   「详情 → 本地设置 → 不校验合法域名、web-view、TLS 版本以及 HTTPS 证书」。
 * - prod 必须在微信公众平台配置 request 合法域名（https），并打开
 *   project.config.json 中的 urlCheck。
 */

const ENVS = {
  dev: {
    baseUrl: require('./dev-address'),
    name: '开发环境'
  },
  prod: {
    baseUrl: 'https://your-domain.example.com',
    name: '正式环境'
  }
}

// 当前环境：本地联调用 dev，真机/发布前改为 prod
const current = 'dev'

module.exports = Object.assign({ env: current }, ENVS[current])
