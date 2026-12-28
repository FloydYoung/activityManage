<template>
 <main class="alerts" v-loading="loading">
  <el-card v-if="admin"><h2>异常提醒设置</h2><el-button type="primary" @click="settings">扫描与配置</el-button></el-card>
  <template v-else>
  <div class="heading">
   <div><h2>业务异常</h2><small>仅显示当前工作组织和账号有权查看的记录。每 30 分钟自动扫描。</small></div>
   <div><el-button @click="load">刷新</el-button></div>
  </div>
  <div class="cards">
   <div v-for="(label,key) in metrics" :key="key"><span>{{label}}</span><strong :class="{hot:key==='urgent'}">{{data[key]??0}}</strong></div>
  </div>
  <el-card shadow="never">
   <div class="filters">
    <el-select v-model="q.businessType" clearable placeholder="业务类型">
     <el-option v-for="(v,k) in types" :key="k" :label="v" :value="k"/>
    </el-select>
    <el-select v-model="q.severity" clearable placeholder="异常级别">
     <el-option v-for="(v,k) in levels" :key="k" :label="v" :value="k"/>
    </el-select>
    <el-select v-model="q.organizationId" clearable filterable placeholder="所属组织">
     <el-option v-for="o in data.organizations" :key="o.id" :value="o.id" :label="o.org_name"/>
    </el-select>
    <el-select v-model="q.status" clearable placeholder="处理状态">
     <el-option v-for="(v,k) in states" :key="k" :value="k" :label="v"/>
    </el-select>
    <el-input v-model="q.keyword" clearable placeholder="活动、异常、人员、组织或编号"/>
    <el-button @click="q={}">重置</el-button>
   </div>
   <el-alert v-if="failed" type="error" :closable="false" title="异常查询失败，请刷新重试"/>
   <el-table :data="data.rows" stripe empty-text="当前范围没有匹配的异常">
    <el-table-column label="异常 / 活动" min-width="220">
     <template #default="{row}"><el-button link type="primary" @click="show(row.id)">{{row.exception_title}}</el-button><div>{{row.subject}}</div></template>
    </el-table-column>
    <el-table-column label="业务" width="115"><template #default="{row}">{{types[row.business_type]}}</template></el-table-column>
    <el-table-column label="级别" width="90"><template #default="{row}"><el-tag :type="tone[row.severity]">{{levels[row.severity]}}</el-tag></template></el-table-column>
    <el-table-column prop="org_name" label="组织" min-width="120"/>
    <el-table-column prop="responsible" label="相关负责人" width="110"/>
    <el-table-column prop="first_detected_time" label="本次发现" width="170"/>
    <el-table-column prop="last_detected_time" label="最近检测" width="170"/>
    <el-table-column label="状态" width="100"><template #default="{row}">{{states[row.status]}}</template></el-table-column>
    <el-table-column fixed="right" width="90" label="操作"><template #default="{row}"><el-button link type="primary" @click="show(row.id)">查看详情</el-button></template></el-table-column>
   </el-table>
   <el-pagination v-model:current-page="page" v-model:page-size="size" :total="data.total||0" :page-sizes="[10,20,50,100]" layout="total,sizes,prev,pager,next"/>
  </el-card>

  <el-drawer v-model="visible" title="异常详情" size="min(640px,96vw)" destroy-on-close>
   <template v-if="d">
    <h2>{{d.exception_title}}　<el-tag :type="tone[d.severity]">{{levels[d.severity]}}</el-tag></h2>
    <p>{{d.exception_description}}</p>
    <el-descriptions border :column="1">
     <el-descriptions-item label="关联业务">{{types[d.business_type]}} #{{d.business_id}} · {{d.subject}}</el-descriptions-item>
     <el-descriptions-item label="所属组织">{{d.org_name||'未分配'}}</el-descriptions-item>
     <el-descriptions-item label="相关负责人">{{d.responsible||'—'}}</el-descriptions-item>
     <el-descriptions-item label="本次发现">{{d.first_detected_time}}</el-descriptions-item>
     <el-descriptions-item label="最近检测">{{d.last_detected_time}}</el-descriptions-item>
     <el-descriptions-item v-if="d.deadline" label="业务期限或提醒时间">{{d.deadline}}</el-descriptions-item>
     <el-descriptions-item label="处理状态">{{states[d.status]}} · {{d.present?'上次扫描仍符合条件':'已恢复'}}</el-descriptions-item>
    </el-descriptions>
    <p><el-button type="primary" plain @click="jump">查看关联业务</el-button></p>
    <template v-if="['PENDING','PROCESSING'].includes(d.status)">
     <el-alert title="处理仅记录跟进情况，不会审批、核销或修改原业务。解决或忽略后，在同一条件持续期间不重复提醒。" :closable="false"/>
     <el-radio-group v-model="action">
      <el-radio value="PROCESSING">处理中</el-radio><el-radio value="RESOLVED">已解决</el-radio><el-radio value="IGNORED">忽略</el-radio>
     </el-radio-group>
     <el-input type="textarea" v-model="remark" :rows="3" placeholder="填写处理说明或忽略原因" maxlength="500" show-word-limit/>
     <p><el-button type="primary" :loading="busy" :disabled="!remark.trim()" @click="handle">保存处理记录</el-button></p>
    </template>
    <h3>处理历史</h3>
    <el-timeline>
     <el-timeline-item v-for="(h,i) in d.history" :key="i" :timestamp="h.created" placement="top">
      <strong>{{events[h.action]}} · {{h.actor||'系统'}}</strong><p>{{h.remark}}</p>
     </el-timeline-item>
    </el-timeline>
   </template>
  </el-drawer>

  </template>
  <el-dialog v-if="admin" v-model="configOpen" width="min(610px,96vw)" title="扫描与提醒设置">
   <el-form label-position="top">
    <el-form-item label="审批提醒时长（小时，留空不判定超时）">
     <el-input-number v-model="config.approvalHours" :min="1" :max="87600" :precision="0" placeholder="关闭"/>
     <el-button link @click="config.approvalHours=null">关闭审批超时提醒</el-button>
    </el-form-item>
    <el-form-item label="场地确认及整改提前提醒（小时）"><el-input-number v-model="config.leadHours" :precision="0" :min="1" :max="87600"/></el-form-item>
    <el-form-item label="预算占用预警比例（%）"><el-input-number v-model="config.budgetPercent" :min="1" :max="100" :precision="0"/></el-form-item>
    <el-form-item label="达到归档条件后提醒（小时）"><el-input-number v-model="config.archiveHours" :precision="0" :min="1" :max="87600"/></el-form-item>
    <el-button type="primary" :loading="busy" @click="save">保存配置</el-button>
    <el-divider/>
    <el-form-item label="手动扫描范围（使用已保存配置）">
     <el-select clearable v-model="code" placeholder="全部异常类型">
      <el-option v-for="r in config.rules" :key="r.code" :value="r.code" :label="r.title"/>
     </el-select>
    </el-form-item>
    <el-button type="primary" :loading="busy" @click="scan">立即扫描</el-button>
   </el-form>
  </el-dialog>
 </main>
