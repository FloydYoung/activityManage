/**
 * 网络请求统一封装（wx.request + wx.uploadFile）
 *
 * 后端约定（与 Web 端完全一致，未做任何修改）：
 *   HTTP 状态码通常为 200，真正的业务结果在 response.data.code。
 *
 * 处理规则（request 与 upload 完全一致，统一走 dispatch）：
 *   code = 200  → resolve(data)
 *   code = 401  → 清除本地 token + 用户状态 → 回到登录页
 *   code = 403  → 提示无权限，不自动退出登录
 *   code = 600  → 显示后端 message，不自动退出登录
 *   其它 / 网络异常 → 统一提示
 *
 * 页面不得直接调用 wx.request / wx.uploadFile，一律经由此处。
 */

const config = require('../config/index')
const storage = require('./storage')

/** 回到登录页（reLaunch 会清空页面栈，避免用户返回到已失效的页面） */
function redirectToLogin() {
  const pages = getCurrentPages()
  const current = pages.length ? pages[pages.length - 1].route : ''
  if (current === 'pages/login/index') {
    return
  }
  wx.reLaunch({ url: '/pages/login/index' })
}

/** 强制改密期间回到改密页（已在改密页/登录页时不重复跳转） */
function redirectToPassword() {
  const pages = getCurrentPages()
  const current = pages.length ? pages[pages.length - 1].route : ''
  if (current === 'pages/my/password/index' || current === 'pages/login/index') {
    return
  }
  wx.reLaunch({ url: '/pages/my/password/index?first=1' })
}

function toast(message) {
  wx.showToast({ title: message || '请求失败', icon: 'none', duration: 2000 })
}

/**
 * 按业务码分发结果。request 与 upload 共用，保证两处对 401/403/600 的处理永远一致。
 *
 * @param {Number} statusCode HTTP 状态码
 * @param {Object} body       响应体（业务码在 body.code）
 * @param {Boolean} showError 失败时是否自动 toast（业务 message 原样展示给用户）
 */
function dispatch(statusCode, body, showError, resolve, reject) {
  const data = body || {}

  // 后端理论上恒为 200；出现非 200 说明是网关/代理层面的问题
  if (statusCode !== 200) {
    const err = new Error('服务异常（HTTP ' + statusCode + '）')
    err.code = statusCode
    if (showError) {
      toast(err.message)
    }
    reject(err)
    return
  }

  const code = data.code
  if (code === 200) {
    resolve(data.data)
    return
  }

  const err = new Error(data.message || '请求失败')
  err.code = code
  err.body = data

  if (code === 401) {
    // 登录态失效：清除并回到登录页
    storage.clearAuth()
    if (showError) {
      toast(err.message || '登录已过期，请重新登录')
    }
    redirectToLogin()
  } else if (code === 403) {
    // 无权限：仅提示，不退出登录；
    // 但强制改密拦截必须回到改密页，避免用户停留在无法加载数据的业务页面。
    if (data.message === '请先修改初始密码') {
      redirectToPassword()
    } else if (showError) {
      toast(err.message || '无权限访问')
    }
  } else {
    // 600 业务异常及其它：显示后端 message，不退出登录
    if (showError) {
      toast(err.message)
    }
  }
  reject(err)
}

function failHandler(showError, reject) {
  return function (err) {
    const error = new Error('网络请求失败，请检查网络或后端服务')
    error.code = -1
    error.raw = err
    if (showError) {
      toast(error.message)
    }
    reject(error)
  }
}

function authHeader(needAuth) {
  const header = { 'Content-Type': 'application/json' }
  const token = storage.getToken()
  if (needAuth && token) {
    header.Authorization = 'Bearer ' + token
  }
  return header
}

/**
 * 发起请求
 *
 * @param {Object}  options
 * @param {String}  options.url      以 / 开头的接口路径，如 /api/auth/info
 * @param {String}  options.method   HTTP 方法，默认 GET
 * @param {Object}  options.data     请求体 / 查询参数
 * @param {Boolean} options.auth     是否携带 Authorization，默认 true
 * @param {Boolean} options.showError 失败时是否自动 toast，默认 true
 * @returns {Promise} resolve 时直接给出 body.data
 */
function request(options) {
  const opts = options || {}
  const method = opts.method || 'GET'
  const needAuth = opts.auth !== false
  const showError = opts.showError !== false

  return new Promise((resolve, reject) => {
    wx.request({
      url: config.baseUrl + opts.url,
      method: method,
      data: opts.data || {},
      header: authHeader(needAuth),
      timeout: 15000,
      success(res) {
        dispatch(res.statusCode, res.data, showError, resolve, reject)
      },
      fail: failHandler(showError, reject)
    })
  })
}

/**
 * 上传文件（当前仅用于课表导入 POST /api/student/schedule/import）。
 *
 * 注意：wx.uploadFile 的 res.data 是字符串，必须自行 JSON.parse 后再按业务码分发。
 *
 * @param {String} url      接口路径
 * @param {String} filePath 本地临时文件路径（wx.chooseMessageFile 返回）
 * @param {Object} options  { name: 表单字段名, formData: 附加字段, showError }
 */
function upload(url, filePath, options) {
  const opts = options || {}
  const showError = opts.showError !== false
  const header = authHeader(true)
  // uploadFile 由小程序自行设置 multipart 边界，这里不能带 application/json
  delete header['Content-Type']

  return new Promise((resolve, reject) => {
    wx.uploadFile({
      url: config.baseUrl + url,
      filePath: filePath,
      name: opts.name || 'file',
      formData: opts.formData || {},
      header: header,
      timeout: 60000,
      success(res) {
        let body = null
        try {
          body = JSON.parse(res.data)
        } catch (e) {
          const err = new Error('服务返回格式异常')
          err.code = -2
          if (showError) {
            toast(err.message)
          }
          reject(err)
          return
        }
        dispatch(res.statusCode, body, showError, resolve, reject)
      },
      fail: failHandler(showError, reject)
    })
  })
}

function get(url, data, options) {
  return request(Object.assign({ url: url, method: 'GET', data: data }, options))
}

function post(url, data, options) {
  return request(Object.assign({ url: url, method: 'POST', data: data }, options))
}

function put(url, data, options) {
  return request(Object.assign({ url: url, method: 'PUT', data: data }, options))
}

function del(url, data, options) {
  return request(Object.assign({ url: url, method: 'DELETE', data: data }, options))
}

module.exports = { request: request, upload: upload, get: get, post: post, put: put, del: del }
