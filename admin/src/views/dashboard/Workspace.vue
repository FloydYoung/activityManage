<template>
  <Platform v-if="store.userInfo?.workspace==='SYSTEM'"/>
  <LegacyDashboard v-else-if="student"/>
  <section v-else class="workspace" v-loading="loading">
    <header class="heading">
      <div>
        <div class="meta">{{today}}　/　{{data.currentOrganization?.orgName || store.workOrganization?.orgName || '未选择工作组织'}}</div>
        <h1>{{statistics?scopeName+'活动统计':name}}</h1>
        <div class="badges"><span>{{store.realName || store.userInfo?.username}}</span>
          <el-tag v-for="role in roles" :key="role" effect="plain">{{role}}</el-tag>
        </div>
      </div>
      <div>
        <el-button v-if="owner" @click="analytics=!analytics">{{analytics?'返回工作台':'年度统计与导出'}}</el-button>
        <el-button v-if="!analytics" :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>
    <LegacyDashboard v-if="analytics"/>
    <el-alert v-else-if="failed" type="error" title="工作台暂时无法加载，请刷新或检查当前组织权限" :closable="false"/>
    <template v-else-if="data.availableModules">
      <div v-if="!statistics" class="shortcuts" aria-label="常用操作">
        <strong>常用操作</strong>
        <el-button v-for="link in links" :key="link.title" text @click="router.push(link.path)">{{link.title}}</el-button>
      </div>

      <section v-for="block in overviews" :key="block.title" class="panel">
        <h2>{{block.title}} <small>{{block.note}}</small></h2>
        <div class="metrics">
          <div v-for="(label,k) in block.labels" :key="k">
            <span>{{label}}</span><strong>{{block.values[k]}}</strong>
          </div>
        </div>
      </section>

      <div v-if="!statistics" class="columns">
        <section class="panel">
          <div class="line"><h2>我的待办 <el-tag>{{data.todoStatistics.totalCount}}</el-tag></h2>
            <el-button link type="primary" @click="router.push('/todo')">全部待办 →</el-button>
          </div>
          <div class="meta">
            <span v-if="admin || has('FINANCE_APPROVER')">待审批 {{data.todoStatistics.approvalCount}}　</span>
            <span v-if="admin || owner || has('FINANCE_MANAGER')">待处理 {{data.todoStatistics.processCount}}　</span>
            已超期 {{data.todoStatistics.overdueCount}}
          </div>
          <el-empty v-if="!data.todos.length" description="当前没有待办" :image-size="70"/>
          <button v-for="task in data.todos" :key="task.todoId" class="record" @click="router.push(task.detailRoute)">
            <span>{{task.title}}</span><small :class="{late:task.overdue}">{{task.overdue?'已超期':task.createTime?.slice(0,10)}}</small>
          </button>
        </section>
        <section v-if="(admin || owner) && data.recentActivities" class="panel">
          <div class="line"><h2>近期活动</h2>
            <el-radio-group v-if="data.personalActivities" size="small" v-model="mine">
              <el-radio-button :value="false">管理范围</el-radio-button><el-radio-button :value="true">我的</el-radio-button>
            </el-radio-group>
          </div>
          <el-empty v-if="!recent.length" description="当前范围暂无活动" :image-size="70"/>
          <button v-for="a in recent" :key="a.id" class="record" @click="router.push('/activity/detail/'+a.id)">
            <span>{{a.name}}<small>{{a.startTime}}　{{a.host || '未分配组织'}}</small></span>
            <el-tag :type="statusTagType(a.status)" size="small">{{statusName(a.status)}}</el-tag>
          </button>
        </section>
        <section v-if="financial" class="panel">
          <h2>财务办理 <small>当前组织 · 单位为元</small></h2>
          <el-empty v-if="!financialTasks.length" description="当前没有财务办理事项" :image-size="70"/>
          <button v-for="task in financialTasks" :key="task.name" class="record" @click="router.push(task.path)">
            <span>{{task.name}} · {{task.count}} 笔</span><b>{{amount(task.amount)}}</b>
          </button>
          <small v-if="has('FINANCE_APPROVER')">预算调整按本次增减金额的绝对值合计。</small>
        </section>
      </div>

      <section v-if="!statistics && data.exceptions" class="panel">
        <div class="line">
          <h2>业务异常　<el-tag>待处理 {{data.exceptions.pending}}</el-tag> <el-tag type="danger">紧急 {{data.exceptions.urgent}}</el-tag></h2>
          <el-button link type="primary" @click="router.push('/exceptions')">异常中心 →</el-button>
        </div>
        <p v-if="!data.exceptions.rows.length" class="meta">暂无待处理或处理中的异常</p>
        <button v-for="r in data.exceptions.rows" :key="r.id" class="record" @click="router.push({path:'/exceptions',query:{id:r.id}})">
          <span :class="{late:r.severity==='URGENT'}">{{r.exception_title}} · {{r.subject}}</span>
          <small>{{r.first_detected_time}}</small>
        </button>
      </section>
      <section v-for="block in funds" :key="block.title" class="panel">
        <h2>{{block.title}} <small>单位为元</small></h2>
        <div class="metrics cash">
          <div v-for="(label,k) in block.labels" :key="k">
            <span>{{label}}</span><strong>{{k==='settledCount'?block.values[k]:amount(block.values[k])}}</strong>
          </div>
        </div>
        <small>实际支出按完成采购登记，已报销按实际核销累计。拨付、预占与核销不重复计入支出。</small>
      </section>
      <div v-if="admin && data.overview" class="columns">
        <BarList title="活动状态分布" subtitle="不含已取消活动" :items="statuses" unit="场"/>
        <BarList :title="school?'学院及其他主办单位分布':'主办组织分布'" :subtitle="school?'系级活动归入所属学院，直属和未分配活动单列':'按主办组织统计，包含直属活动'" :items="data.organizationStatistics" :max-items="data.organizationStatistics.length || 1" unit="场"/>
      </div>
      <section v-if="admin && school && data.venueStatistics" class="panel">
        <h2>校区场地使用 <small>累计已完成预约时长，不含布场与清场</small></h2>
        <el-table :data="data.venueStatistics" empty-text="暂无校区数据">
          <el-table-column prop="name" label="校区"/>
          <el-table-column prop="venues" label="场地数"/>
          <el-table-column prop="confirmed" label="已确认预约"/>
          <el-table-column prop="completed" label="已完成预约"/>
          <el-table-column prop="hours" label="使用时长（小时）"/>
        </el-table>
      </section>
    </template>
  </section>
