<template>
 <main v-loading="loading" class="dossier">
  <header class="bar">
   <el-button text @click="router.back()">← 返回</el-button>
   <strong>全生命周期档案</strong>
   <el-button class="right" @click="load">刷新</el-button>
  </header>
    <SpecialGrants :activity="Number(route.params.id)" />
 <el-card v-if="data?.amendments?.length" header="活动变更与重新审批">
  <el-collapse><el-collapse-item v-for="c in data.amendments" :key="c.id+'-'+c.created+c.operation" :title="'申请 #'+c.id+' · '+c.created+' · '+c.real_name+' · '+c.operation">
   <p>{{c.opinion}}</p><AmendmentDiff :snapshot="decodeChange(c.snapshot)"/>
  </el-collapse-item></el-collapse>
 </el-card>
  <el-alert v-if="error" title="档案加载失败，请检查当前组织权限或刷新重试" type="error" :closable="false"/>
  <template v-if="data">
   <section class="panel">
    <div class="bar"><h2>{{a.activity_name}}</h2><el-tag v-if="a.status!=null" :type="statusTagType(a.status)">{{statusName(a.status)}}</el-tag>
     <el-button v-if="data.basicAccess" link type="primary" class="right" @click="router.push('/activity/detail/'+a.id)">原活动详情 →</el-button>
    </div>
    <template v-if="data.organization">
     <Fields :row="a" :cols="{type_name:'活动类型',creator_name:'负责人',start_time:'开始时间',end_time:'结束时间',location:'活动地点',create_time:'创建时间'}"/>
     <p>签到模式　{{ a.attendance_mode === 'CHECK_IN_OUT' ? '签到及签退' : '单次签到' }}</p>
     <p v-if="a.force_participation != null">强制参与　{{a.force_participation ? '是' : '否'}}</p>
     <p>签到模式　{{ a.attendance_mode === 'CHECK_IN_OUT' ? '签到及签退' : '单次签到' }}</p>
     <p v-if="a.force_participation">参与范围　{{data.participationScopes?.map(s=>s.scopeType==='SCHOOL'?'全校 · '+s.name:s.name).join('；') || '未配置'}}　预计 {{data.participation?.expected}} 人</p>
     <p v-if="data.participation">自动报名 {{data.participation.automatic}} 人　有效报名 {{data.participation.registered}} 人</p>
     <p>主办　{{org('HOST')||'未分配'}}　　联合承办　{{org('UNDERTAKING')||'无记录'}}</p>
    </template>
    <p class="hint">仅显示当前身份有权查看的资料。缺少历史记录的阶段不推断完成时间。</p>
   </section>
   <nav aria-label="生命周期阶段">
    <button v-for="(name,i) in titles" :key="i" :class="{selected:selected===i}" :aria-pressed="selected===i" @click="selected=i">
     <small>{{flow.current===i?'当前阶段':'阶段 '+(i+1)}}</small><b>{{name}}</b><span>{{flow.values[i]}}</span>
    </button>
   </nav>
   <div class="layout">
    <section class="panel">
     <h3>{{titles[selected]}} · {{flow.values[selected]}}</h3>
     <template v-if="selected===0 && data.application">
      <p>申请人 {{data.application.applicant}} · V{{data.application.revision}} · {{data.application.submit_time||data.application.create_time}} · {{org('HOST')}}</p>
     </template>
     <template v-if="selected===1 && data.progress">
      <p>行政审批 · {{flow.adminText}}　财务审批 · {{flow.financeText}}</p>
     </template>
     <template v-if="selected===2 && data.basicAccess">
      <p v-if="a.publishedAt || [2,3,4,6].includes(a.status)">正式发布时间 · {{a.publishedAt || "未记录"}}</p>
    <p v-if="data.preparation">活动筹备　
      <template v-if="data.preparation.recorded">
        已完成 {{data.preparation.completed}} / {{data.preparation.total}} 项（{{data.preparation.percent}}%）　
        {{data.preparation.confirmedAt ? '确认于 '+display('startTime',data.preparation.confirmedAt) : '尚未确认'}}
      </template>
      <template v-else>未记录</template>
    </p>
     </template>
     <template v-if="selected===3 && data.stats">
      <p>{{a.start_time}} 至 {{a.end_time}}</p>
      <Fields :row="data.stats" :cols="{registered:'有效报名',attendance:'签到人数',...(data.stats.checkedOut!=null?{checkedOut:'签退人数'}:{}),effective:'有效参与',effectiveRate:'有效参与率（%）',evaluations:'有效评价人数',rating:'平均评分'}"/>
     </template>
     <p v-if="selected===4 && latestSummary">最新总结 · V{{latestSummary.revision}}　提交于 {{latestSummary.created}}</p>
     <el-button v-if="selected===4 && data.executionAccess" link type="primary" @click="router.push('/execution?id='+a.id)">查看总结与成果验收</el-button>
     <p v-if="selected===4 && !records(8).length && data.executionAccess">尚无总结提交或验收记录</p>
     <template v-if="selected===5 && fund">
      <el-button v-if="data.ownerFinance && ['APPROVED','ADJUSTING'].includes(fund.application_status)" link type="primary" @click="router.push({path:'/owner/claim',query:{id:fund.id,view:'records'}})">查看报销记录</el-button>
      <Fields :row="fund" :cols="{approved_amount:'批准预算',paid_amount:'已拨付',used_amount:'实际支出'}"/>
      <Grid title="经费拨付" :rows="fund.payments" :cols="{batch_no:'批次',paid_date:'拨付日期',amount:'金额',method:'方式',payee:'收款人',operator_name:'经办人',voucher:'凭证',remark:'说明'}"/>
      <Grid title="财务结算" :rows="data.settlement" :cols="{created:'结算时间',applicant:'经办人',requested:'实际支出',stage:'状态'}"/>
      <p>已核销 {{data.settledAmount}} 元　财务结算 · {{data.progress.settled?'已结算':'未结算'}}</p>
     </template>
     <p v-if="selected===6 && data.basicAccess">实际归档时仍由系统校验归档权限及业务条件。</p>
     <template v-for="index in groups[selected]" :key="index">
     <template v-if="index===0&&data.application">
      <p>{{data.application.application_no}} · {{data.application.title}}</p>
      <el-collapse :model-value="[data.application.revision]">
       <el-collapse-item v-for="v in data.application.versions" :key="v.revision" :name="v.revision"
         :title="'V'+v.revision+'　'+label(v.operation)+' · '+label(v.application_status)+'　'+v.operator_name+'　'+v.create_time">
        <Fields :row="v.form" :cols="plan"/>
        <Grid title="实施计划" :rows="v.form.schedules" :cols="{name:'阶段',start:'开始',end:'结束',work:'工作内容'}"/>
        <Grid title="人员分工" :rows="(v.form.tasks||[]).map(t=>({...t,person:v.people?.[t.ownerId]||t.ownerId}))" :cols="{team:'小组',name:'任务',person:'负责人',duties:'职责'}"/>
        <Grid v-if="v.form.budgets" title="立项预算（元）" :rows="v.form.budgets" :cols="budget"/>
       </el-collapse-item>
      </el-collapse>
      <el-button v-for="f in data.application.files" :key="f.file_id" link type="primary" @click="download('activity-application',data.application.id,f)">{{f.category}} · {{f.original_name}}</el-button>
     </template>
     <template v-else-if="index===1&&data.approval?.flows.length">
      <article v-for="v in data.approval.flows" :key="v.id">
       <h4>V{{v.application_version}} · {{label(v.approval_status)}}</h4>
       <p>{{v.submit_time}} 提交　{{v.finish_time||'未结束'}}</p>
       <p v-for="node in data.approval.nodes.filter(n=>n.application_version===v.application_version && n.node_status==='PENDING')" :key="node.node_sequence">当前节点 · {{node.organization_name}} / {{node.node_name}}</p>
       <Grid :rows="data.approval.nodes.filter(n=>n.application_version===v.application_version)" :cols="{node_name:'审批节点',organization_name:'审批组织',node_status:'状态',approver_name:'审批人',opinion:'意见',create_time:'处理时间'}"/>
      </article>
     </template>
     <template v-else-if="index===2&&data.audit?.length"><h4>历史活动审核</h4>
      <Grid :rows="data.audit.map(r=>({...r,result:Number(r.audit_result)===1?'通过':'驳回'}))" :cols="{audit_time:'审核时间',auditor:'审核人',result:'结果',reject_reason:'驳回原因'}"/>
     </template>
     <template v-else-if="index===3&&data.venue">
      <article v-for="v in data.venue.bookings" :key="v.id">
       <h4>{{v.campus_name}} · {{v.venue_name}}　{{label(v.booking_status)}}</h4>
       <p>{{v.booking_no}}　{{display('start',v.start_time)}} 至 {{display('end',v.end_time)}}</p>
       <Grid title="预约变更" :rows="data.venue.history.filter(h=>h.booking_id===v.id).map(h=>({...parse(h.snapshot),...h}))" :cols="{create_time:'记录时间',operation:'操作',venueName:'场地',start:'开始',end:'结束',reason:'原因'}"/>
      </article>
     </template>
     <template v-else-if="index===4&&fund">
      <p>{{fund.application_no}} · {{label(fund.application_status)}} · {{label(fund.funding_mode)}}（元）</p>
      <Fields :row="fund" :cols="{original_amount:'立项预算',requested_amount:'申请金额',approved_amount:'批准金额',paid_amount:'实际拨付',used_amount:'实际支出',available:'当前可用'}"/>
      <el-collapse :model-value="[fund.version]">
       <el-collapse-item v-for="v in fund.versions" :key="v.id" :name="v.version" :title="'V'+v.version+'　'+label(v.kind)+' · '+label(v.stage)+'　'+v.submit_time">
        <Fields :row="{...v,...parse(v.form_snapshot)}" :cols="{submitter:'申请人',purpose:'用途',reason:'原因',before_amount:'调整前',change_amount:'本次金额',target_amount:'申请后总额'}"/>
        <Grid :rows="parse(v.form_snapshot).items" :cols="budget"/>
        <p v-for="node in fund.nodes.filter(n=>n.instance_id===v.id && n.stage==='PENDING')" :key="node.id">当前节点 · {{node.org_name}} / {{node.step_name}}</p>
        <Grid title="核定记录" :rows="fund.nodes.filter(n=>n.instance_id===v.id)" :cols="{step_name:'节点',org_name:'组织',actor:'审批人',stage:'状态',opinion:'意见',decision_amount:'核定金额',handled_at:'办理时间'}"/>
        <el-button v-if="v.file_id" link type="primary" @click="download('funds',fund.id,v)">{{v.filename}}</el-button>
       </el-collapse-item>
      </el-collapse>
     </template>
     <el-empty v-else-if="index===6 && data.noFund" description="无经费申请，无需报销"/>
     <template v-else-if="(index===5||index===6)&&docs(index).length">
      <article v-for="v in docs(index)" :key="v.id">
       <h4>#{{v.id}} · {{label(v.kind)}}　{{v.form.title||v.form.number}}　{{label(v.stage)}}</h4>
       <p>{{v.applicant}} · {{v.created}} <span v-if="v.previous_id">　重报自 #{{v.previous_id}}</span></p>
       <template v-if="v.kind==='INVOICE'">
        <Fields :row="v.form" :cols="{code:'发票代码',number:'号码',type:'票种',date:'开票日期',seller:'销售方',sellerTax:'销方税号',buyer:'购买方',buyerTax:'购方税号',amount:'票面金额',tax:'税额'}"/>
       </template>
       <template v-else>
        <Fields :row="v" :cols="{requested:'申请金额',approved:'核准金额',actual:v.kind==='CLAIM'?'实际核销':'采购支出'}"/>
        <p>用途与说明　{{v.form.reason}}</p>
        <Fields v-if="v.form.supplier" :row="v.form.supplier" :cols="{name:'供应商',type:'供应商类别',contact:'联系人',phone:'电话',address:'地址',tax:'税号'}"/>
        <Grid title="申请明细" :rows="v.form.items" :cols="v.kind==='CLAIM'?claim:purchase"/>
        <Grid title="采购执行" :rows="v.execution" :cols="purchase"/>
        <Grid title="审批历史" :rows="v.steps" :cols="{title:'节点',org_name:'组织',reviewer:'审批人',stage:'结果',amount:'核定',opinion:'意见',handled:'时间'}"/>
       </template>
       <el-button v-if="v.file_id" link type="primary" @click="download('expenses',fund.id,v)">下载单据附件</el-button>
      </article>
      <Grid title="发票与采购关联" :rows="data.invoiceLinks" :cols="{invoice_id:'发票编号',purchase_id:'采购编号',line_no:'行号',claim_id:'报销编号',requested:'申请',reserved:'占用或核准',settled:'已核销'}"/>
      <Grid v-if="index===6" title="分批核销" :rows="data.payments" :cols="{doc:'报销编号',paid_date:'核销日期',amount:'金额',method:'方式',voucher:'凭证',operator_name:'经办人'}"/>
     </template>
     <template v-else-if="index>=7&&(records(index).length||index===9&&(a.archive_time||data.archive?.created)||index===8&&(data.results?.length||data.feedback))">
      <p v-if="index===9">归档时间　{{a.archive_time||data.archive?.created||"未记录"}}　{{data.archive?.operator_name}}</p>
      <article v-for="v in records(index)" :key="v.id">
       <h4>{{v.action==='FAIL'?'退回补充材料':v.label}} · V{{v.revision}}　{{v.operator_name}}　{{v.created}}</h4>
       <Fields :row="v.form" :cols="recordFields"/>
       <p v-if="v.next_org">流转至 {{v.next_org}}</p>
       <el-button v-if="v.file_id" link type="primary" @click="download('execution',a.id,v)">{{v.original_name}}</el-button>
      </article>
      <template v-if="index===8">
       <el-button v-for="f in data.results" :key="f.file_id" link type="primary" @click="download('results',a.id,f)">{{f.original_name}}</el-button>
       <template v-if="data.feedback"><h4>AI 反馈分析 · {{data.feedback.generated_at}}</h4>
        <Fields :row="parse(data.feedback.analysis).analysis||{}" :cols="{overallSummary:'总体反馈',satisfactionAnalysis:'满意度',strengths:'优点',problems:'问题',organizationFeedback:'组织反馈',contentFeedback:'内容反馈',limitations:'局限'}"/>
       </template>
      </template>
     </template>
     </template>
    </section>
    <aside class="panel">
     <h3>综合时间线</h3>
     <el-timeline>
      <el-timeline-item v-for="(e,i) in data.timeline" :key="i" :timestamp="e.time" placement="top">
       <b>{{e.title}}</b><p v-if="e.detail">{{label(e.detail)}}</p>
      </el-timeline-item>
     </el-timeline>
    </aside>
   </div>
  </template>
 </main>
