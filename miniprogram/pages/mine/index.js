/**
 * 我的（Tab 3）
 *
 * 个人中心。分组按角色动态生成：
 *   STUDENT        我的活动 / 我的学习信息 / 其他
 *   ACTIVITY_OWNER 负责人中心 / 其他
 *
 * 账号信息唯一来源是 GET /api/auth/info，前端不缓存过期的角色。
 *
 * 学生端的「我的报名 / 我的活动记录 / 我的课表 / 标签 / 个人信息 / 成长发展 / 站内消息」已接入真实页面；
 * 负责人的报名管理、签到管理、成果管理已接入真实页面；设置仍保持入口占位，
 * 点击提示后续开放，不调用不存在的接口。
 */

const auth = require('../../utils/auth')
const userStore = require('../../store/user')
const noticeApi = require('../../api/notice')
const studentApi = require('../../api/student')

const STUDENT_GROUPS = [
  {
    key: 'activity',
    title: '我的活动',
    items: [
      { key: 'myRegistration', title: '我的报名', url: '/pages/my/activity/index?mode=signup' },
      { key: 'myActivity', title: '我的活动记录', url: '/pages/my/activity/index?mode=record' },
      // 后端没有「我的评价列表」接口（只有按活动查询的 GET /{id}/evaluation/my），
      // 因此该入口复用活动记录页——每条记录上直接展示后端返回的评分与评价状态。
      { key: 'myEvaluation', title: '我的评价', url: '/pages/my/activity/index?mode=record' }
    ]
  },
  {
    key: 'study',
    title: '我的学习信息',
    items: [
      { key: 'schedule', title: '我的课表', url: '/pages/my/schedule/index' },
      // 兴趣与技能共用同一套接口（GET/PUT /api/student/tag/my 一次提交两类标签），
      // 只保留一个统一入口，页面内分「兴趣标签」「技能标签」两段。
      { key: 'tag', title: '兴趣与技能标签', url: '/pages/my/tag/index' },
      // 个人信息已移到顶部学生信息卡片，不再保留列表入口
      { key: 'growth', title: '成长发展', url: '/pages/my/growth/index' }
    ]
  },
  {
    key: 'other',
    title: '其他',
    items: [
      { key: 'notice', title: '站内消息', url: '/pages/notice/index' },
      { key: 'settings', title: '设置' },
      { key: 'logout', title: '退出登录', danger: true }
    ]
  }
]

const OWNER_GROUPS = [
  {
    key: 'owner',
    title: '负责人中心',
    items: [
      { key: 'ownerMyActivity', title: '我的活动', tab: '/pages/activity/list/index' },
      { key: 'ownerRegistration', title: '报名管理', url: '/pages/owner/registration/index' },
      { key: 'ownerAttendance', title: '签到管理', url: '/pages/owner/attendance/index' },
      { key: 'ownerResult', title: '成果管理', url: '/pages/owner/result/index' }
    ]
  },
  {
    key: 'other',
    title: '其他',
    items: [
      { key: 'notice', title: '站内消息', url: '/pages/notice/index' },
      { key: 'settings', title: '设置' },
      { key: 'logout', title: '退出登录', danger: true }
    ]
  }
]

const pageGuard = require('../../utils/page-guard')

