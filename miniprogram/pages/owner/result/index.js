/**
 * 活动负责人 · 成果管理
 *
 * 复用后端现有成果照片接口：
 *   GET    /api/activity/{activityId}/result/list
 *   POST   /api/activity/{activityId}/result        multipart 字段 file
 *   DELETE /api/activity/result/{id}
 *
 * 业务边界（实读 ActivityResultServiceImpl）：
 *   - 成果材料只有照片，没有视频/PDF/说明字段/审核状态/独立提交动作；
 *   - 上传要求活动已发布（status>=2）、未取消未归档，且已到结束时间；
 *   - 删除要求非取消、非归档，并校验活动归属；
 *   - 上传成功即保存成果，前端不伪造“提交成功”。
 *
 * 权限：
 *   - 入口仅负责人可见；
 *   - 页面内再次校验角色；
 *   - 活动列表按负责人收口；
 *   - 上传/删除/查询仍由后端校验活动归属。
 */

const auth = require('../../../utils/auth')
const userStore = require('../../../store/user')
const activityApi = require('../../../api/activity')
const resultApi = require('../../../api/result')
const format = require('../../../utils/format')
const pageGuard = require('../../../utils/page-guard')

const ACTIVITY_PAGE_SIZE = 100
const MAX_FILE_SIZE = 10 * 1024 * 1024
const ALLOWED_EXT = ['jpg', 'jpeg', 'png', 'webp']

function showActionError(err) {
  if (err && err.code === 401) {
    return
  }
  wx.showModal({
    title: '操作失败',
    content: (err && err.message) || '操作失败，请稍后重试',
    showCancel: false,
    confirmText: '知道了'
  })
}

function toast(message) {
  wx.showToast({ title: message, icon: 'none' })
}

function fileExt(path) {
  if (!path) {
    return ''
  }
  const clean = String(path).split('?')[0]
  const idx = clean.lastIndexOf('.')
  return idx < 0 ? '' : clean.substring(idx + 1).toLowerCase()
}

/** 与后端一致的成果操作范围：已发布/进行中/已结束；归档和取消均只读 */
function resultPermission(activity) {
  const status = Number(activity.status)
  const manage = status === 2 || status === 3 || status === 4
  const endTs = format.toTimestamp(activity.endTime)
  const ended = endTs !== null && Date.now() >= endTs
  const canUpload = manage && ended
  const canManage = manage

  let uploadHint = ''
  if (status === 5) {
    uploadHint = '活动已取消，成果照片仅可查看。'
  } else if (status === 6) {
    uploadHint = '活动已归档，成果照片仅可查看。'
  } else if (status === 0 || status === 1) {
    uploadHint = '活动尚未发布，暂不能上传成果。'
  } else if (endTs === null) {
    uploadHint = '活动结束时间未设置，暂不能上传成果。'
  } else if (!ended) {
    uploadHint = '活动尚未结束，结束后可上传成果照片。'
  }

  return { canUpload, canManage, uploadHint }
}

function decorate(item) {
  return {
    id: item.id,
    activityId: item.activityId,
    fileId: item.fileId,
    originalName: item.originalName || '',
    url: format.fileUrl(item.url),
    uploaderName: item.uploaderName || '',
    createTimeText: format.shortDateTime(item.createTime) || '',
    failed: false
  }
}

