<template>
 <main v-loading="loading">
  <h2>{{finance ? '经费执行分析' : '活动质量分析'}}</h2>
  <el-card shadow="never">
   <div class="filters">
    <el-select v-model="filters.year" clearable placeholder="年度"><el-option v-for="y in options.years" :key="y" :value="y"/></el-select>
    <el-select v-for="(name,key) in {type:'活动类型',host:'主办组织'}" :key="key" v-model="filters[key]" clearable filterable :placeholder="name">
     <el-option v-for="(v,k) in options[key+'s']" :key="k" :value="Number(k)" :label="v"/>
    </el-select>
    <el-select v-model="filters.status" clearable placeholder="活动状态"><el-option v-for="s in [0,1,2,3,4,5,6]" :key="s" :value="s" :label="statusName(s)"/></el-select>
    <el-select v-model="filters.quality" clearable placeholder="质量状态"><el-option v-for="s in levels" :key="s" :value="s"/></el-select>
    <el-button @click="reset">重置</el-button>
   </div>
   <div class="overview">
    <span>活动总数 <b>{{data.total}}</b></span>
    <span>优秀 <b>{{sum(2)}}</b></span>
    <span>需关注或存在问题 <b>{{sum(1)}}</b></span>
   </div>
   <el-radio-group v-model="group">
    <el-radio-button v-for="(v,k) in comparisons" :key="k" :label="k" :value="k">{{v}}</el-radio-button>
   </el-radio-group>
   <p>按活动开始年度、主办组织统计，含已取消活动。蓝条表示活动数，橙色部分为需关注或存在问题的活动。无对应学院、系的活动不参与该项对比。</p>
   <div class="plot">
    <div class="bar" v-for="(v,k) in groups" :key="k">
     <span>{{k}}</span><div><div class="blue" :style="{width:100*v[0]/maximum+'%'}"><div class="orange" :style="{width:100*v[1]/v[0]+'%'}"/></div></div>
     <span>{{v[0]}} 场 · 关注或问题 {{v[1]}} 场</span>
    </div>
    <el-empty v-if="!Object.keys(groups).length" description="暂无可对比数据" :image-size="48"/>
   </div>
  </el-card>
  <el-card shadow="never">
   <el-table :data="data.rows" stripe empty-text="当前范围暂无活动">
    <el-table-column prop="title" label="活动" min-width="170"/>
    <el-table-column prop="category" label="类型"/>
    <el-table-column prop="host" label="主办组织" min-width="120"><template #default="{row}">{{row.host||'未补录'}}</template></el-table-column>
    <el-table-column label="状态"><template #default="{row}">{{statusName(row.status)}}</template></el-table-column>
    <el-table-column label="质量概览" width="110"><template #default="{row}"><el-tag :type="color(row.quality)">{{row.quality}}</el-tag></template></el-table-column>
    <el-table-column label="问题维度" min-width="155"><template #default="{row}">{{issues(row).join('、')||'—'}}</template></el-table-column>
    <el-table-column width="95"><template #default="{row}"><el-button link type="primary" @click="detail(row)">查看详情</el-button></template></el-table-column>
   </el-table>
   <el-pagination v-model:current-page="page" :page-size="15" :total="data.total" layout="total, prev, pager, next" @current-change="load"/>
   <p v-if="finance">仅统计当前组织财务授权范围内的经费执行情况。</p>
   <p v-else>各维度独立判断，不计算总分。概览按存在问题、需关注、正常、优秀依次提示，忽略缺失维度。全部缺失时显示数据不足。</p>
  </el-card>
  <el-drawer v-model="open" size="min(820px,96vw)" title="单场活动质量详情">
   <template v-if="item">
    <h2>{{item.title}}</h2>
    <el-button v-if="!custom||hasPermission(store,'lifecycle:view')" type="primary" plain @click="router.push(custom?'/custom/lifecycle?id='+item.id:'/activity/lifecycle/'+item.id)">{{custom?'生命周期摘要':'全生命周期档案'}}</el-button>
    <el-card v-for="(state,key) in item.states" :key="key" shadow="never">
     <h3>{{key}} <el-tag :type="color(state)">{{state}}</el-tag></h3>
     <el-descriptions :column="2" border>
      <el-descriptions-item v-for="(label,k) in columns[key]" v-show="!['checkedOut','notOut','checkoutRate'].includes(k)||item.attendanceMode==='CHECK_IN_OUT'"  :key="k" :label="label">{{display(k)}}</el-descriptions-item>
     </el-descriptions>
     <p v-if="!custom&&key==='学生满意度'">{{item.ratings?(item.feedback?'AI 反馈摘要 · '+item.feedback:'暂无已保存的 AI 摘要'):'暂无评价数据'}}</p>
     <p v-if="key==='经费执行'&&!item.fund">无已批准经费数据</p>
     <p>{{rules[key]}}</p>
     <strong v-if="issues(item).includes(key)">建议 · {{advice[key]}}</strong>
    </el-card>
    <p v-if="!item.financialAccess">当前工作空间无经费指标查看权限。</p>
   </template>
  </el-drawer>
 </main>