Page(pageGuard({
  data: {
    displayName: '',
    avatarChar: '',
    username: '',
    userId: '',
    roleText: '',
    isStudent: false,
    studentNo: '',
    majorName: '',
    gradeName: '',
    className: '',
    profileLoading: false,
    groups: [],
    noticeUnread: 0,
    loggingOut: false
  },

  onShow() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    // 返回本页后解除跳转锁，允许下一次点击
    this._navigating = false
    this.render(auth.getUserInfo())
    this.loadUnread()

    const that = this
    auth.loadUserInfo().then(function (user) {
      that.render(user)
    }).catch(function (err) {
      if (err && err.code === 401) {
        return
      }
      that.render(auth.getUserInfo())
    })
  },

  /** 未读通知数：仅用于入口红点，失败时静默忽略（由通知页自行提示） */
  loadUnread() {
    const that = this
    noticeApi.unreadCount().then(function (count) {
      that.setData({ noticeUnread: count || 0 })
    }).catch(function () {
      that.setData({ noticeUnread: 0 })
    })
  },

  render(user) {
    if (!user) {
      return
    }
    const isOwner = userStore.homeRole() === userStore.ROLE_OWNER
    const isStudent = userStore.homeRole() === userStore.ROLE_STUDENT
    const name = user.realName || user.username || ''
    const that = this
    const patch = {
      displayName: name,
      avatarChar: name ? name.slice(0, 1) : '?',
      username: user.username || '',
      userId: user.userId || '',
      roleText: userStore.roleLabels().join('、'),
      isStudent: isStudent,
      groups: isOwner ? OWNER_GROUPS : STUDENT_GROUPS
    }
    if (!isStudent) {
      patch.studentNo = ''
      patch.majorName = ''
      patch.gradeName = ''
      patch.className = ''
    }
    this.setData(patch, function () {
      if (isStudent) {
        that.loadStudentProfile()
      }
    })
  },

  /**
   * 学生信息卡片上的学号/专业/年级来自现有画像接口。
   * 同一用户只加载一次，避免每次 onShow 重复请求；失败时保留账号兜底信息。
   */
  loadStudentProfile() {
    if (!this.data.isStudent || this._profileLoading) {
      return
    }
    const user = auth.getUserInfo()
    const userId = user && user.userId
    if (!userId || this._profileUserId === userId) {
      return
    }

    this._profileLoading = true
    this.setData({ profileLoading: true })
    const that = this
    studentApi.profile().then(function (data) {
      const profile = data || {}
      that.setData({
        studentNo: profile.studentNo || '',
        majorName: profile.majorName || '',
        gradeName: profile.gradeName || '',
        className: profile.className || ''
      })
      that._profileUserId = userId
    }).catch(function () {
      // 资料加载失败时保留用户名/ID 兜底，不阻断“我的”页面
    }).then(function () {
      that._profileLoading = false
      that.setData({ profileLoading: false })
    })
  },

  /** 点击顶部学生信息卡片进入个人信息详情页（仅学生） */
  onProfileCardTap() {
    if (!this.data.isStudent || this._navigating) {
      return
    }
    this._navigating = true
    const that = this
    wx.navigateTo({
      url: '/pages/my/profile/index',
      fail() {
        that._navigating = false
      }
    })
  },

  onItemTap(e) {
    const key = e.currentTarget.dataset.key
    if (key === 'logout') {
      this.confirmLogout()
      return
    }
    // 防止快速连点同一入口，重复打开同一个页面并重复发请求
    if (this._navigating) {
      return
    }

    const item = this.findItem(key)
    const that = this
    if (item && item.tab) {
      this._navigating = true
      wx.switchTab({
        url: item.tab,
        fail() {
          that._navigating = false
        }
      })
      return
    }
    if (item && item.url) {
      this._navigating = true
      wx.navigateTo({
        url: item.url,
        fail() {
          that._navigating = false
        }
      })
      return
    }
    wx.showToast({ title: '该功能将在后续阶段开放', icon: 'none' })
  },

  findItem(key) {
    const groups = this.data.groups
    for (let i = 0; i < groups.length; i++) {
      const items = groups[i].items
      for (let j = 0; j < items.length; j++) {
        if (items[j].key === key) {
          return items[j]
        }
      }
    }
    return null
  },

  confirmLogout() {
    if (this.data.loggingOut) {
      return
    }
    const that = this
    wx.showModal({
      title: '退出登录',
      content: '确定要退出当前账号吗？',
      success(res) {
        if (!res.confirm) {
          return
        }
        that.setData({ loggingOut: true })
        auth.logout().then(function () {
          that.setData({ loggingOut: false })
          wx.reLaunch({ url: '/pages/login/index' })
        })
      }
    })
  }
}))
