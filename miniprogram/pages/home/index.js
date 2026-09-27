/**
 * 首页（Tab 1）
 *
 * 定位是「信息聚合页」，不是功能菜单页。固定层次：
 *   欢迎区域 → 快捷入口 → 推荐活动 / 数据概览 → 最新活动 / 我的活动
 *
 * 数据来源：
 *   - 推荐活动：GET /api/student/activity/recommend（真实接口，含可读推荐理由）
 *   - 最新活动：GET /api/activity/page（真实接口，后端按 id 倒序）
 *   - 负责人数据概览：后端无统计接口，使用 mock/home.js 的占位数据并显式标注
 *
 * 推荐接口返回的对象里没有 status 与报名时间字段，因此推荐卡片不显示状态标签
 * （见 components/activity-card 的 show-status），也不由前端推断报名状态。
 */

const auth = require('../../utils/auth')
const userStore = require('../../store/user')
const activityApi = require('../../api/activity')
const mock = require('../../mock/home')

/** 学生快捷入口（「推荐」滚动到下方推荐区，其余跳转到对应真实页面） */
const STUDENT_ENTRIES = [
  { key: 'activity', title: '活动', tab: '/pages/activity/list/index' },
  { key: 'recommend', title: '推荐', scrollTo: 'recommend' },
  { key: 'myRegistration', title: '我的报名', url: '/pages/my/activity/index?mode=signup' },
  { key: 'mySchedule', title: '我的课表', url: '/pages/my/schedule/index' }
]

/** 活动负责人快捷入口（「我的活动」即活动列表，后端已按负责人收口） */
const OWNER_ENTRIES = [
  { key: 'myActivity', title: '我的活动', tab: '/pages/activity/list/index' },
  { key: 'registrationManage', title: '报名管理' },
  { key: 'attendanceManage', title: '签到管理' },
  { key: 'resultManage', title: '成果管理' }
]

Page({
  data: {
    displayName: '',
    roleText: '',
    homeRole: '',
    subGreeting: '',
    isOwner: false,

    quickEntries: [],
    ownerStats: [],
    mockNotice: mock.MOCK_NOTICE,

    recommendList: [],
    latestList: [],
    latestTitle: '最新活动',

    listLoading: true
  },

  onShow() {
    if (!auth.isLogin()) {
      wx.reLaunch({ url: '/pages/login/index' })
      return
    }

    // 先用本地缓存的用户信息渲染，避免白屏；再后台刷新一次校正角色
    this.renderUser(auth.getUserInfo())

    const that = this
    auth.loadUserInfo().then(function (user) {
      that.renderUser(user)
      that.loadData()
    }).catch(function (err) {
      if (err && err.code === 401) {
        return
      }
      that.renderUser(auth.getUserInfo())
      that.loadData()
    })
  },

  /** 按角色渲染欢迎区与快捷入口 */
  renderUser(user) {
    if (!user) {
      return
    }
    const homeRole = userStore.homeRole()
    const isOwner = homeRole === userStore.ROLE_OWNER

    this.setData({
      displayName: user.realName || user.username || '',
      roleText: userStore.roleLabels().join('、'),
      homeRole: homeRole,
      isOwner: isOwner,
      subGreeting: isOwner ? '这里是你的活动管理中心' : '今天也来看看学院活动吧',
      quickEntries: isOwner ? OWNER_ENTRIES : STUDENT_ENTRIES,
      ownerStats: isOwner ? mock.OWNER_OVERVIEW : [],
      latestTitle: isOwner ? '我的活动' : '最新活动'
    })
  },

  /**
   * 加载首页数据。
   * 两个请求各自处理失败，避免一个接口异常导致整页空白。
   */
  loadData() {
    const that = this
    const isOwner = this.data.isOwner
    const tasks = []

    if (!isOwner) {
      tasks.push(
        activityApi.recommend({ pageNum: 1, pageSize: 4 }).then(function (res) {
          that.setData({ recommendList: (res && res.rows) || [] })
        }).catch(function () {
          that.setData({ recommendList: [] })
        })
      )
    }

    tasks.push(
      activityApi.pageActivities({ pageNum: 1, pageSize: 3 }).then(function (res) {
        that.setData({ latestList: (res && res.rows) || [] })
      }).catch(function () {
        that.setData({ latestList: [] })
      })
    )

    Promise.all(tasks).then(function () {
      that.setData({ listLoading: false })
    })
  },

  onQuickEntry(e) {
    const item = e.detail.item
    if (!item) {
      return
    }
    if (item.tab) {
      wx.switchTab({ url: item.tab })
      return
    }
    if (item.url) {
      wx.navigateTo({ url: item.url })
      return
    }
    if (item.scrollTo === 'recommend') {
      wx.pageScrollTo({ selector: '#recommend', duration: 200 })
      return
    }
    wx.showToast({ title: '该功能将在后续阶段开放', icon: 'none' })
  },

  onActivitySelect(e) {
    wx.navigateTo({ url: '/pages/activity/detail/index?id=' + e.detail.id })
  },

  goActivityTab() {
    wx.switchTab({ url: '/pages/activity/list/index' })
  }
})