</template>
<script setup>
import {ref,computed,onMounted,onUnmounted,watch} from 'vue'
import {useUserStore} from '@/stores/user'
import {useRouter,useRoute} from 'vue-router'
import {ElMessage} from 'element-plus'
import * as api from '@/api/exception'

const router=useRouter(),route=useRoute(),store=useUserStore()
const admin=computed(()=>store.userInfo.workspace==='SYSTEM')
const metrics={total:'筛选结果',pending:'待处理',processing:'处理中',urgent:'未关闭的紧急异常'}
const types={ACTIVITY_APPLICATION:'活动立项',ACTIVITY_AUDIT:'活动审核',FUND_APPLICATION:'经费审批',FUND_ADJUSTMENT:'预算调整',
 PURCHASE:'采购审批',REIMBURSEMENT:'报销审批',ACTIVITY_ACCEPTANCE:'活动验收',VENUE:'场地预约',BUDGET:'预算控制',
 FUND_SETTLEMENT:'财务核销',ACTIVITY_SUMMARY:'活动总结',ACTIVITY_RECTIFICATION:'活动整改',ACTIVITY_ARCHIVE:'综合归档'}
const levels={NORMAL:'普通',IMPORTANT:'重要',URGENT:'紧急'},tone={NORMAL:'info',IMPORTANT:'warning',URGENT:'danger'}
const states={PENDING:'待处理',PROCESSING:'处理中',RESOLVED:'已解决',IGNORED:'已忽略'}
const events={...states,DETECTED:'发现异常',ESCALATED:'级别升级',RECOVERED:'业务恢复'}
const data=ref({}),q=ref({}),page=ref(1),size=ref(20),loading=ref(false),failed=ref(false)
const visible=ref(false),d=ref(null),action=ref('PROCESSING'),remark=ref(''),busy=ref(false)
const configOpen=ref(false),config=ref({}),code=ref()
let timer,serial=0
async function load(){
 clearTimeout(timer)
 const ticket=++serial
 loading.value=true;failed.value=false
 try{
  const result=await api.list({...q.value,pageNum:page.value,pageSize:size.value})
  if(ticket!==serial)return
  if(!result.rows.length&&page.value>1){page.value=1;return}
  data.value=result
 }catch{if(ticket===serial){failed.value=true;data.value={}}}
 finally{if(ticket===serial)loading.value=false}
}
function schedule(){serial++;clearTimeout(timer);timer=setTimeout(load,230)}
watch([q,size],()=>{page.value=1;schedule()},{deep:true})
watch(page,schedule)
async function show(id){
 d.value=await api.detail(id)
 action.value='PROCESSING';remark.value='';visible.value=true
}
async function handle(){
 busy.value=true
 try{
  await api.handle(d.value.id,{revision:d.value.revision,status:action.value,remark:remark.value.trim()})
  ElMessage.success('处理记录已保存')
  await Promise.all([show(d.value.id),load()])
 }finally{busy.value=false}
}
function jump(){
 const r=d.value,k=r.business_type
 if(k==='ACTIVITY_APPLICATION')return router.push({path:'/applications',query:{applicationId:r.business_id}})
 if(k==='ACTIVITY_AUDIT')return router.push('/activity/detail/'+r.activity_id)
 if(k==='VENUE')return router.push('/activity/lifecycle/'+r.activity_id)
 if(['BUDGET','FUND_APPLICATION','FUND_ADJUSTMENT'].includes(k))return router.push({path:'/funds',query:{id:r.fund_id}})
 if(['PURCHASE','REIMBURSEMENT','FUND_SETTLEMENT'].includes(k))return router.push({path:'/expenses',query:{id:r.fund_id,doc:r.business_id}})
 return router.push({path:'/execution',query:{id:r.activity_id}})
}
async function settings(){config.value=await api.config();code.value=null;configOpen.value=true}
async function save(){
 busy.value=true
 try{
  const {approvalHours,leadHours,budgetPercent,archiveHours}=config.value
  await api.save({approvalHours:approvalHours||null,leadHours,budgetPercent,archiveHours})
  ElMessage.success('配置已保存，下次扫描生效')
 }finally{busy.value=false}
}
async function scan(){
 busy.value=true
 try{
  const n=await api.scan(code.value)
  ElMessage.success('扫描完成，匹配 '+n+' 条业务记录')
  configOpen.value=false
 }finally{busy.value=false}
}
onMounted(()=>{if(admin.value)return;load();if(route.query.id)show(route.query.id)})
onUnmounted(()=>{serial++;clearTimeout(timer)})
</script>
<style scoped>
.alerts{color:#284768}
.heading,.filters{display:flex;gap:12px;align-items:center;flex-wrap:wrap;margin-bottom:16px}
.heading{justify-content:space-between}
h2{margin:0 0 6px;font-size:21px}
small{color:#657b93}
.cards{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:15px;margin-bottom:18px}
.cards>div{padding:18px;background:white;border:1px solid #dce5f0;border-radius:10px}
.cards strong{display:block;font-size:26px;margin-top:8px}
.hot{color:#bd443b}
.filters .el-select{width:155px}
.filters .el-input{width:260px}
.el-pagination{justify-content:flex-end;margin-top:16px;flex-wrap:wrap}
.el-radio-group{margin:12px 0}
p{white-space:pre-wrap;overflow-wrap:anywhere}
@media(max-width:760px){.cards{grid-template-columns:repeat(2,1fr)}}
</style>
