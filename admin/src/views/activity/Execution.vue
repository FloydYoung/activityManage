<template>
<el-card v-if="admin" shadow="never"><h2>验收规则</h2><p>按活动类型维护复核层级、财务结算要求及归档授权。</p><el-button type="primary" @click="rules">配置验收规则</el-button></el-card>
<template v-else>
<el-card shadow="never">
 <div class="bar"><h2>活动总结与成果验收</h2><el-input v-model="q" clearable placeholder="搜索活动或主办组织" style="width:260px"/>
 <el-button @click="load">刷新</el-button></div>
 <el-tabs v-model="tab"><el-tab-pane v-for="(name,k) in tabs" :key="k" :name="k" :label="name"/></el-tabs>
 <el-table :data="filtered" stripe>
  <el-table-column prop="activity_name" label="活动" min-width="200"/>
  <el-table-column prop="org_name" label="主办组织"/>
  <el-table-column prop="owner_name" label="负责人"/>
  <el-table-column label="进度"><template #default="{row}"><el-tag>{{stage(row)}}</el-tag></template></el-table-column>
  <el-table-column prop="deadline" label="补充期限" min-width="155"/>
  <el-table-column label="操作"><template #default="{row}"><el-button link type="primary" @click="show(row.id)">{{row.review?'办理验收':'查看详情'}}</el-button></template></el-table-column>
 </el-table>
</el-card>
<el-drawer v-model="visible" size="min(1060px,97vw)" title="活动总结与成果验收" destroy-on-close>
 <template v-if="d">
  <h2>{{d.activity_name}} · {{stage(d)}}</h2>
  <p>负责人 {{d.owner_name}}　{{m.orgs.map(o=>(o.organization_role==='HOST'?'主办':'承办')+' · '+o.org_name).join('　')||'历史活动未关联主办组织'}}</p>
  <div class="bar">
   <el-button v-for="k in options" :key="k" type="primary" @click="open(k)">{{actions[k]}}</el-button>
   <el-button v-if="d.canArchive&&d.stage==='PASSED'" @click="archive">正式归档</el-button>
   <el-button v-if="d.stage==='ARCHIVED'" @click="exportRecord">下载归档清单</el-button>
   <el-button @click="router.push('/activity/detail/'+d.id)">活动详情与成果</el-button>
  </div>
  <p v-if="d.archive.created">归档时间 {{d.archive.created}} · 操作人编号 {{d.archive.operator_id}}</p>
  <el-alert v-if="d.stage==='RECTIFY'" type="warning" :closable="false"
    :title="'请补充材料 · '+d.owner_name+(d.deadline?' · 截止 '+d.deadline:'')" :description="returnOpinion"/>
  <el-alert v-if="!d.host && d.status===4 && d.stage==='OPEN'" type="warning" title="历史活动未配置主办组织，请先核实归属后再提交总结。" :closable="false"/>
  <el-alert v-if="d.stage==='PASSED'" type="success" :closable="false" title="总结与成果已确认并锁定，结算和归档需另行办理。"/>
  <p>活动安排　{{m.activity?.start_time || "—"}} 至 {{m.activity?.end_time || "—"}} · {{m.activity?.location || "—"}}</p>
  <p v-if="m.form?.implementationPlan">立项方案　{{m.form.implementationPlan}}</p>
  <h3>计划与实际</h3>
  <el-table :data="comparison" border><el-table-column prop="name" label="项目" width="110"/><el-table-column prop="before" label="原计划 / 批准预算"/><el-table-column prop="after" label="实际执行"/></el-table>
  <p>差异及原因　{{actual.difference||'尚未填写'}}</p>
  <el-collapse>
   <el-collapse-item title="立项时间计划、审批及变更历史">
    <p v-for="s in m.form?.schedules">{{s.name}} · {{s.start}} 至 {{s.end}} · {{s.work || s.content}}</p>
    <p v-for="a in m.approvals">{{a.node_name}} · {{a.organization_name}} · {{a.approver_name}} · {{a.action}} · {{a.opinion}}</p>
    <p v-for="c in m.changes">{{c.create_time}} · {{c.field_name}}　{{c.old_value}} → {{c.new_value}}　{{c.reason}}</p>
   </el-collapse-item>
   <el-collapse-item v-if="m.feedback" title="已有 AI 反馈分析"><p>{{m.feedback.analysis?.overallSummary}}</p><pre>{{m.feedback.analysis}}</pre></el-collapse-item>
  </el-collapse>
  <h3>参与情况与成果</h3>
  <p>报名记录 {{m.stats.registrations}}　有效报名 {{m.stats.active_count}}　签到 {{m.stats.attendance}}　<span v-if="m.stats.checkedOut!=null">签退 {{m.stats.checkedOut}}</span>　有效参与 {{m.stats.effective}} 人（{{m.stats.effectiveRate}}%）　有效评价 {{m.stats.evaluations}}　平均分 {{m.stats.rating??'—'}}</p>
  <el-button v-for="r in m.results" :key="r.id" link type="primary" @click="download(r,true)">{{r.original_name}}</el-button>
  <span v-if="!m.results.length">尚无成果照片，可在活动详情上传，或随总结提交证明材料。</span>
  <h3>经费与报销 · {{m.finance.state}}</h3>
  <el-button v-if="ownerView && d.owner && m.finance.fundId && m.finance.closed" @click="router.push({path:'/owner/claim',query:{id:m.finance.fundId,view:'records'}})">查看已结算报销记录</el-button>
  <template v-if="ownerView && d.owner && m.finance.fundId && !m.finance.closed">
   <el-button v-if="d.stage==='PASSED'" type="primary" @click="router.push({path:'/owner/claim',query:{id:m.finance.fundId}})">查看报销资格与进度</el-button>
   <p v-else>等待活动成果验收，验收通过后可提交报销</p>
  </template>
  <el-descriptions border :column="3" v-if="m.finance.fundId"><el-descriptions-item v-for="(name,k) in money" :key="k" :label="name">{{m.finance[k]}} 元</el-descriptions-item></el-descriptions>
  <el-alert v-if="m.finance.open" :closable="false" title="尚有在途经费、采购或报销核销事项，不能归档"/>
  <p v-for="r in m.finance.pending">#{{r.id}} {{r.kind==='CLAIM'?'报销':'采购'}} · {{r.stage}}</p>
  <h3>执行、总结与验收历史</h3>
  <el-collapse :model-value="d.history.slice(0,1).map(h=>h.id)">
   <el-collapse-item v-for="h in d.history" :key="h.id" :name="h.id" :title="'V'+h.revision+'　'+actions[h.action]+'　'+h.operator_name+'　'+h.created+'　'+(h.org_name?'流转至 '+h.org_name:'')">
    <p v-for="(value,k) in h.payload.form" :key="k">{{labels[k]||k}}　{{value}}</p>
    <el-button link type="primary" v-if="h.file_id" @click="download(h,false)">{{h.original_name}}</el-button>
    <el-button v-for="r in h.payload.snapshot?.results" :key="r.id" link type="primary" @click="download(r,true)">本版成果 · {{r.original_name}}</el-button>
    <el-button link v-if="h.payload.snapshot" @click="saveFile(h.payload,'总结V'+h.revision)">下载本版快照</el-button>
   </el-collapse-item>
  </el-collapse>
 </template>
