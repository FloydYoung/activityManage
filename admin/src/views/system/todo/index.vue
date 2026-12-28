<template>
  <section class="todos" v-loading="loading">
    <header>
      <h2>我的待办</h2>
      <el-button @click="load" :loading="loading">刷新</el-button>
    </header>
    <div class="cards">
      <button v-for="c in cards" :key="c.key" :class="{active: selected===c.key, late:c.late}"
              :aria-pressed="selected===c.key" @click="choose(c)">
        {{c.name}}<strong>{{stats[c.key]??0}}</strong>
      </button>
    </div>
    <el-card shadow="never">
      <div class="filters">
        <el-select v-model="filters.businessType" placeholder="全部业务" clearable>
          <el-option v-for="(name,k) in types" :key="k" :value="k" :label="name"/>
        </el-select>
        <el-select v-model="filters.todoCategory" placeholder="全部分类" clearable>
          <el-option v-if="canApprove" label="待我审批" value="APPROVAL"/><el-option v-if="canProcess" label="待我处理" value="PROCESS"/>
        </el-select>
        <el-select v-model="filters.priority" placeholder="优先级" clearable>
          <el-option v-for="(name,k) in priorities" :key="k" :value="k" :label="name"/>
        </el-select>
        <el-select v-model="filters.overdue" placeholder="是否超期" clearable>
          <el-option label="已超期" :value="true"/><el-option label="未超期" :value="false"/>
        </el-select>
        <el-date-picker v-model="dates" type="daterange" start-placeholder="创建日期起" end-placeholder="创建日期止" value-format="YYYY-MM-DD"/>
        <el-input v-model="filters.keyword" clearable placeholder="活动、组织、申请人、编号或节点" @keyup.enter="load"/>
        <el-button @click="reset">重置</el-button>
      </div>
      <el-alert v-if="error" type="error" title="待办加载失败，请刷新重试" :closable="false"/>
      <el-table :data="rows" stripe empty-text="当前筛选范围内没有待办">
        <el-table-column label="待办 / 活动名称" min-width="240">
          <template #default="{row}">
            <el-button link type="primary" @click="open(row)">{{row.title}}</el-button>
            <div class="sub">{{types[row.businessType]}} · {{row.businessNo || '#'+row.businessId}}</div>
          </template>
        </el-table-column>
        <el-table-column prop="organizationName" label="主办组织" min-width="130">
          <template #default="{row}">{{row.organizationName||'未分配'}}</template>
        </el-table-column>
        <el-table-column prop="applicantName" label="申请人 / 负责人" width="130"/>
        <el-table-column prop="currentNodeName" label="当前节点" min-width="130"/>
        <el-table-column prop="createTime" label="创建时间" width="165"/>
        <el-table-column label="截止时间" width="170">
          <template #default="{row}">{{row.deadline||'—'}}<div v-if="row.overdue" class="late">已超期</div></template>
        </el-table-column>
        <el-table-column label="优先级" width="85">
          <template #default="{row}"><el-tag :type="row.overdue?'danger':row.priority==='IMPORTANT'?'warning':'info'">{{priorities[row.priority]}}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{row}"><el-button link type="primary" @click="open(row)">查看详情</el-button>
            <el-button v-if="row.activityId && store.userInfo.workspace!=='SYSTEM'" link type="primary" @click="router.push({name:'ActivityLifecycle',params:{id:row.activityId}})">全生命周期档案</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-model:current-page="page" v-model:page-size="size" :page-sizes="[10,20,50,100]"
        :total="total" layout="total, sizes, prev, pager, next"/>
    </el-card>
  </section>
</template>
<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { listTodos, todoStatistics } from '@/api/todo'

const router=useRouter()
import { useUserStore } from '@/stores/user'
const store = useUserStore()
const allTypes={AMENDMENT:'活动变更审批',AMEND_RETURN:'变更退回',OWNER_PUBLISH:'待确认发布',OWNER_PROJECT:'立项修改',OWNER_FUND:'经费修改',OWNER_PURCHASE:'采购办理',OWNER_CLAIM:'报销修改',FINANCE_CLOSE:'财务结算',ACTIVITY_APPLICATION:'立项审批',ACTIVITY_AUDIT:'活动审核',FUND_APPLICATION:'经费审批',
  FUND_ADJUSTMENT:'预算调整',PURCHASE:'采购审批',REIMBURSEMENT:'报销审批',FUND_DISBURSEMENT:'经费拨付',FUND_SETTLEMENT:'财务核销',
  ACTIVITY_SUMMARY:'活动总结',ACTIVITY_ACCEPTANCE:'成果验收',ACTIVITY_RECTIFICATION:'补充成果材料',ACTIVITY_ARCHIVE:'活动归档'}
