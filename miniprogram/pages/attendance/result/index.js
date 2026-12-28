const guard=require('../../../utils/page-guard')
const scan=require('../../../utils/student-scan')
const storage=require('../../../utils/storage')
Page(guard({
  data:{result:null},
  onLoad(){
    this.account=storage.getToken()
    const channel=this.getOpenerEventChannel()
    if(channel && channel.on) channel.on('scanResult',data=>this.receiveScan(data))
  },
  onShow(){
    if(this.account!==storage.getToken()) {this.setData({result:null});this.home()}
  },
  receiveScan(result){if(this.account===storage.getToken()) this.setData({result})},
  retry:scan.scan,
  home(){wx.switchTab({url:'/pages/home/index'})},
  detail(){wx.redirectTo({url:'/pages/activity/detail/index?id='+this.data.result.activityId})},
  records(){wx.redirectTo({url:'/pages/my/activity/index'})}
}))