</el-drawer>
<el-dialog v-model="dialog" :title="actions[action]" width="min(780px,96vw)" destroy-on-close>
 <el-alert v-if="d?.review" :closable="false" title="请核对总结、参与情况及成果材料。退回时请写明需要补充的文字、照片或证明，无需重新开展活动。"/>
 <template v-if="summary">
   <p>{{d.activity_name}} · 有效报名 {{m.stats.active_count}} 人 · 签到 {{m.stats.attendance}} 人 · 有效参与 {{m.stats.effective}} 人（{{m.stats.effectiveRate}}%）</p>
   <p>时间、地点及人数已预填，请按实际情况核对。已有照片与历次证明材料将随版本保留。</p>
   <el-alert v-if="action==='RESUBMIT'" type="warning" title="上次退回意见" :description="returnOpinion" :closable="false"/>
 </template>
 <el-form label-position="top" class="grid">
  <el-form-item v-for="k in keys" :key="k" :label="labels[k]" :required="!['remark','deadline'].includes(k)">
   <el-date-picker v-if="['start','end','deadline'].includes(k)" type="datetime" format="YYYY-MM-DD HH:mm" v-model="form[k]" value-format="YYYY-MM-DDTHH:mm"/>
   <el-input-number v-else-if="k==='count'" v-model="form.count" :min="0" :precision="0"/>
   <el-select v-else-if="k==='assignee'" v-model="form.assignee"><el-option :value="d.creator_id" :label="d.owner_name"/></el-select>
   <el-input v-else v-model="form[k]" type="textarea" autosize :placeholder="k==='remark'?'选填':'请填写'+labels[k]"/>
  </el-form-item>
 </el-form>
 <p>{{summary && !existingProof?'请附证明材料（必填）':'补充附件（选填）'}} · PDF 或图片，最多 5 MB</p><input type="file" accept=".pdf,.jpg,.jpeg,.png,.webp" @change="file=$event.target.files[0]"/>
 <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="busy" @click="submit">确认提交</el-button></template>
