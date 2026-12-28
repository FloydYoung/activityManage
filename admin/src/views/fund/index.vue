<template>
  <el-card shadow="never" class="funds">
    <div class="bar">
      <div><h2>{{route.meta.title}}</h2><small>按当前授权范围展示 · 金额单位为元</small></div>
      <div>
        <ApprovalRules v-if="admin" finance :types="types" :orgs="orgs"/>
        <span v-if="owner">初始预算随立项提交，已批准预算可在详情中申请调整。</span>
      </div>
    </div>
    <el-tabs v-model="tab">
      <el-tab-pane  :label="route.meta.title" name="all"/>
      <el-tab-pane v-if="review" label="待我审批" name="can_decide"/>
      <el-tab-pane v-if="review" label="我已处理" name="handled"/>
      <el-tab-pane v-if="admin || route.path==='/finance/ledger'" label="经费统计" name="stats"/>
    </el-tabs>
    <template v-if="tab==='stats'">
      <el-radio-group v-model="group">
        <el-radio-button value="college">学院及其他主办单位</el-radio-button>
        <el-radio-button value="type_name">活动类型</el-radio-button>
        <el-radio-button value="fiscal_year">申请年度</el-radio-button>
      </el-radio-group>
      <el-table :data="data.stats.filter(s=>s.group===group)" stripe>
        <el-table-column prop="name" label="分组"/>
        <el-table-column v-for="(name,i) in ['立项预算','申请总额','批准总额','实际拨付','立项减批准']" :key="name" :label="name" align="right">
          <template #default="{row}">{{row.values[i]}}</template>
        </el-table-column>
      </el-table>
    </template>
    <template v-else>
      <div class="filters">
        <el-input v-model="search" clearable placeholder="活动名称 / 申请编号"/>
        <el-select v-for="(label,key) in filters" :key="key" v-model="query[key]" clearable filterable :placeholder="label">
          <el-option v-for="v in new Set(data.rows.map(r=>r[key]))" :key="v" :value="v" :label="labels[v]||v"/>
        </el-select>
        <el-input v-model="min" placeholder="最低金额" clearable/>
        <el-input v-model="max" placeholder="最高金额" clearable/>
        <el-button @click="refresh">刷新</el-button>
      </div>
      <el-table :data="rows" stripe empty-text="当前范围暂无匹配的经费申请">
        <el-table-column label="活动 / 编号" min-width="220">
          <template #default="{row}"><el-button link type="primary" @click="show(row.id)">{{row.activity_name}}</el-button><br/><small>{{row.application_no}}</small></template>
        </el-table-column>
        <el-table-column prop="org_name" label="主办组织" min-width="120"/>
        <el-table-column prop="type_name" label="活动类型"/>
        <el-table-column :prop="tab==='all'?'requested_amount':'target_amount'" :label="tab==='all'?'申请金额':'本版目标'" align="right" width="115"/>
        <el-table-column prop="approved_amount" label="已批准" align="right" width="110"/>
        <el-table-column prop="paid_amount" label="已拨付" align="right" width="110"/>
        <el-table-column label="方式"><template #default="{row}">{{labels[row.funding_mode]}}</template></el-table-column>
        <el-table-column label="状态" width="120"><template #default="{row}"><el-tag :type="row.application_status==='APPROVED'?'success':'info'">{{labels[row.application_status]}}</el-tag></template></el-table-column>
        <el-table-column prop="submit_time" label="申请时间" min-width="160"/>
        <el-table-column label="操作" fixed="right"><template #default="{row}"><el-button link type="primary" @click="show(row.id)">{{review && row.can_decide && (row.kind==='INITIAL')===(route.meta.nav==='/finance/review')?'审批':'详情'}}</el-button></template></el-table-column>
      </el-table>
    </template>
  </el-card>

  <el-drawer v-model="visible" size="min(1050px,96vw)" title="经费详情" destroy-on-close>
    <template v-if="d">
      <div class="bar">
        <div><h2>{{d.activity_name}} · {{labels[d.application_status]}}</h2>
          <small>{{d.org_name}} / {{labels[d.funding_mode]}} / {{d.application_no}}</small></div>
        <div>
          <el-button v-if="owner && d.can_apply && ['RETURNED','REJECTED','APPROVED'].includes(d.application_status)" @click="start(d)">{{d.application_status==='APPROVED'?'申请调整':'修改重报'}}</el-button>
          <el-button v-if="review && d.can_decide && (d.kind==='INITIAL')===(route.meta.nav==='/finance/review')" type="primary" @click="operate('decision')">办理审批</el-button>
          <el-button v-if="payment && scaled(d.remaining_payable)>0n && d.can_manage && d.funding_mode==='ADVANCE' && d.application_status==='APPROVED'" type="primary" @click="operate('pay')">登记拨付</el-button>
        </div>
      </div>
      <el-descriptions border :column="2">
        <el-descriptions-item v-for="(name,k) in amounts" :key="k" :label="name">{{d[k]}}</el-descriptions-item>
      </el-descriptions>
      <small>拨付仅登记资金流转。实际采购计入已使用，报销核销不重复扣减。</small>
      <template v-if="d.original"><h3>原始立项预算</h3><Items :items="d.original"/></template>
      <h3>经费申请与调整记录</h3>
      <el-collapse :model-value="[d.version]">
        <el-collapse-item v-for="v in d.versions" :key="v.id" :name="v.version"
          :title="'V'+v.version+' · '+labels[v.kind]+' · '+labels[v.stage]+' · '+v.submit_time">
          <p>{{v.submitter}} · {{labels[v.form.mode]}} · 立项版本 {{v.source_revision}} · 财务规则 {{v.rule.rule.name}}</p>
          <p>原批准 {{v.before_amount}}　{{labels[v.kind]}} {{v.change_amount}}　申请后总额 {{v.target_amount}}　最终核定 {{v.stage==='APPROVED'?v.decision_amount:'—'}}</p>
          <p>用途　{{v.form.purpose}}</p><p>说明　{{v.form.reason}}</p>
          <el-button v-if="v.file_id" link type="primary" @click="download(v)">{{v.filename}}</el-button>
          <el-button v-for="file in v.form.materials" :key="file.fileId" link type="primary"
            @click="download({file_id:file.fileId,filename:file.name})">{{file.name}}</el-button>
          <Items :items="v.form.items"/>
          <el-table :data="d.nodes.filter(n=>n.instance_id===v.id)" size="small">
            <el-table-column prop="step_name" label="审批顺序"/>
            <el-table-column prop="org_name" label="审批单位"/>
            <el-table-column label="状态"><template #default="{row}">{{labels[row.stage]}}</template></el-table-column>
            <el-table-column prop="actor" label="审批人"/>
            <el-table-column prop="decision_amount" label="核定总额"/>
            <el-table-column prop="opinion" label="意见" min-width="140"/>
            <el-table-column prop="handled_at" label="办理时间" min-width="150"/>
          </el-table>
        </el-collapse-item>
      </el-collapse>
      <h3>拨付记录</h3>
      <el-table :data="d.payments" size="small">
        <el-table-column v-for="(label,k) in paymentFields" :key="k" :prop="k" :label="label" min-width="110"/>
      </el-table>
    </template>
  </el-drawer>

  <el-dialog v-model="dialog" :title="title" width="min(900px,96vw)" destroy-on-close>
    <el-form label-position="top">
      <template v-if="action==='apply'">
        <el-form-item v-if="!form.version" label="已通过立项并生成的正式活动">
          <el-select filterable v-model="form.activityId" @change="choose" no-data-text="当前组织暂无可申请的活动">
            <el-option v-for="s in sources" :key="s.id" :label="s.activity_name+' · '+s.org_name+' · 立项预算 '+s.total_budget" :value="s.id"/>
          </el-select>
        </el-form-item>
        <el-radio-group v-if="form.kind==='INITIAL'" v-model="form.mode">
          <el-radio value="ADVANCE">申请预拨</el-radio><el-radio value="REIMBURSEMENT">先行垫付</el-radio>
        </el-radio-group>
        <el-radio-group v-else v-model="form.kind"><el-radio value="INCREASE">增加预算</el-radio><el-radio value="DECREASE">减少预算</el-radio></el-radio-group>
        <el-form-item label="资金用途"><el-input v-model="form.purpose" maxlength="500"/></el-form-item>
        <el-form-item label="申请说明 / 调整原因"><el-input type="textarea" v-model="form.reason" maxlength="2000"/></el-form-item>
        <Items edit :items="form.items"/>
        <div class="bar">
          <el-button @click="form.items.push({item:'',unit:'份',quantity:'1',unitPrice:''})">添加明细</el-button>
          <b>{{labels[form.kind]}}金额 {{total}} 元</b>
        </div>
        <el-form-item label="本版附件（选填，PDF 或图片，最多 5 MB）"><input type="file" accept=".pdf,.png,.jpg,.jpeg,.webp" @change="file=$event.target.files[0]"/></el-form-item>
      </template>
      <template v-else-if="action==='decision'">
        <p>本次申请后总额 {{d.target_amount}}，当前建议核定 {{d.decision_amount}} 元</p>
        <el-radio-group v-model="form.action"><el-radio value="APPROVE">同意</el-radio><el-radio value="RETURN">退回修改</el-radio><el-radio value="REJECT">驳回</el-radio></el-radio-group>
        <el-form-item v-if="form.action==='APPROVE'" label="核定预算总额"><el-input v-model="form.amount"/></el-form-item>
        <el-form-item label="审批意见（调整金额、退回或驳回时必填）"><el-input type="textarea" v-model="form.opinion" maxlength="1000"/></el-form-item>
      </template>
      <template v-else>
        <el-alert :closable="false" :title="'剩余可拨付 '+d.remaining_payable+' 元，仅登记实际拨付，不发起转账。'"/>
        <el-form-item label="拨付日期"><el-date-picker v-model="form.date" value-format="YYYY-MM-DD"/></el-form-item>
        <el-form-item v-for="k in ['amount','method','payee','voucher','remark']" :key="k" :label="paymentFields[k]"><el-input v-model="form[k]"/></el-form-item>
      </template>
    </el-form>
    <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">确认{{title}}</el-button></template>
  </el-dialog>