</template>

<script setup>
import Platform from '../system/Platform.vue'
import {computed, inject, defineAsyncComponent, onMounted, ref} from 'vue'
import {useRouter,useRoute} from 'vue-router'
import {Refresh} from '@element-plus/icons-vue'
import {useUserStore} from '@/stores/user'
import {centers} from '@/permissions/roleAccess'
import {getWorkspace} from '@/api/dashboard'
import {statusName,statusTagType} from '@/constants/activity'
import BarList from '@/components/charts/BarList.vue'

const LegacyDashboard=defineAsyncComponent(()=>import('./index.vue'))
const store=useUserStore(),router=useRouter()
const route=useRoute()
const statistics=computed(()=>route.name==='OrganizationStatistics')
const data=ref({}),loading=ref(false),failed=ref(false),analytics=ref(false),mine=ref(false)
const student=computed(()=>store.roles.includes('STUDENT'))
const today=ref('')
const has=k=>data.value.availableModules?.includes(k)
const owner=computed(()=>store.userInfo?.workspace==='OWNER' && has('OWNER'))
const admin=computed(()=>has('ORGANIZATION') && store.organizationContext?.currentRoles?.includes('ADMIN'))
const school=computed(()=>store.userInfo?.workspace==='SCHOOL')
const financial=computed(()=>store.userInfo?.workspace==='FINANCE' && (has('FINANCE_MANAGER')||has('FINANCE_APPROVER')) && data.value.financeStatistics)
const roleLabels={ADMIN:'组织管理员',ACTIVITY_OWNER:'活动负责人',FINANCE_APPROVER:'财务审批人员',FINANCE_MANAGER:'财务管理人员'}
const roles=computed(()=>[...new Set([...(owner.value?['活动负责人']:[]),
  ...(data.value.currentRoles||[]).map(k=>roleLabels[k]||k)])])
