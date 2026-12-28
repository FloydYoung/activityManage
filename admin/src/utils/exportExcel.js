import { ElMessage } from 'element-plus'

/**
 * 统一处理后端 Excel 文件流下载。
 *
 * 后端业务错误（无数据/无权限等）仍以 HTTP 200 + JSON 返回；axios 配置了
 * responseType: 'blob' 时错误体也会是 Blob，因此这里先按 Content-Type 判断。
 *
 * @returns {Promise<boolean>} 是否成功触发下载
 */
export async function downloadExcel(result, fileName) {
  try {
    const blob = result instanceof Blob ? result : new Blob([result])

    if (blob.type.includes('application/json')) {
      const text = await blob.text()
      let body = {}
      try {
        body = JSON.parse(text)
      } catch (e) {
        throw new Error('导出失败：服务返回格式异常')
      }
      if (body.code === 401) {
        localStorage.removeItem('token')
        ElMessage.error(body.message || '登录已过期，请重新登录')
        window.location.href = '/login'
        const error = new Error(body.message || '登录已过期')
        error.silent = true
        throw error
      }
      throw new Error(body.message || '导出失败')
    }

    if (!blob.size) {
      throw new Error('导出失败：文件内容为空')
    }

    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = fileName
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    return true
  } catch (e) {
    if (!e.silent) {
      ElMessage.error(e.message || '导出失败')
    }
    return false
  }
}
