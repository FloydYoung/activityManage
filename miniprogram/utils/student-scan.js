const api = require('../api/attendance')
const storage = require('./storage')
const user = require('../store/user')
const format = require('./format')
let busy = false

function describe(row) {
  const method = value => value === 'QR' ? '扫码' : value === 'MANUAL' ? '负责人补签' : ''
  const dual = row.attendanceMode === 'CHECK_IN_OUT'
  return Object.assign({}, row, {
    mode: dual ? '签到及签退' : '单次签到',
    dual,
    arrival: row.checkTime ? method(row.checkMethod) + ' ' + format.fullDateTime(row.checkTime) : '未签到',
    departure: row.checkoutTime ? method(row.checkoutMethod) + ' ' + format.fullDateTime(row.checkoutTime) : '尚未签退',
    state: row.completed ? (dual ? '已签退' : '已签到') + (row.finished ? ' · 已完成参与' : ' · 已满足出勤要求') : row.participation,
    reason: row.ended && !row.completed ? (row.checkTime ? '未完成签退，暂不能评价' : '未签到，暂不能评价') : ''
  })
}

async function mine(ids) {
  const records = {}
  const unique = Array.from(new Set(ids.filter(Boolean)))
  for (let i=0; i<unique.length; i+=100) {
    const rows = await api.mine(unique.slice(i,i+100))
    rows.forEach(row => { records[row.activityId] = describe(row) })
  }
  return records
}

function student() {
  return storage.getToken() && user.hasRole(user.ROLE_STUDENT) && user.homeRole() === user.ROLE_STUDENT
}

function scan(event) {
  if (busy || !student()) return
  const page = this
  const token = storage.getToken()
  const id = Number(event.currentTarget.dataset.id) || undefined
  const valid = () => storage.getToken() === token && getCurrentPages().slice(-1)[0] === page
  function result(data) {
    if (!valid()) return
    data.expected = id
    if (page.receiveScan) return page.receiveScan(data)
    wx.navigateTo({
      url:'/pages/attendance/result/index',
      success(res) { if (storage.getToken() === token) res.eventChannel.emit('scanResult',data) }
    })
  }
  busy = true
  let handled = false
  wx.scanCode({
    onlyFromCamera:true, scanType:['qrCode'],
    fail(e) {
      if (handled) return
      handled = true
      busy = false
      if (!/cancel/i.test(e.errMsg || '') && valid()) wx.showModal({
        title:'无法扫码', content:'请检查相机权限和摄像头，保持二维码清晰完整。',confirmText:'检查权限',
        success:r=>{ if(r.confirm) wx.openSetting({}) }
      })
    },
    async success(res) {
      if (handled) return
      handled = true
      let loading=false
      try {
        if (!valid()) return
        if (typeof res.result !== 'string' || !/^[A-Za-z0-9_-]{43}$/.test(res.result))
          return result({title:'当前二维码无效',hint:'请扫描活动现场展示的动态二维码。',retry:true})
        wx.showLoading({title:'正在验证签到信息，请稍候',mask:true})
        loading=true
        let data, error
        try { data=await api.scan(res.result,id) } catch (e) { error=e }
        if (!valid()) return
        const activityId=data ? data.activityId : id
        let record
        if (activityId) {
          try { record=(await mine([activityId]))[activityId] } catch (_) { /* 只读确认失败，不重发 */ }
        }
        if (data) {
          const out=data.type==='CHECK_OUT'
          return result({title:out?'签退成功':'签到成功',success:true,record,activityId,
            name:data.activityName,time:format.fullDateTime(data.time),
            hint:data.needsCheckout?'本活动需要签退，请在活动结束时再次扫码。':'已满足出勤要求'})
        }
        if (error && (error.code===400 || error.code===600 || error.code===403)) {
          return result({title:'扫码未办理',hint:error.message,record,activityId,retry:true})
        }
        result({title:'结果暂时无法确认',hint:'网络或服务异常，请核对最新活动记录，系统不会自动重复提交。',record,activityId})
      } finally {
        busy=false
        if (loading) wx.hideLoading()
      }
    }
  })
}

// 仅刷新当前可见页面。合并列表请求，页面切换时丢弃旧响应。
function attach(options, field) {
  options.data.attendanceRows={}
  options.data.attendanceInfo=null
  const show=options.onShow, hide=options.onHide, unload=options.onUnload
  options.scanAttendance=scan
  options.refreshAttendance=async function () {
    if (!this.scanVisible || !student() || this.scanAccount!==storage.getToken()) return
    const token=storage.getToken()
    const ids=field ? (this.data[field] || []).map(r=>r.activityId) : [this.data.activityId]
    const seq=this.scanSeq=(this.scanSeq||0)+1
    try {
      const rows=await mine(ids)
      if (seq===this.scanSeq && this.scanVisible && token===storage.getToken())
        this.setData({attendanceRows:rows, attendanceInfo:rows[ids[0]]||null})
    } catch (_) {
      if (seq===this.scanSeq && this.scanVisible) this.setData({attendanceRows:{},attendanceInfo:null})
    }
  }
  function stop() {
    this.scanVisible=false
    clearInterval(this.scanInterval)
    this.scanSeq=(this.scanSeq||0)+1
  }
  options.onShow=function () {
    stop.call(this)
    if (this.scanAccount && this.scanAccount!==storage.getToken()) {
      this.setData({attendanceRows:{},attendanceInfo:null,list:[],upcomingDisplay:[],upcomingList:[],detail:null})
      return wx.reLaunch({url:'/pages/home/index'})
    }
    this.scanAccount=storage.getToken()
    this.scanVisible=true
    const ret=show && show.call(this)
    if (student()) {
      if (!field || (this.data[field] || []).length) this.refreshAttendance()
      this.scanInterval=setInterval(()=>this.refreshAttendance(),20000)
    }
    return ret
  }
  options.onHide=function(){stop.call(this); if(hide) hide.call(this)}
  options.onUnload=function(){stop.call(this); if(unload) unload.call(this)}
  return options
}
module.exports={attach,scan,mine}