const types = computed(() => {
  const id = store.userInfo.workspace
  const grants = store.organizationContext.currentRoles
  const keys = id === 'FINANCE' ? [
    ...(grants.includes('FINANCE_APPROVER') ? ['FUND_APPLICATION','FUND_ADJUSTMENT','PURCHASE','REIMBURSEMENT'] : []),
    ...(grants.includes('FINANCE_MANAGER') ? ['FUND_DISBURSEMENT','FUND_SETTLEMENT','FINANCE_CLOSE'] : [])
  ] : id === 'OWNER' ? ['AMEND_RETURN','OWNER_PUBLISH','OWNER_PROJECT','OWNER_FUND','OWNER_PURCHASE','OWNER_CLAIM','ACTIVITY_SUMMARY','ACTIVITY_RECTIFICATION'] :
    id === 'SYSTEM' ? ['AMENDMENT','ACTIVITY_APPLICATION'] : ['AMENDMENT','ACTIVITY_APPLICATION','ACTIVITY_ACCEPTANCE',...(id==='DEPARTMENT'?[]:['ACTIVITY_ARCHIVE']),'ACTIVITY_AUDIT']
  return Object.fromEntries(keys.map(k => [k,allTypes[k]]))
})
const priorities={NORMAL:'普通',IMPORTANT:'重要',URGENT:'紧急'}
const canApprove=computed(()=>store.userInfo.workspace==='FINANCE'
  ? store.organizationContext.currentRoles.includes('FINANCE_APPROVER') : store.userInfo.workspace!=='OWNER')
const canProcess=computed(()=>store.userInfo.workspace==='FINANCE'
  ? store.organizationContext.currentRoles.includes('FINANCE_MANAGER') : !['SYSTEM','DEPARTMENT'].includes(store.userInfo.workspace))
const cards=computed(()=>[{name:'全部待办',key:'totalCount'},{name:'待我审批',key:'approvalCount',category:'APPROVAL'},
  {name:'待我处理',key:'processCount',category:'PROCESS'},{name:'已超期',key:'overdueCount',late:true}].filter(c=>c.category==='APPROVAL'?canApprove.value:c.category==='PROCESS'?canProcess.value:true))
const filters=ref({}), dates=ref([]), page=ref(1), size=ref(20)
const stats=ref({}),rows=ref([]),loading=ref(false),error=ref(false)
const selected=computed(()=>cards.value.find(c=>c.category===filters.value.todoCategory && c.late===filters.value.overdue)?.key)
function choose(c){
  filters.value={...filters.value,todoCategory:c.category,overdue:c.late}
}
function reset(){filters.value={};dates.value=[]}
function open(row){
  const url=row.detailRoute
  if(!url || !url.startsWith('/') || !router.resolve(url).matched.length)
    return ElMessage.warning('该事项暂无可用的详情入口')
  router.push(url)
}
let serial=0,timer
async function load(){
  clearTimeout(timer)
  const ticket=++serial
  loading.value=true
  error.value=false
  const {todoCategory,overdue,...base}=filters.value
  base.fromDate=dates.value?.[0]
  base.toDate=dates.value?.[1]
  try{
    // 卡片保留公共筛选范围，分类与超期作为可切换的子集。
    const [result,overview]=await Promise.all([
      listTodos({...base,todoCategory,overdue,pageNum:page.value,pageSize:size.value}),
      todoCategory||typeof overdue==='boolean'?todoStatistics(base):null
    ])
    if(ticket!==serial)return
    if(page.value>1 && !result.rows.length){page.value=1;return}
    rows.value=result.rows
    stats.value=overview||result.statistics
    total.value=result.total
  }catch{
    if(ticket===serial){error.value=true;rows.value=[];stats.value={};total.value=0}
  }finally{if(ticket===serial)loading.value=false}
}
const total=ref(0)
function schedule(){serial++;clearTimeout(timer);timer=setTimeout(load,220)}
watch([filters,dates,size],()=>{page.value=1;schedule()},{deep:true})
watch(page,schedule)
onMounted(load)
onUnmounted(()=>{serial++;clearTimeout(timer)})
</script>
<style scoped>
header,.filters{display:flex;gap:12px;align-items:center;flex-wrap:wrap;margin-bottom:16px}
header{justify-content:space-between}
h2{margin:0;color:#253f60}
.cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:16px;margin-bottom:20px}
.cards button{background:white;border:1px solid #dce5ef;border-radius:10px;padding:16px 20px;color:#48627f;text-align:left;cursor:pointer}
.cards button.active,.cards button:hover{border-color:#477cb7;background:#eff6ff}
.cards strong{display:block;font-size:27px;margin-top:8px;font-variant-numeric:tabular-nums}
.late,.cards button.late{color:#b84942}
.filters .el-select{width:145px}
.filters .el-input{width:270px}
.sub{font-size:12px;color:#6c7e94}
.el-pagination{margin-top:18px;justify-content:flex-end;flex-wrap:wrap}
@media(max-width:760px){.cards{grid-template-columns:repeat(2,1fr)}}
</style>