</el-dialog>
</template>
<el-dialog v-if="admin" v-model="config" title="按活动类型配置验收规则">
 <p>默认由主办组织验收一次。额外节点和学校复核在提交时确定。未分配主办组织的历史活动须先核实归属。</p>
 <el-form label-position="top">
 <el-form-item label="活动类型"><el-select v-model="type" @change="selectType"><el-option v-for="t in dict.types" :key="t.id" :value="t.id" :label="t.type_name"/></el-select></el-form-item>
 <el-form-item label="额外验收组织"><el-select clearable v-model="rule.extra"><el-option v-for="o in dict.orgs" :key="o.id" :value="o.id" :label="o.org_name"/></el-select></el-form-item>
 <el-checkbox v-model="rule.school">学校复核</el-checkbox><span>有经费时须结算后归档</span><el-checkbox v-model="rule.delegate">允许主办组织管理范围内的管理员归档</el-checkbox>
 </el-form>
 <template #footer><el-button type="primary" :disabled="!type" @click="saveRule">保存</el-button></template>
</el-dialog>
</template>
<script setup>
import {ref,computed,onMounted} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {useUserStore} from '@/stores/user'
import {ElMessage,ElMessageBox} from 'element-plus'
import request from '@/utils/request'
import {archiveActivity} from '@/api/activity'
const router=useRouter(),route=useRoute(),store=useUserStore(),admin=computed(()=>store.userInfo.workspace==='SYSTEM')
const tabs={all:'全部活动',mine:'我的待总结',review:'待我验收',fix:'待补充材料',ready:'成果已验收',done:'已归档'}
const actions={EXECUTE:'追加执行记录',SUMMARY:'提交总结',PASS:'验收通过',RETURN:'退回补充材料',FAIL:'不通过',ESCALATE:'提交学校复核',RESUBMIT:'补充并重新提交',CORRECTION:'登记归档更正'}
const labels={start:'实际开始',end:'实际结束',location:'实际地点',count:'实际人数',leader:'实际执行负责人',content:'开展内容',difference:'差异及原因',problem:'遇到的问题',solution:'处理措施',completion:'完成情况',organization:'组织实施',outcomes:'成果说明',effect:'实际成效',improvement:'改进建议',phase:'执行阶段',remark:'备注',opinion:'验收意见及问题',assignee:'补充负责人编号',deadline:'补充期限',rectification:'补充说明',reason:'更正原因'}
const money={approved_amount:'批准预算',paid_amount:'拨付',purchased:'采购支出',claims:'报销申请',settled:'已核销',unpaid:'批准待核销'}
const ownerView=store.userInfo.workspace==='OWNER'
if(ownerView){delete tabs.review;delete tabs.ready;tabs.live='进行中';tabs.progress='验收进度与补充'}
const tab=ref(ownerView && Object.hasOwn(tabs,route.query.view)?route.query.view:'all'),q=ref(''),rows=ref([]),visible=ref(false),d=ref(),dialog=ref(false),action=ref(''),form=ref({}),file=ref(),busy=ref(false)
const config=ref(false),dict=ref({}),type=ref(),rule=ref({})
const stage=r=>({OPEN:r.status===4?'待总结':'执行中',RECTIFY:'待补充材料',PENDING:'验收中',PASSED:'成果已验收',ARCHIVED:'已归档'})[r.stage]
const filtered=computed(()=>rows.value.filter(r=>(r.activity_name+(r.org_name||'')).includes(q.value)&&({all:true,live:r.status===3,progress:['PENDING','RECTIFY','PASSED'].includes(r.stage),mine:r.owner&&stage(r)==='待总结',review:r.review,fix:r.stage==='RECTIFY',ready:r.stage==='PASSED',done:r.stage==='ARCHIVED'})[tab.value]))
const m=computed(()=>d.value.materials)
const returnOpinion=computed(()=>d.value?.history.find(h=>['RETURN','FAIL'].includes(h.action))?.payload.form.opinion || '')
const summary=computed(()=>['SUMMARY','RESUBMIT'].includes(action.value))
const existingProof=computed(()=>d.value && (m.value.results.length || d.value.history.some(h=>['SUMMARY','RESUBMIT'].includes(h.action)&&h.file_id)))
const actual=computed(()=>d.value.history.find(h=>['EXECUTE','SUMMARY','RESUBMIT'].includes(h.action))?.payload.form||{})
const comparison=computed(()=>{
 const p=m.value.plan,a=actual.value,f=m.value.form,b=m.value.finance
 return [['时间',p.estimated_start_time&&p.estimated_start_time+' 至 '+p.estimated_end_time,a.start&&a.start+' 至 '+a.end],['地点',p.activity_location,a.location],['活动内容',f?.implementationPlan||f?.content,a.content],['参与人数',p.expected_participant_count,a.count],...(b.fundId?[['预算',b.approved_amount,b.purchased]]:[]),['成果',f?.expectedOutcomes,a.outcomes]].map(([name,before,after])=>({name,before:before??'—',after:after??'—'}))
})
const options=computed(()=>{
 const r=d.value
 if(r.review)return ['PASS','RETURN']
 if(r.stage==='ARCHIVED'&&store.userInfo.workspace==='SCHOOL' && r.manage)return ['CORRECTION']
 if(!r.owner||!['OPEN','RECTIFY'].includes(r.stage))return []
 if(!r.host && r.status===4)return r.stage==='OPEN'?['EXECUTE']:[]
 return r.stage==='RECTIFY'?['RESUBMIT']:['EXECUTE',...(r.status===4?['SUMMARY']:[])]
})
const keys=computed(()=>{
 const k=action.value,base=Object.keys(labels).slice(0,9)
 if(k==='EXECUTE')return ['phase',...base,'remark']
 if(['SUMMARY','RESUBMIT'].includes(k))return [...base,'completion','organization','outcomes','effect','improvement',...(k==='RESUBMIT'?['rectification']:[])]
 if(k==='CORRECTION')return ['reason','content']
 return k==='RETURN'?['opinion','deadline']:['opinion']
})
const parse=x=>typeof x==='string'?JSON.parse(x):x
async function load(){rows.value=await request.get('/execution')}
async function show(id){
 const row=await request.get('/execution/'+id)
 row.history.forEach(h=>h.payload=parse(h.payload))
 row.route=parse(row.route)
 if(row.archive.snapshot){row.archive.snapshot=parse(row.archive.snapshot);row.materials=row.archive.snapshot}
 d.value=row;visible.value=true
}
function open(k){
 action.value=k
 const last=d.value.history.find(h=>['SUMMARY','RESUBMIT'].includes(h.action))?.payload.form
 const a=m.value.activity || {}
 const initial={leader:d.value.owner_name,count:m.value.stats.effective,location:a.location,
   start:String(a.start_time).replace(' ','T').slice(0,16),end:String(a.end_time).replace(' ','T').slice(0,16),
   ...(k==='EXECUTE'?{}:{...actual.value,...last}),rectification:''}
 form.value=Object.fromEntries(keys.value.map(key=>[key,initial[key]]))
 file.value=null;dialog.value=true
}
async function submit(){
 if(busy.value)return
 if(summary.value && !existingProof.value && !file.value)return ElMessage.warning('请附上现场照片或证明材料')
 if(keys.value.some(k=>!['remark','deadline'].includes(k)&&!String(form.value[k]??'').trim()))return ElMessage.warning('请填写完整信息')
 busy.value=true
 try{
 const body=new FormData()
 body.append('data',new Blob([JSON.stringify({revision:d.value.revision,action:action.value,form:form.value})],{type:'application/json'}))
 if(file.value)body.append('file',file.value)
 await request.post('/execution/'+d.value.id,body)
 dialog.value=false;visible.value=false;ElMessage.success('已提交');await load()
 if(rows.value.some(r=>r.id===d.value.id))await show(d.value.id)
 }finally{busy.value=false}
}
async function archive(){
 await ElMessageBox.confirm('归档后核心资料将锁定，确认继续？')
 await archiveActivity(d.value.id);await load();await show(d.value.id)
}
function saveFile(value,name){
 const a=document.createElement('a')
 a.href=URL.createObjectURL(value instanceof Blob?value:new Blob([JSON.stringify(value,null,2)],{type:'application/json'}))
 a.download=value instanceof Blob?name:name+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
function exportRecord(){saveFile(d.value,d.value.activity_name+'-归档清单')}
async function download(r,result){
 let url='/execution/'+d.value.id+(result?'/results/':'/files/')+r.file_id
 if(result)url=(await request.get(url)).replace(/^\/api/,'')
 saveFile(await request.get(url,{responseType:'blob'}),r.original_name)
}
async function rules(){
 dict.value=await request.get('/execution/rules')
 type.value=d.value?.type_id||dict.value.types[0]?.id
 selectType();config.value=true
}
function selectType(){
 const t=dict.value.types.find(x=>x.id===type.value)||{}
 rule.value={typeId:type.value,school:!!t.school_review,finance:true,delegate:!!t.org_archive,extra:t.extra_org}
}
async function saveRule(){await request.post('/execution/rules',{...rule.value,extra:rule.value.extra||null});config.value=false;ElMessage.success('已保存验收规则')}
onMounted(async()=>{
 if(admin.value)return
 await load()
 if(!route.query.id)return
 await show(route.query.id)
 const requested=route.query.action
 if(ownerView && ['SUMMARY','RESUBMIT'].includes(requested) && options.value.includes(requested))open(requested)
})
</script>
<style scoped>
.bar{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin:12px 0}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:0 18px}
h2,h3{color:#304864}h3{border-left:3px solid #5486be;padding-left:10px;margin-top:24px}
p,pre{white-space:pre-wrap;overflow-wrap:anywhere}
</style>
