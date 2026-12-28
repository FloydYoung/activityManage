<script setup>
import {ref,computed,onMounted,onBeforeUnmount} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {ElMessage} from 'element-plus'
import {useUserStore} from '@/stores/user'
import {hasPermission,customPages} from '@/permissions/custom'
import {downloadExcel} from '@/utils/exportExcel'
import {statusName} from '@/constants/activity'
import {analyzeActivityFeedback} from '@/api/ai'
import request from '@/utils/request'

import VenueTools from './VenueTools.vue'
import Materials from './Materials.vue'
const route=useRoute(),router=useRouter(),store=useUserStore(),f=route.meta.feature
const can=code=>hasPermission(store,code)
const related=['participation','registration','attendance','amendment','execution','lifecycle','feedback']
const targets=customPages.filter(p=>related.includes(p.feature)&&can(p.permission))
const perActivity=related.includes(f)
const endpoint={student:'/scoped/students',alert:'/scoped/alerts',types:'/scoped/statistics/types',activity:'/activity/page',application:'/scoped/applications',venue:'/scoped/venues',statistics:'/scoped/statistics',organizations:'/scoped/statistics/organizations',booking:'/scoped/bookings'}
const fields={
 student:{real_name:'姓名',studentSuffix:'学号末四位',major_name:'专业',grade_name:'年级',class_name:'班级'},
 profile:{activity_name:'活动',start_time:'开始时间',check_time:'签到',checkout_time:'签退',completed:'有效参与'},
 plan:{revision:'版本',plan:'实施方案'},
 alert:{activity_id:'活动编号',exception_title:'异常',severity:'等级',alert_status:'状态',first_detected_time:'首次发现'},
 events:{action:'处理动作',created:'处理时间'},
 participation:{registered:'报名人数',attended:'签到人数',checkedOut:'签退人数',effective:'有效参与人数'},
 sessions:{kind:'场次',starts_at:'开始',ends_at:'计划结束',closed_at:'关闭时间'},
 receipts:{revision:'变更版本',recipients:'受影响学生',sent:'已通知',readers:'已读',acknowledged:'已确认（如需）'},
 usage:{name:'场地',booking_status:'预约状态',total:'历史次数',lastEnd:'最近结束'},
 
 activity:{activityName:'活动名称',hostOrganizationName:'主办组织',typeName:'活动类型',startTime:'开始时间',endTime:'结束时间',status:'状态'},
 application:{application_no:'申请编号',title:'申请名称',revision:'版本',submit_time:'提交时间',application_status:'状态'},
 history:{application_version:'版本',node_name:'审批节点',node_status:'节点状态',action:'处理',process_time:'办理时间'},
 amendment:{id:'变更编号',kind:'变更类型',stage:'进度',submitted:'提交时间'},
 registration:{real_name:'姓名',studentSuffix:'学号末四位',source_type:'报名方式'},
 attendance:{real_name:'姓名',studentSuffix:'学号末四位',source_type:'报名方式',check_time:'签到时间',checkout_time:'签退时间'},
 operations:{registration_id:'报名编号',action:'操作',operated_at:'操作时间'},
 execution:{revision:'版本',action:'执行事项',stage:'阶段',created:'记录时间',deadline:'截止时间'},
 lifecycle:{activity_name:'活动',application_status:'立项',prepared:'筹备确认',status:'活动状态',executionStage:'执行验收',archived:'归档时间'},
 venue:{name:'场地',campus:'校区',category:'类型',capacity:'容量',address:'位置',opening_time:'开放',closing_time:'关闭'},
 calendar:{startTime:'占用开始',endTime:'占用结束'},
 booking:{id:'预约编号',venue_id:'场地编号',start_time:'开始',end_time:'结束',booking_status:'预约状态'},
 feedback:{rating:'评分',content:'评价内容',create_time:'评价时间'},
 statistics:{bucket:'年度',activities:'活动数',registered:'报名人次',attended:'签到人次',checkedOut:'签退人次',effective:'有效参与人次'}
}
fields.types={...fields.statistics,bucket:'活动类型'}
fields.organizations={...fields.statistics,bucket:'组织编号'}
const translations={CHECK_IN:'签到',CHECK_OUT:'签退',APPROVED:'已通过',RETURNED:'退回补充',PENDING:'待处理',PENDING_APPROVAL:'审批中',DRAFT:'草稿',REJECTED:'已驳回',WITHDRAWN:'已撤回',CONFIRMED:'已确认',CANCELLED:'已取消',COMPLETED:'已完成',FORCED:'强制参与',VOLUNTARY:'自愿报名',SELF:'自愿报名',MAJOR:'重大变更',GENERAL:'一般变更',SUMMARY:'总结',RETURN:'退回补充',RESUBMIT:'重新提交',EXECUTE:'执行',ACCEPT:'验收',APPROVE:'通过'}
function show(v,k){
 if(k==='acknowledged'&&v==null)return '无需确认'
 if(v==null||v==='')return '未记录'
 if(k==='status')return statusName(v)
 if(/^\d{4}-\d\d-\d\d[T ]/.test(String(v)))return String(v).slice(0,16).replace('T',' ')
 return ['action','stage','executionStage','source_type','kind'].includes(k)||k.endsWith('_status')?translations[v]||v:v
}
const rows=ref([]),choices=ref([]),selected=ref(),mode=ref(f),keyword=ref(''),page=ref(1),total=ref(0)
const busy=ref(false),error=ref(''),stats=ref(),analysis=ref(),detail=ref(),panel=ref(''),editing=ref(false),sending=ref(false)
const url=computed(()=>endpoint[mode.value]||'/scoped/'+selected.value+'/'+(f==='registration'?'registrations':f==='amendment'?'amendments':f))
const params=computed(()=>({page:page.value,pageNum:page.value,pageSize:30,keyword:keyword.value.trim()}))
let serial=0,searchId=0
onBeforeUnmount(()=>{serial++;searchId++})
async function find(keyword='',id){
 const n=++searchId
 try{
  const list=await request.get('/scoped/choices',{params:{feature:f,keyword,id}})
  if(n===searchId)choices.value=list
 }catch{if(n===searchId)error.value='活动选项加载失败'}
}
async function load(reset=true){
 const n=++serial
 editing.value=false
 if(reset)page.value=1
 rows.value=[];stats.value=analysis.value=detail.value=null;error.value=''
 if(reset)total.value=0
 if(perActivity&&!selected.value)return
 busy.value=true
 try{
  const data=await request.get(url.value,{params:params.value})
  if(n!==serial)return
  rows.value=data.rows||data;
  if(['statistics','participation'].includes(f)){
   fields[mode.value].rate='有效参与率'
   rows.value.forEach(r=>r.rate=r.registered?(100*r.effective/r.registered).toFixed(1)+'%':'—')
  }
  total.value=data.total||0
  if(f==='attendance'){
   const s=await request.get('/activity/'+selected.value+'/attendance/stats')
   if(n===serial)stats.value=s
  }
 }catch(e){if(n===serial)error.value=e.message}
 finally{if(n===serial)busy.value=false}
}
async function init(){
 if(perActivity){
  const id=Number(route.query.id)||undefined
  await find('',id)
  if(!choices.value.length){if(id)error.value='当前活动不在此功能的授权范围，请重新搜索';return}
  selected.value=choices.value[0].id
 }
 await load()
}
onMounted(init)
async function run(task){
 if(sending.value)return
 sending.value=true
 try{await task()}catch(e){if(e.code!=='ERR_CANCELED')error.value=e.message}
 finally{sending.value=false}
}
function inspect(row){
 run(async()=>{
  editing.value=false
  panel.value=f
  detail.value=f==='activity'?await request.get('/activity/'+row.id):row
 })
}
function extra(kind,path){
 run(async()=>{const data=await request.get('/scoped/'+path);panel.value=kind;detail.value=data})
}
function save(){
 run(async()=>{
  const d=detail.value
  if(!d.activityName.trim())return ElMessage.warning('请填写活动名称')
  const keys=['activityName','description','location','typeId','startTime','endTime','signupStartTime','signupEndTime','maxParticipants','interestTagIds']
  await request.put('/activity/'+d.id,Object.fromEntries(keys.map(k=>[k,d[k]])))
  ElMessage.success('草稿已更新')
  await load(false)
 })
}
function excel(){
 run(async()=>downloadExcel(await request.get(f==='activity'?'/activity/export':f==='statistics'?'/scoped/statistics/export':url.value+'/export',{responseType:'blob',params:params.value}),route.meta.title+'.xlsx'))
}
const tableActions=computed(()=>['activity','application','venue','student','alert','execution'].includes(mode.value))
const detailFields=computed(()=>({...fields[panel.value],...(panel.value==='execution'?{phase:'阶段',content:'执行内容',outcomes:'成果',improvement:'改进建议'}:panel.value==='venue'?{building:'楼宇',floor:'楼层',facilities:'设施',description:'说明'}:{}),...(panel.value==='activity'?{location:'地点',description:'简介',maxParticipants:'名额',signupStartTime:'报名开始',signupEndTime:'报名结束'}:panel.value==='application'?{activity_location:'地点',estimated_start_time:'预计开始',estimated_end_time:'预计结束'}:{})}))
</script>
<template>
<el-card shadow="never" v-loading="busy || sending">
 <h2>{{route.meta.title}}</h2>
 <div class="tools">
  <el-select v-if="perActivity" v-model="selected" filterable remote :remote-method="text=>find(text)" @change="load()" :disabled="sending" placeholder="搜索授权活动" style="width:320px">
   <el-option v-for="c in choices" :key="c.id" :value="c.id" :label="c.title"/>
  </el-select>
  <template v-if="['application','activity','student'].includes(f)">
   <el-input v-model="keyword" :placeholder="f==='student'?'姓名、专业、年级或班级':'按名称搜索'"  clearable style="width:240px" @keyup.enter="load()" @clear="load()"/>
   <el-button type="primary" @click="load()">查询</el-button>
  </template>
  <el-radio-group v-if="f==='venue'&&can('venue:booking')" v-model="mode" @change="load()"><el-radio-button value="venue">场地</el-radio-button><el-radio-button value="booking">预约记录</el-radio-button></el-radio-group>
  <el-radio-group v-if="f==='statistics'" v-model="mode" @change="load()"><el-radio-button value="statistics">年度趋势</el-radio-button><el-radio-button value="types">活动类型</el-radio-button><el-radio-button v-if="can('statistics:organization')" value="organizations">组织对比</el-radio-button></el-radio-group>
  <VenueTools v-if="f==='venue'&&['create','update','disable','block'].some(k=>can('venue:'+k))" :can="can" @changed="load()"/>
  <el-button v-if="f==='venue'&&can('venue:usage')" @click="extra('usage','venues/usage')">使用统计</el-button>
  <el-button v-if="selected&&f==='attendance'&&can('attendance:sessions')" @click="extra('sessions',selected+'/sessions')">场次历史</el-button>
  <el-button v-if="selected&&f==='amendment'&&can('amendment:receipts')" @click="extra('receipts',selected+'/receipts')">通知统计</el-button>
  <el-button @click="selected||!perActivity?load(false):init()">刷新</el-button>
  <el-button v-if="can(f+':export')&&rows.length" :loading="sending" @click="excel">{{f==='student'?'导出授权班级汇总':f==='statistics'?'导出年度统计':'导出 Excel'}}</el-button>
  <el-button v-if="selected&&f==='attendance'&&can('attendance:history')" @click="extra('operations',selected+'/attendance/history')">操作历史</el-button>
  <el-button v-if="f==='feedback'&&rows.length&&can('feedback:analyze')" :loading="sending" @click="run(async()=>analysis=(await analyzeActivityFeedback(selected)).analysis)">AI 评价分析</el-button>
 </div>
 <el-alert v-if="error" :title="error" type="warning" @close="error=''"/>
 <el-alert v-if="stats" :closable="false" :title="'有效报名 '+stats.registered+'　已签到 '+stats.signed+'　未签到 '+stats.unsigned+'　有效参与 '+stats.completed"/>
 <el-alert v-if="analysis" :title="analysis.overallSummary" :description="analysis.improvementSuggestions?.join('；')"/>
 <Materials v-if="selected&&f==='execution'&&!error&&!busy" :key="selected" :id="selected" :can="can" @changed="load()"/>
 <el-table :data="rows"  stripe empty-text="当前范围内暂无记录">
  <el-table-column v-for="(label,k) in fields[mode]" :key="k" :label="label" min-width="130" show-overflow-tooltip><template #default="{row}">{{show(row[k],k)}}</template></el-table-column>
  <el-table-column v-if="tableActions" label="操作" fixed="right" width="215">
   <template #default="{row}">
    <el-button link type="primary" @click="inspect(row)">详情</el-button>
    <el-button v-if="f==='student'&&can('student:profile')" link type="primary" @click="extra('profile','students/'+row.id)">活动记录</el-button>
    <el-button v-if="f==='alert'&&can('alert:history')" link type="primary" @click="extra('events','alerts/'+row.id)">处理历史</el-button>
    <el-button v-if="f==='application'&&can('application:plan')" link type="primary" @click="extra('plan','applications/'+row.id+'/plan')">实施方案</el-button>
    <el-button v-if="f==='application'&&can('application:history')" link type="primary" @click="extra('history','applications/'+row.id+'/history')">审批历史</el-button>
    <el-button v-if="f==='venue'&&can('venue:calendar')" link type="primary" @click="extra('calendar','venues/'+row.id+'/calendar')">场地日历</el-button>
   </template>
  </el-table-column>
 </el-table>
 <el-pagination v-if="total>30" v-model:current-page="page" :page-size="30" :total="total" layout="total, prev, pager, next" @change="load(false)"/>
 <el-drawer :model-value="!!detail" @close="detail=null" size="min(680px,95vw)" :title="({profile:'活动参与记录',usage:'历史使用统计',events:'处理记录',sessions:'签到场次历史',receipts:'变更通知统计',plan:'实施方案',history:'审批历史',calendar:'场地占用时段',operations:'考勤操作历史'})[panel]||route.meta.title+'详情'">
  <el-alert v-if="panel==='profile'&&Array.isArray(detail)" :closable="false"
   :title="'授权范围内报名 '+detail.length+' 次，签到 '+detail.filter(r=>r.check_time).length+' 次，有效参与 '+detail.filter(r=>r.completed==='是').length+' 次'"/>
  <el-table v-if="Array.isArray(detail)" :data="detail" empty-text="暂无记录">
   <el-table-column v-for="(label,k) in fields[panel]" :key="k" :label="label"><template #default="{row}">{{show(row[k],k)}}</template></el-table-column>
  </el-table>
  <template v-else-if="detail">
   <el-descriptions :column="1" border><el-descriptions-item v-for="(label,k) in detailFields" :key="k" :label="label">{{show(detail[k],k)}}</el-descriptions-item></el-descriptions>
   <div v-if="panel==='activity'" class="tools">
    <el-button v-for="p in targets" :key="p.path" link type="primary" @click="router.push({path:p.path,query:{id:detail.id}})">{{p.title}}</el-button>
    <el-button v-if="detail.editable&&can('activity:update')" type="primary" @click="editing=true">编辑草稿</el-button>
   </div>
   <el-form v-if="editing&&detail.editable&&can('activity:update')" label-position="top">
    <el-form-item label="活动名称" required><el-input v-model="detail.activityName"/></el-form-item>
    <el-form-item label="简介"><el-input v-model="detail.description" type="textarea" autosize/></el-form-item>
    <el-button type="primary" :loading="sending" @click="save">保存</el-button>
   </el-form>
  </template>
 </el-drawer>
</el-card>
</template>
<style scoped>
h2{margin:0;color:#254466;font-size:20px}.tools{display:flex;align-items:center;gap:12px;flex-wrap:wrap;margin:18px 0}.tools .el-button{margin:0}.el-pagination{margin-top:18px}.el-alert{margin-bottom:14px}
</style>