const scopeName=computed(()=>data.value.currentOrganization?.orgName||'当前组织')
const name=computed(()=>centers[store.userInfo?.workspace]?.replace('中心','工作台'))
const menus=inject('workspaceMenus',ref([]))
const links=computed(()=>{
  const available=menus.value.flatMap(m=>m.children)
  const paths={
    OWNER:['/applications?view=create','/applications','/activity?view=publish','/activity','/activity?view=prepare','/execution?view=mine','/owner/funds','/owner/claim'],
    FINANCE:available.filter(p=>p.path.startsWith('/finance/')).map(p=>p.path)
  }
  const order=paths[store.userInfo?.workspace] || ['/activity','/applications','/execution','/venues','/organization-statistics','/exceptions']
  return order.map(path=>available.find(p=>p.path===path)).filter(Boolean)
})
const overviews=computed(()=>{
  const result=[]
  if(admin.value && data.value.overview)result.push({title:scopeName.value+'活动概览',note:'累计 · 主办口径，不含取消活动',values:data.value.overview,
    labels:{total:'活动总数',ongoing:'进行中',projects:'立项申请',pendingProjects:'待审批立项',audit:'待审核活动',acceptance:'待验收',rectify:'整改中',archived:'已归档'}})
  if(owner.value && data.value.personal)result.push({title:'我的活动',note:'本人负责 · 当前授权范围',values:data.value.personal,
    labels:{projects:'我的立项',pendingProjects:'待审批立项',total:'正式活动',upcoming:'未来 7 天开始',ongoing:'进行中',purchases:'待完成采购',claims:'处理中报销',summaries:'待提交总结',rectify:'待整改',archiveReady:'验收通过未归档'}})
  return result
})
const funds=computed(()=>{
  const result=[],labels={approved:'最新批准预算',paid:'实际拨付',reservedAmount:'采购预占',spent:'实际采购支出',reimbursed:'已报销（核销）',unsettled:'批准待核销',settledCount:'已结算活动数'}
  if(financial.value)result.push({title:'授权范围内的经费概览',values:financial.value,labels})
  return result
})
const financialTasks=computed(()=>{
  const result=[],f=financial.value
  if(has('FINANCE_APPROVER') && f.pending)for(const [k,name] of Object.entries({FUND_APPLICATION:'经费待审批',FUND_ADJUSTMENT:'预算调整待审批',PURCHASE:'采购待审批',REIMBURSEMENT:'报销待审批'})){
    const task=f.pending.find(t=>t.kind===k)
    result.push({name,count:task?.taskCount??0,amount:task?.amount??'0.00',path:'/finance/'+({FUND_APPLICATION:'review',FUND_ADJUSTMENT:'adjust',PURCHASE:'purchase',REIMBURSEMENT:'claim'})[k]})
  }
  if(has('FINANCE_MANAGER') && f.payable)result.push({name:'可办理核销',count:f.payable.taskCount,amount:f.payable.amount,path:'/finance/pay'})
  return result
})
const statuses=computed(()=>data.value.activityStatistics.map(s=>({...s,name:statusName(s.status)})))
const recent=computed(()=>mine.value?data.value.personalActivities:data.value.recentActivities)
function amount(value){
  const [whole,decimal='00']=String(value).split('.')
  return whole.replace(/\B(?=(\d{3})+(?!\d))/g,',')+'.'+decimal.padEnd(2,'0')
}
async function load(){
  if(loading.value)return
  loading.value=true
  failed.value=false
  today.value=new Date().toLocaleDateString('zh-CN',{year:'numeric',month:'long',day:'numeric',weekday:'long'})
  try{
    const next=await getWorkspace()
    if(!next?.availableModules?.length) throw new Error('工作空间不可用')
    data.value=next
    if(!data.value.personalActivities)mine.value=false
  }catch{data.value={};failed.value=true}
  finally{loading.value=false}
}
onMounted(()=>{if(!student.value && store.userInfo?.workspace!=='SYSTEM')load()})
</script>
<style scoped>
.workspace{display:grid;gap:18px;color:#243e5c;font-variant-numeric:tabular-nums}
.heading,.line,.shortcuts,.badges,.record{display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.heading,.line,.record{justify-content:space-between}
.heading{padding:10px 2px}
h1{font-size:25px;line-height:1.5;margin:5px 0 9px}
h2{font-size:17px;margin:0;line-height:1.7}
small,.meta{font-size:13px;color:#667b91;font-weight:400}
h2 small{margin-left:8px}
.shortcuts,.panel{background:white;border:1px solid #dfe7ef;border-radius:12px;min-width:0}
.shortcuts{padding:12px 18px;gap:6px}.shortcuts strong{font-size:14px;margin-right:8px}.shortcuts .el-button{background:#f1f6fc;border-radius:8px}.workspace{min-height:180px;align-content:start}
.shortcuts .el-button{margin:0;color:var(--brand-700)}
.panel{padding:18px 20px}
.metrics,.columns{display:grid;gap:14px;grid-template-columns:repeat(2,minmax(0,1fr))}
.metrics{grid-template-columns:repeat(auto-fit,minmax(135px,1fr));margin:16px 0 4px}
.metrics>div{background:#f3f7fc;border-radius:9px;padding:15px;color:#59728c;font-size:13px;overflow-wrap:anywhere}
.metrics strong{display:block;color:#224c78;font-size:26px;margin-top:7px}
.cash{grid-template-columns:repeat(auto-fit,minmax(180px,1fr));margin-bottom:14px}
.cash strong{font-size:19px}
.record{background:white;width:100%;padding:14px 0;border:none;border-bottom:1px solid #edf1f5;color:inherit;font:inherit;text-align:left;cursor:pointer;flex-wrap:nowrap}
.record:hover{color:#3673ae}
.record span{overflow-wrap:anywhere}
.record small{display:block;white-space:nowrap;margin-top:4px}
.late{color:#bb4343}
@media(max-width:850px){.columns{grid-template-columns:1fr}.panel{padding:14px}.metrics{gap:8px}.heading{align-items:flex-start}}
</style>
