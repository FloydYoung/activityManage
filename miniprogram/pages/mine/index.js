/**
 * 我的（Tab 3）
 *
 * 个人中心。分组按角色动态生成：
 *   STUDENT        我的活动 / 我的学习信息 / 其他
 *   ACTIVITY_OWNER 负责人中心 / 其他
 *
 * 账号信息唯一来源是 GET /api/auth/info，前端不缓存过期的角色。
 *
 * 学生端的「我的报名 / 我的活动记录 / 我的课表 / 标签 / 画像」已接入真实页面；
 * 仍无后端支撑的条目（设置、负责人的报名管理/签到管理/成果管理）保持入口占位，
 * 点击提示后续开放，不调用不存在的接口。
 */

const auth = require('../../utils/auth')
const userStore = require('../../store/user')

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
      // 因此两个入口指向同一页面，页面内分「兴趣标签」「技能标签」两段。
      { key: 'interestTag', title: '兴趣标签', url: '/pages/my/tag/index' },
      { key: 'skillTag', title: '技能标签', url: '/pages/my/tag/index' },
      { key: 'profile', title: '活动画像', url: '/pages/my/profile/index' }
    ]
  },
  {
    key: 'other',
    title: '其他',
    items: [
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
      { key: 'ownerRegistration', title: '报名管理' },
      { key: 'ownerAttendance', title: '签到管理' },
      { key: 'ownerResult', title: '成果管理' }
    ]
  },
  {
    key: 'other',
    title: '其他',
    items: [
      { key: 'settings', title: '设置' },
      { key: 'logout', title: '退出登录', danger: true }
    ]
  }
]

Page({
  data: {
    displayName: '',
    avatarChar: '',
    username: '',
    userId: '',
    roleText: '',
    groups: [],
    loggingOut: false
  },

  onShow() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.render(auth.getUserInfo())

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

  render(user) {
    if (!user) {
      return
    }
    const isOwner = userStore.homeRole() === userStore.ROLE_OWNER
    const name = user.realName || user.username || ''
    this.setData({
      displayName: name,
      avatarChar: name ? name.slice(0, 1) : '?',
      username: user.username || '',
      userId: user.userId || '',
      roleText: userStore.roleLabels().join('、'),
      groups: isOwner ? OWNER_GROUPS : STUDENT_GROUPS
    })
  },

  onItemTap(e) {
    const key = e.currentTarget.dataset.key
    if (key === 'logout') {
      this.confirmLogout()
      return
    }

    const item = this.findItem(key)
    if (item && item.tab) {
      wx.switchTab({ url: item.tab })
      return
    }
    if (item && item.url) {
      wx.navigateTo({ url: item.url })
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
})