</template>
<script setup>
import AmendmentDiff from './AmendmentDiff.vue'
const decodeChange=x=>typeof x==='string'?JSON.parse(x):x
import SpecialGrants from './SpecialGrants.vue'
import {computed,h,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {ElMessage} from 'element-plus'
import {getLifecycle,lifecycleFile} from '@/api/activity'
import {statusName,statusTagType} from '@/constants/activity'

const router=useRouter(),route=useRoute(),data=ref(null),selected=ref(0),loading=ref(false),error=ref(false)
const a=computed(()=>data.value.activity),fund=computed(()=>data.value.fund)
import {titles,stages} from './lifecycleStages'
const latestSummary=computed(()=>records(8).find(r=>['SUMMARY','RESUBMIT'].includes(r.action)))
const groups=[[0],[1,4],[2,3],[7],[8],[5,6],[9]]
const flow=computed(()=>stages(data.value))
const labels={DRAFT:'草稿',PENDING_APPROVAL:'待审批',PENDING:'待处理',WAITING:'等待中',APPROVED:'已批准',REJECTED:'已驳回',RETURNED:'已退回',WITHDRAWN:'已撤回',CANCELLED:'已取消',CONFIRMED:'已确认',COMPLETED:'已完成',IN_PROGRESS:'执行中',SETTLED:'已核销',CLOSED:'已结算',AVAILABLE:'未核销',VOIDED:'已作废',PARTIALLY_REIMBURSED:'部分核销',FULLY_REIMBURSED:'全额核销',PURCHASE:'采购',INVOICE:'发票',CLAIM:'报销',ADVANCE:'预拨',REIMBURSEMENT:'垫付',ADJUSTING:'预算调整中',INCREASE:'追加预算',DECREASE:'调减预算',INITIAL:'初次申请',CREATE:'创建',UPDATE:'修改',SUBMIT:'提交',WITHDRAW:'撤回',SAVE:'保存',CONFIRM:'确认',CANCEL:'取消',COMPLETE:'完成',ADJUST:'调整'}
function label(v){return Object.hasOwn(labels,v)?labels[v]:String(v??'—')}
const plan={title:'名称',theme:'主题',location:'地点',participants:'预计人数',startTime:'计划开始',endTime:'计划结束',background:'背景',purpose:'目的',significance:'意义',content:'活动内容',format:'活动形式',implementationPlan:'实施方案',expectedOutcomes:'预期成果',emergencyPlan:'应急预案'}
const recordFields={phase:'阶段',start:'开始',end:'结束',location:'地点',leader:'负责人',count:'人数',content:'内容',completion:'完成情况',organization:'组织实施',difference:'差异及原因',outcomes:'成果',effect:'成效',problem:'问题',solution:'解决措施',improvement:'改进建议',opinion:'验收意见',assignee:'补充负责人编号',deadline:'补充期限',rectification:'补充说明',reason:'更正原因',remark:'备注'}
const budget={item:'项目',quantity:'数量',unit:'单位',unitPrice:'单价',amount:'小计',purpose:'用途',remark:'备注'}
const purchase={name:'名称',spec:'规格',quantity:'数量',unit:'单位',price:'单价',amount:'小计',purpose:'用途'}
const claim={invoice:'发票编号',purchase:'采购编号',line:'行号',purpose:'用途',amount:'金额'}
const parse=v=>typeof v==='string'?JSON.parse(v):v
const org=k=>data.value.organization.filter(o=>o.organization_role===k).map(o=>o.org_name).join('、')
function docs(i){
 const x=data.value
 return i===5?x.procurement||[]:[...(x.reimbursement||[]),...(x.invoices||[])]
}
function records(i){
 const x=data.value
 if(i===9)return x.archive?.corrections||[]
 const all=[...(x.execution||[]),...(x.acceptance||[])]
 return all.filter(r=>(r.action==='EXECUTE')===(i===7)).sort((a,b)=>b.revision-a.revision)
}
const display=(key,v)=>/^(start|end|setup|cleanup|deadline|startTime|endTime|signupStartTime|signupEndTime|start_time|end_time)$/.test(key)?String(v??'—').replace('T',' ').slice(0,16):String(v??'—')
const Fields=({row,cols})=>h('dl',Object.entries(cols).filter(([k])=>row?.[k]!=null).map(([k,name])=>h('div',{key:k},[h('dt',name),h('dd',display(k,row[k]))])))
const Grid=({title,rows,cols})=>!rows?.length?null:h('div',{class:'gridbox'},[
 title?h('h4',title):null,h('table',[
 h('thead',h('tr',Object.values(cols).map(name=>h('th',name)))),
 h('tbody',rows.map(row=>h('tr',Object.keys(cols).map(k=>h('td',['node_status','stage','operation'].includes(k)?label(row[k]):display(k,row[k]))))))])])
let serial=0
async function load(){
 const ticket=++serial
 loading.value=true;error.value=false;data.value=null
 try{
   const result=await getLifecycle(route.params.id)
   if(ticket!==serial)return
   for(const k of ['procurement','invoices','reimbursement'])for(const d of result[k]||[]){
     d.form=parse(d.form);d.execution=parse(d.execution)
   }
   data.value=result
   selected.value=flow.value.current
 }catch{if(ticket===serial)error.value=true}
 finally{if(ticket===serial)loading.value=false}
}
watch(()=>route.params.id,load,{immediate:true})
async function download(module,id,f){
 const blob=await lifecycleFile(module,id,f.file_id)
 if(blob.type.includes('json'))return ElMessage.warning('附件不可用或当前无访问权限')
 const link=document.createElement('a')
 link.download=f.filename||f.original_name||'单据附件-'+f.id
 link.href=URL.createObjectURL(blob);link.click()
 setTimeout(()=>URL.revokeObjectURL(link.href),1500)
}
</script>
<style scoped>
.dossier{display:grid;grid-template-columns:minmax(0,1fr);gap:16px;color:#294666;min-height:240px}
.bar{display:flex;gap:12px;align-items:center;flex-wrap:wrap}
.right{margin-left:auto}
.panel,nav{background:#fff;border:1px solid #dae4ef;border-radius:12px;padding:20px;min-width:0}
nav{display:flex;flex-wrap:wrap;overflow-x:auto;gap:4px;padding:10px}
nav button{flex:1;min-width:99px;background:none;border:1px solid transparent;color:#355778;display:grid;gap:6px;text-align:left;border-radius:8px;cursor:pointer;padding:10px}
nav button:hover,nav .selected{background:#eef5ff;border-color:#b2cde7}
nav span,small,.hint{font-size:12px;color:#75879a}
.done{color:#23815d}.active{color:#246dba}.returned{color:#b95d2e}
.layout{display:grid;grid-template-columns:minmax(0,1fr) minmax(280px,30%);gap:16px;align-items:start}
h2,h3{margin:0}h3{margin-bottom:18px}
article{border-top:1px solid #dce6f0;padding:8px 0 16px}
article:first-of-type{border-top:none}
p{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.65;margin:8px 0}
aside{max-height:78vh;overflow:auto}
aside :deep(.el-timeline){padding-left:6px}
.dossier :deep(dl){display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:12px;background:#f5f8fc;padding:14px;border-radius:8px}
.dossier :deep(dt){font-size:12px;color:#677e99}
.dossier :deep(dd){margin:6px 0;white-space:pre-wrap;overflow-wrap:anywhere}
.dossier :deep(.gridbox){overflow:auto;margin:14px 0}
.dossier :deep(table){width:100%;border-collapse:collapse;font-size:13px}
.dossier :deep(:is(td,th)){text-align:left;min-width:80px;padding:10px;border-bottom:1px solid #dce6f0;overflow-wrap:anywhere}
.dossier :deep(th){background:#f2f6fb}
@media(max-width:900px){.layout{grid-template-columns:minmax(0,1fr)}aside{max-height:none}}
</style>