Page(pageGuard({
  data: {
    forbidden: false,
    loading: true,

    activities: [],
    activityIndex: -1,
    activityId: null,
    activityName: '',
    activityMeta: '',
    activityStatus: null,
    activityError: '',

    canUpload: false,
    canManage: false,
    uploadHint: '',

    results: [],
    resultsLoading: false,
    resultsError: '',
    uploading: false,
    choosing: false,
    deletingId: null
  },

  onLoad(options) {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    if (!userStore.hasRole(userStore.ROLE_OWNER)) {
      this.denyAccess()
      return
    }
    this.loadInitial(options && options.activityId)
  },

  onShow() {
    if (!this._initialized || this.data.forbidden) {
      return
    }
    if (this.data.uploading || this.data.choosing || this.data.deletingId !== null) {
      return
    }
    this.refreshAll()
  },

  onPullDownRefresh() {
    if (this.data.forbidden) {
      wx.stopPullDownRefresh()
      return Promise.resolve()
    }
    return this.refreshAll().then(function () {
      wx.stopPullDownRefresh()
    })
  },

  denyAccess() {
    this.setData({ forbidden: true, loading: false, resultsLoading: false })
    wx.showToast({ title: '无权访问成果管理', icon: 'none' })
    setTimeout(function () {
      wx.navigateBack({
        fail() {
          wx.reLaunch({ url: '/pages/home/index' })
        }
      })
    }, 500)
  },

  // ---------- 初始化 / 刷新 ----------

  loadInitial(preferredId) {
    const that = this
    this.setData({ loading: true })
    return this.loadActivities(preferredId).then(function (selected) {
      if (!selected) {
        that.setData({ loading: false })
        that._initialized = true
        return null
      }
      return that.loadResults().then(function () {
        that.setData({ loading: false })
        that._initialized = true
        return selected
      })
    }).catch(function () {
      that.setData({ loading: false })
      that._initialized = true
    })
  },

  refreshAll() {
    if (this.data.forbidden || this._refreshing) {
      return Promise.resolve()
    }
    this._refreshing = true
    const that = this
    const currentId = this.data.activityId
    return this.loadActivities(currentId).then(function (selected) {
      if (!selected) {
        return null
      }
      return that.loadResults()
    }).catch(function () {
      return null
    }).then(function () {
      that._refreshing = false
    })
  },

  // ---------- 活动 ----------

  loadActivities(preferredId) {
    const that = this
    this.setData({ activityError: '' })
    return this.fetchAllActivities(1, []).then(function (rows) {
      if (!rows.length) {
        that.setData({
          activities: [],
          activityIndex: -1,
          activityId: null,
          activityName: '',
          activityMeta: '',
          activityStatus: null,
          canUpload: false,
          canManage: false,
          uploadHint: '',
          results: [],
          resultsLoading: false,
          resultsError: ''
        })
        return null
      }

      const activities = rows.map(function (item) {
        const status = format.activityStatus(item)
        return {
          id: item.id,
          activityName: item.activityName,
          status: item.status,
          endTime: item.endTime,
          statusText: status.text,
          label: item.activityName + '（' + status.text + '）'
        }
      })
      let index = 0
      const wanted = Number(preferredId)
      if (wanted) {
        for (let i = 0; i < activities.length; i++) {
          if (activities[i].id === wanted) {
            index = i
            break
          }
        }
      }
      const selected = activities[index]
      const permission = resultPermission(activities[index])
      that.setData({
        activities: activities,
        activityIndex: index,
        activityId: selected.id,
        activityName: selected.activityName,
        activityMeta: selected.statusText,
        activityStatus: selected.status,
        canUpload: permission.canUpload,
        canManage: permission.canManage,
        uploadHint: permission.uploadHint
      })
      return selected
    }).catch(function (err) {
      that.setData({
        activityError: (err && err.message) || '活动列表加载失败',
        resultsLoading: false
      })
      return null
    })
  },

  fetchAllActivities(pageNum, acc) {
    const that = this
    return activityApi.pageActivities({
      pageNum: pageNum,
      pageSize: ACTIVITY_PAGE_SIZE
    }).then(function (res) {
      const rows = (res && res.rows) || []
      const total = (res && res.total) || 0
      const all = acc.concat(rows)
      if (rows.length && all.length < total) {
        return that.fetchAllActivities(pageNum + 1, all)
      }
      return all
    })
  },

  onActivityChange(e) {
    if (this.data.uploading || this.data.choosing || this.data.deletingId !== null) {
      toast('请等待当前操作完成')
      return
    }
    const index = Number(e.detail.value)
    const activity = this.data.activities[index]
    if (!activity || activity.id === this.data.activityId) {
      return
    }
    const permission = resultPermission(activity)
    this.setData({
      activityIndex: index,
      activityId: activity.id,
      activityName: activity.activityName,
      activityMeta: activity.statusText,
      activityStatus: activity.status,
      canUpload: permission.canUpload,
      canManage: permission.canManage,
      uploadHint: permission.uploadHint,
      results: [],
      resultsError: ''
    })
    this.loadResults()
  },

  // ---------- 成果列表 ----------

  loadResults() {
    if (!this.data.activityId) {
      return Promise.resolve()
    }
    const that = this
    const activityId = this.data.activityId
    const seq = (this.resultsSeq || 0) + 1
    this.resultsSeq = seq
    this.setData({ resultsLoading: true, resultsError: '' })
    return resultApi.list(activityId).then(function (rows) {
      if (seq !== that.resultsSeq || activityId !== that.data.activityId) {
        return
      }
      const list = (rows || []).map(decorate).filter(function (item) {
        return !!item.url
      })
      that.setData({ results: list })
    }).catch(function (err) {
      if (seq !== that.resultsSeq || activityId !== that.data.activityId) {
        return
      }
      that.setData({ resultsError: (err && err.message) || '成果照片加载失败' })
    }).then(function () {
      if (seq === that.resultsSeq) {
        that.setData({ resultsLoading: false })
      }
    })
  },

  onRetryResults() {
    this.loadResults()
  },

  onRetryAll() {
    this.refreshAll()
  },

  onImageError(e) {
    const id = Number(e.currentTarget.dataset.id)
    const list = this.data.results.map(function (item) {
      if (item.id !== id) {
        return item
      }
      return Object.assign({}, item, { failed: true })
    })
    this.setData({ results: list })
  },

  onPreviewImage(e) {
    const index = Number(e.currentTarget.dataset.index)
    const item = this.data.results[index]
    if (!item || !item.url || item.failed) {
      return
    }
    const urls = this.data.results.filter(function (row) {
      return !!row.url && !row.failed
    }).map(function (row) {
      return row.url
    })
    wx.previewImage({ current: item.url, urls: urls })
  },

  // ---------- 上传 ----------

  onUpload() {
    if (this.data.uploading || this.data.choosing || this.data.deletingId !== null) {
      return
    }
    if (!this.data.canUpload) {
      toast(this.data.uploadHint || '当前活动暂不能上传成果')
      return
    }
    const that = this
    this.setData({ choosing: true })
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sourceType: ['album', 'camera'],
      sizeType: ['compressed'],
      success(res) {
        that.setData({ choosing: false })
        const file = res && res.tempFiles && res.tempFiles[0]
        if (!file || !file.tempFilePath) {
          return
        }
        that.performUpload(file.tempFilePath, file.size)
      },
      fail(err) {
        that.setData({ choosing: false })
        const msg = err && err.errMsg ? err.errMsg : ''
        if (msg.indexOf('cancel') < 0) {
          toast('选择图片失败')
        }
      }
    })
  },

  /**
   * 校验并上传；独立成方法，便于页面内测试直接传入已知临时文件。
   * @param {String} filePath
   * @param {Number} size
   */
  performUpload(filePath, size) {
    if (this.data.uploading || this.data.deletingId !== null) {
      return
    }
    const ext = fileExt(filePath)
    if (ALLOWED_EXT.indexOf(ext) < 0) {
      toast('仅支持 jpg/png/webp 格式图片')
      return
    }
    if (typeof size === 'number' && size > MAX_FILE_SIZE) {
      toast('文件大小不能超过10MB')
      return
    }
    if (!this.data.activityId || !this.data.canUpload) {
      toast(this.data.uploadHint || '当前活动暂不能上传成果')
      return
    }

    const that = this
    const activityId = this.data.activityId
    this.setData({ uploading: true })
    resultApi.upload(activityId, filePath).then(function () {
      wx.showToast({ title: '上传成功', icon: 'success' })
      that.loadResults()
    }).catch(function (err) {
      showActionError(err)
    }).then(function () {
      that.setData({ uploading: false })
    })
  },

  // ---------- 删除 ----------

  onDeleteTap(e) {
    if (this.data.uploading || this.data.choosing || this.data.deletingId !== null) {
      return
    }
    if (!this.data.canManage) {
      return
    }
    const id = Number(e.currentTarget.dataset.id)
    const item = this.data.results.filter(function (row) {
      return row.id === id
    })[0]
    if (!item) {
      return
    }
    const that = this
    this.setData({ deletingId: id })
    wx.showModal({
      title: '删除成果照片',
      content: '确定删除这张成果照片吗？删除后不可恢复。',
      confirmText: '删除',
      confirmColor: '#dc2626',
      success(res) {
        if (!res.confirm) {
          that.setData({ deletingId: null })
          return
        }
        resultApi.remove(id).then(function () {
          wx.showToast({ title: '删除成功', icon: 'success' })
          that.loadResults()
        }).catch(function (err) {
          showActionError(err)
        }).then(function () {
          that.setData({ deletingId: null })
        })
      },
      fail() {
        that.setData({ deletingId: null })
      }
    })
  }
}))