</template>
<script setup>
import {ref,computed,onMounted} from 'vue'
import {useRoute} from 'vue-router'
import {ElMessage} from 'element-plus'
import {useUserStore} from '@/stores/user'
import * as api from '@/api/fund'
import {activityOrganizationOptions,pageActivityTypes} from '@/api/activity'
import ApprovalRules from '../activity/ApprovalRules.vue'
import Items from './Items.vue'
import {money,scaled,line} from './money'

const store=useUserStore(),route=useRoute()
const admin=computed(()=>store.userInfo?.workspace==='SYSTEM'), owner=computed(()=>store.userInfo?.workspace==='OWNER' && store.organizationContext?.currentRoles.includes('ACTIVITY_OWNER'))
const labels={ADVANCE:'预拨',REIMBURSEMENT:'垫付',INITIAL:'初次申请',INCREASE:'追加',DECREASE:'调减',APPROVED:'已批准',RETURNED:'已退回',REJECTED:'已驳回',PENDING:'待审批',WAITING:'等待中',CANCELLED:'已取消',ADJUSTING:'调整审批中'}
const filters={org_name:'主办组织',type_name:'活动类型',application_status:'申请状态',funding_mode:'资金方式'}
const amounts={original_amount:'立项预算',requested_amount:'经费申请',approved_amount:'财务批准',paid_amount:'已拨付',used_amount:'已使用',awaiting_amount:'采购预占',available:'剩余可用',remaining_payable:'剩余可拨付'}
const paymentFields={batch_no:'批次',version:'申请版本',amount:'拨付金额',paid_date:'拨付日期',method:'拨付方式',payee:'收款对象',operator_name:'财务经办人',voucher:'凭证编号',remark:'拨付说明',create_time:'登记时间'}
const data=ref({rows:[],stats:[]}),types=ref([]),orgs=ref([]),sources=ref([])
const review=['/finance/review','/finance/adjust'].includes(route.meta.nav)
const payment=route.meta.nav==='/finance/disburse'
const tab=ref(review?'can_decide':'all'),group=ref('college'),search=ref(''),query=ref({}),min=ref(''),max=ref('')
const visible=ref(false),dialog=ref(false),d=ref(),form=ref({}),file=ref(),action=ref(''),saving=ref(false)
const title=computed(()=>({apply:'提交申请',decision:'审批',pay:'登记拨付'})[action.value])
const rows=computed(()=>data.value.rows.filter(r=>{
  if(review && ((r.kind==='INITIAL') !== (route.meta.nav==='/finance/review')))return false
  if(payment && !(r.can_manage && r.application_status==='APPROVED' && r.funding_mode==='ADVANCE' && scaled(r.remaining_payable)>0n))return false
  const value=scaled(tab.value==='all'?r.requested_amount:r.target_amount)
  return (tab.value==='all'||r[tab.value]) && (r.activity_name+r.application_no).includes(search.value.trim())
    && Object.entries(query.value).every(([k,v])=>!v||r[k]===v)
    && (!min.value || (scaled(min.value)!==null && value>=scaled(min.value)))
    && (!max.value || (scaled(max.value)!==null && value<=scaled(max.value)))
}))
const total=computed(()=>{
  const values=form.value.items.map(line)
  return values.includes(null)?'—':money(values.reduce((a,b)=>a+b,0n))
})
async function refresh(){data.value=await api.ledger()}
const parse=v=>typeof v==='string'?JSON.parse(v):v
async function show(id){
  const detail=await api.detail(id)
  detail.versions.forEach(v=>{v.form=parse(v.form_snapshot);v.rule=parse(v.rule_snapshot)})
  d.value=detail
  visible.value=true
}
async function start(row){
  action.value='apply'
  file.value=null
  if(!row){
    sources.value=await api.sources()
    form.value={kind:'INITIAL',version:0,mode:'ADVANCE',items:[]}
  }else{
    const v=row.versions[0]
    const retry=['RETURNED','REJECTED'].includes(v.stage)
    form.value={...(retry?JSON.parse(JSON.stringify(v.form)):{kind:'INCREASE',items:[]}),
      version:row.version,mode:row.funding_mode,activityId:row.activity_id}
  }
  dialog.value=true
}
function choose(id){
  form.value.items=sources.value.find(s=>s.id===id).items.map(r=>({...r}))
}
function operate(op){
  action.value=op
  form.value=op==='pay'?{version:d.value.version}:{version:d.value.version,nodeId:d.value.node_id,action:'APPROVE',amount:d.value.decision_amount}
  dialog.value=true
}
async function save(){
  if(saving.value) return
  const f=form.value
  if(action.value==='apply' && (!f.activityId || !f.purpose?.trim() || !f.reason?.trim() || !scaled(total.value) || f.items.some(r=>!r.item?.trim()||!r.unit?.trim())))
    return ElMessage.warning('请完整填写申请及明细，金额合计须大于零')
  if((action.value==='pay'||f.action==='APPROVE') && scaled(f.amount)===null) return ElMessage.warning('请填写有效金额，最多两位小数')
  saving.value=true
  try{
    let id=d.value?.id
    if(action.value==='apply') id=await api.submit(f,file.value)
    else if(action.value==='pay') await api.pay(id,f)
    else await api.decide(id,{...f,amount:f.action==='APPROVE'?f.amount:null})
    dialog.value=false
    visible.value=false
    ElMessage.success('已保存')
    await refresh()
    if(data.value.rows.some(row=>String(row.id)===String(id))) await show(id)
  }finally{saving.value=false}
}
async function download(v){
  const blob=await api.download(d.value.id,v.file_id)
  const a=document.createElement('a')
  a.href=URL.createObjectURL(blob)
  a.download=v.filename
  a.click()
  setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
onMounted(async()=>{
  await refresh()
  if(route.query.id) await show(route.query.id)
  if(admin.value){
    const [o,t]=await Promise.all([activityOrganizationOptions(),pageActivityTypes({pageNum:1,pageSize:100})])
    orgs.value=o.organizations
    types.value=t.rows
  }
})
</script>
<style scoped>
.bar,.filters{display:flex;align-items:center;gap:12px;flex-wrap:wrap;margin:12px 0 18px}
.bar{justify-content:space-between}
.filters>*{width:145px}
.filters>:first-child{width:225px}
.filters>button{width:auto}
h2,h3{color:#243e5c;margin:6px 0}
h3{margin-top:24px;border-left:3px solid #4576aa;padding-left:10px}
small{color:#637890;overflow-wrap:anywhere}
p{white-space:pre-wrap;overflow-wrap:anywhere}
.el-table{margin:12px 0}
</style>