</template>
<script setup>
import {useUserStore} from '@/stores/user'
import {isCustomWorkspace,hasPermission} from '@/permissions/custom'
const store=useUserStore()
const custom=isCustomWorkspace(store)
const finance=useUserStore().userInfo?.workspace==='FINANCE'
import {ref,computed,watch,onMounted} from 'vue'
import {useRouter} from 'vue-router'
import {statusName} from '@/constants/activity'
import request from '@/utils/request'
const router=useRouter(),page=ref(1),filters=ref({}),loading=ref(false),open=ref(false),item=ref()
const data=ref({groups:{},total:0,rows:[]}),options=ref({}),group=ref('yr')
const comparisons={yr:'年度趋势',college:'学院对比',department:'系级对比',category:'类型对比'}
const levels=['优秀','正常','需关注','存在问题','数据不足']
const color=s=>['success','primary','warning','danger','info'][levels.indexOf(s)]
const groups=computed(()=>data.value.groups[group.value]||{})
const maximum=computed(()=>Math.max(1,...Object.values(groups.value).map(v=>v[0])))
const sum=i=>Object.values(data.value.groups.yr||{}).reduce((n,v)=>n+v[i],0)
const issues=r=>Object.keys(r.states).filter(k=>['需关注','存在问题'].includes(r.states[k]))
let seq=0
async function load(){
 const key=++seq
 loading.value=true
 try{
  const res=await request.get('/activity-quality',{params:{...filters.value,page:page.value}})
  if(key!==seq)return
  data.value=res
  if(!Object.values(filters.value).some(x=>x!=null&&x!==''))options.value=res
 }finally{if(key===seq)loading.value=false}
}
async function detail(row){
 item.value=(await request.get('/activity-quality',{params:{id:row.id}})).rows[0]
 open.value=true
}
function reset(){filters.value={}}
watch(filters,()=>{page.value=1;load()},{deep:true})
onMounted(load)
const columns={
 参与质量:{planned:'计划人数',planSource:'人数依据',registered:'有效报名',attended:'实际签到',signupRate:'报名率',attendanceRate:'签到率',checkedOut:'签退人数',notOut:'已签到未签退',checkoutRate:'签退率',effective:'有效参与',effectiveRate:'有效参与率',forced:'强制报名',voluntary:'自主报名'},
 活动完成:{plannedStages:'计划阶段',completedStages:'有结束记录',completion:'执行完成率',summaryRev:'总结版本',deviation:'实际偏差及原因'},
 学生满意度:{ratings:'有效评价',averageRating:'平均评分',satisfaction:'满意度',star5:'五星',star4:'四星',star3:'三星',star2:'二星',star1:'一星'},
 组织管理:{delays:'延期次数',majorChanges:'重大变更',cancelled:'活动取消',exceptions:'累计异常',unresolved:'未解决异常',corrections:'整改次数',overdue:'超期整改',acceptance:'验收状态'},
 活动成果:{materials:'成果材料',summaryRev:'总结版本',acceptance:'验收状态',archivedAt:'归档时间',complete:'档案结构完整'},
 经费执行:{approved:'批准预算（元）',spent:'实际采购（元）',writtenOff:'核销金额（元）',available:'可用余额（元）',executionRate:'预算执行率',over:'超预算'}
}
const scale='达到 90%、75%、60% 分别为优秀、正常、需关注，低于 60% 为存在问题。'
const rules={
 参与质量:'报名率为有效报名人数除以立项预计人数，缺失时采用有限名额。结束后按有效参与人数除以有效报名人数判断。'+scale,
 活动完成:'按立项计划阶段名称去重，同名执行记录填写结束时间视为完成。活动结束后按完成率判断。偏差来自最新总结。'+scale,
 学生满意度:'有效报名关联的四星及五星评价占全部有效评价的比例。'+scale,
 组织管理:'历史延期批次和已生效推迟开始时间的变更分别计次。整改中或超期为存在问题，取消、延期、重大变更或未解决异常需关注。无整改且通过验收为优秀，其余发布后为正常。',
 活动成果:'结束后缺材料或总结需关注。已归档快照缺少执行、报名、签到、预约、版本、单据、核销任一键为存在问题，完整且验收通过为优秀，其余为正常。',
 经费执行:'采购支出除以批准预算，核销不重复相加。可用余额扣除支出和预占。超过预算为存在问题，未超为正常，不以花完预算为目标。'
}
const advice={参与质量:'核对签到漏记和缺席原因。',活动完成:'逐项核对计划与执行阶段名称，补齐执行记录。',学生满意度:'复查低分反馈并跟进集中意见。',组织管理:'核对变更原因、异常和整改期限。',活动成果:'核对总结、成果及归档快照，已归档活动按更正流程办理。',经费执行:'核查采购单据和预算调整审批记录。'}
function display(k){
 const r=item.value,v=(r.fund||{})[k]??r[k]
 if(k==='cancelled')return r.status===5?'是':'否'
 if(k==='planSource'&&!r.planned)return '暂无计划人数'
 if(k==='summaryRev')return v?'V'+v:'未提交'
 if(k==='acceptance')return ({OPEN:'未提交',PENDING:'待验收',PASSED:'通过',RECTIFY:'整改中',ARCHIVED:'已归档'})[v]||v||'暂无记录'
 if(v==null)return '—'
 if(['complete','over'].includes(k))return Number(v)?'是':'否'
 return ['signupRate','attendanceRate','checkoutRate','effectiveRate','satisfaction','completion','executionRate'].includes(k)?v+'%':v
}
</script>
<style scoped>
.el-card{margin-bottom:16px}.filters,.overview{display:flex;gap:12px;flex-wrap:wrap}.filters .el-select{width:155px}
.overview{margin:18px 0}.overview span{flex:1;padding:18px;background:#eff5fb;color:#38536f;border-radius:8px}
b{font-size:24px;margin-left:12px}.bar{display:grid;grid-template-columns:25% 1fr 180px;align-items:center;gap:16px;margin:10px 0;font-size:14px}
.plot{max-height:230px;overflow:auto}.blue,.orange{height:12px;border-radius:4px;background:#5385bf}.orange{background:#e79b53}
p{color:#536983;font-size:13px;line-height:1.7}.el-pagination{margin-top:16px}strong{color:#a15016}
</style>
