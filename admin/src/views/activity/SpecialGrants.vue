<template>
 <el-card v-if="enabled && (!activity || filtered.length)" shadow="never" class="grants">
  <div class="line">
   <strong>{{activity?'相关专项授权':'专项授权与跨组织协同'}}</strong>
   <template v-if="!activity">
    <el-button @click="load">刷新</el-button>
    <el-button v-if="system" type="primary" @click="edit()">新增授权</el-button>
   </template>
  </div>
  <div v-if="!activity" class="line">
   <el-input v-model="q.title" placeholder="活动或立项名称" clearable/>
   <el-input v-model="q.issuerName" placeholder="授权组织" clearable/>
   <el-input v-model="q.recipientName" placeholder="被授权组织" clearable/>
   <el-select v-model="q.kind" clearable placeholder="授权类型"><el-option v-for="(v,k) in kinds" :key="k" :value="k" :label="v"/></el-select>
   <el-date-picker v-model="range" type="daterange" value-format="YYYY-MM-DD" start-placeholder="有效期起" end-placeholder="有效期止"/>
  </div>
  <el-table :data="filtered" v-loading="loading" empty-text="暂无相关授权">
   <el-table-column prop="title" label="活动 / 立项" min-width="160"/>
   <el-table-column prop="issuerName" label="授权组织" min-width="110"/>
   <el-table-column prop="recipientName" label="被授权组织" min-width="115"/>
   <el-table-column label="类型" width="125"><template #default="{row}">{{kinds[row.kind]}}</template></el-table-column>
   <el-table-column label="有效期" width="175"><template #default="{row}">{{fmt(row.starts)}}<br>{{fmt(row.ends)}}</template></el-table-column>
   <el-table-column prop="state" label="状态" width="95"/>
   <el-table-column label="操作" :width="system?205:95"><template #default="{row}">
    <el-button link type="primary" @click="open(row)">详情</el-button>
    <template v-if="system && !['已到期','已撤销'].includes(row.state)">
     <el-button link @click="edit(row)">调整期限</el-button>
     <el-button link type="danger" @click="revoke(row)">撤销</el-button>
    </template>
   </template></el-table-column>
  </el-table>
 </el-card>
 <el-dialog v-model="editing" :title="draft.id?'调整有效期限':'新增专项授权'" width="560px" append-to-body>
  <el-form label-position="top">
   <template v-if="!draft.id">
    <el-form-item label="授权类型"><el-select v-model="draft.kind" @change="draft.target=null">
     <el-option v-for="(v,k) in kinds" :key="k" :value="k" :label="v"/>
    </el-select></el-form-item>
    <el-form-item label="业务目标 · 授权组织由主办方或当前节点确定">
     <el-select v-model="draft.target" filterable>
      <el-option v-for="t in choices" :key="t.target" :value="t.target" :label="t.org_name+' · '+t.title+' #'+t.target"/>
     </el-select>
    </el-form-item>
    <el-form-item label="被授权组织（需有有效组织管理员）">
     <el-select v-model="draft.recipient" filterable>
      <el-option v-for="o in options.organizations" :key="o.id" :value="o.id" :label="o.org_name"/>
     </el-select>
    </el-form-item>
    <el-form-item label="授权原因"><el-input type="textarea" maxlength="500" v-model="draft.reason"/></el-form-item>
   </template>
   <el-form-item label="生效至失效时间"><el-date-picker v-model="period" type="datetimerange" value-format="YYYY-MM-DDTHH:mm:ss"/></el-form-item>
  </el-form>
  <template #footer><el-button type="primary" :loading="busy" @click="save">保存</el-button></template>
 </el-dialog>
 <el-drawer v-model="show" size="640px" title="专项授权详情" append-to-body destroy-on-close>
  <template v-if="item">
   <h3>{{item.title}} · {{kinds[item.kind]}}</h3>
   <p>{{item.issuerName}} → {{item.recipientName}} · {{item.state}}</p>
   <p>授权 #{{item.id}} · {{item.nodeName || (item.acceptance_record?'验收记录':'活动')}} #{{item.approval_node || item.acceptance_record || item.activity_id}}</p>
   <p>{{fmt(item.starts)}} 至 {{fmt(item.ends)}}</p>
   <p>签发人 {{item.issuerUser || item.issued_by}} · {{item.reason}}</p>
   <p v-if="item.revoked">撤销人 {{item.revokedUser || item.revoked_by}} · {{fmt(item.revoked)}}</p>
   <el-button v-if="received && item.approval_node" type="primary" @click="router.push('/applications?applicationId='+item.applicationId)">进入立项审批</el-button>
   <template v-if="brief">
    <el-divider>活动及实施方案</el-divider>
    <p>{{fmt(brief.start_time)}} 至 {{fmt(brief.end_time)}} · {{brief.location}}</p>
    <p>{{brief.description}}</p><p>{{brief.plan || '暂无实施方案'}}</p>
    <p v-for="s in brief.summary" :key="'summary'+s.revision">V{{s.revision}} · 实际参与 {{s.participants}} 人 · 成效 {{s.effect}} · 问题 {{s.problem}} · 建议 {{s.improvement}} {{s.supplement}}</p>
    <el-button v-for="f in brief.evidence" :key="f.file_id" link type="primary" @click="evidence(f)">{{f.revision?'V'+f.revision:'成果'}} · {{f.original_name}}</el-button>
    <p v-for="r in brief.records" :key="r.revision">V{{r.revision}} · {{fmt(r.created)}} · {{r.content}} {{r.outcomes}} {{r.opinion}}</p>
    <el-form v-if="review || execute" label-position="top">
     <template v-if="review">
      <el-form-item label="验收决定"><el-select v-model="action">
       <el-option v-for="(v,k) in decisions" :key="k" :value="k" :label="v"/>
      </el-select></el-form-item>
      <el-form-item label="验收意见"><el-input type="textarea" v-model="form.opinion"/></el-form-item>
      <el-form-item v-if="['RETURN','FAIL'].includes(action)" label="材料补充期限（选填）"><el-date-picker v-model="form.deadline" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss"/></el-form-item>
     </template>
     <template v-else>
      <el-form-item v-for="(v,k) in fields" :key="k" :label="v"><el-input v-model="form[k]"/></el-form-item>
      <el-form-item label="实际时间"><el-date-picker type="datetimerange" v-model="times" value-format="YYYY-MM-DDTHH:mm:ss"/></el-form-item>
      <el-form-item label="参与人数"><el-input-number v-model="form.count" :min="0" :precision="0"/></el-form-item>
      <el-form-item label="本组织执行材料"><input type="file" @change="file=$event.target.files[0]"/></el-form-item>
     </template>
     <el-button type="primary" :loading="busy" @click="submit">{{review?'提交验收意见':'追加本组织执行记录'}}</el-button>
    </el-form>
   </template>
   <el-divider>授权及使用历史</el-divider>
   <p v-for="h in history" :key="h.id">{{fmt(h.created)}} · {{h.real_name || h.actor}} · {{h.operation}}<br>{{fmt(h.starts)}} 至 {{fmt(h.ends)}}</p>
  </template>
 </el-drawer>
</template>
<script setup>
import {computed,ref,onMounted,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {ElMessage,ElMessageBox} from 'element-plus'
import {useUserStore} from '@/stores/user'
import request from '@/utils/request'
import {canAccessRoleTarget} from '@/permissions/roleAccess'
const props=defineProps({activity:Number})
const store=useUserStore(),router=useRouter(),route=useRoute()
const base='/special-grants'
const enabled=computed(()=>canAccessRoleTarget({path:base},store))
const system=computed(()=>store.userInfo.workspace==='SYSTEM')
const kinds={ACTIVITY_VIEW:'活动查看',ACTIVITY_COLLABORATE:'联合承办协同',EXECUTION_MANAGE:'执行管理',APPROVAL_HANDLE:'立项审批',ACCEPTANCE_HANDLE:'活动验收'}
const fields={phase:'执行阶段',location:'实际地点',leader:'执行负责人',content:'执行内容',difference:'方案差异',problem:'问题',solution:'处理措施'}
const decisions={PASS:'验收通过（按规则流转）',RETURN:'退回补充材料'}
const rows=ref([]),loading=ref(false),busy=ref(false),q=ref({}),range=ref([])
const options=ref({targets:[],organizations:[]}),editing=ref(false),draft=ref({}),period=ref([])
const item=ref(),show=ref(false),history=ref([]),brief=ref(),form=ref({}),action=ref(),times=ref([]),file=ref()
const received=computed(()=>!system.value && item.value.state==='有效' && item.value.recipient_org===store.organizationContext.currentOrganizationId)
const review=computed(()=>item.value.kind==='ACCEPTANCE_HANDLE' && brief.value?.stage==='PENDING')
const execute=computed(()=>['ACTIVITY_COLLABORATE','EXECUTION_MANAGE'].includes(item.value.kind) && brief.value?.stage==='OPEN')
const choices=computed(()=>options.value.targets.filter(t=>t.category===(draft.value.kind?.endsWith('_HANDLE')?draft.value.kind:'ACTIVITY')))
const fmt=t=>String(t||'').replace('T',' ').slice(0,16)
const filtered=computed(()=>rows.value.filter(r=>(!props.activity || r.relatedActivity===props.activity)
 && Object.entries(q.value).every(([k,v])=>!v || r[k]?.includes(v))
 && (!range.value?.length || (fmt(r.starts).slice(0,10)<=range.value[1] && fmt(r.ends).slice(0,10)>=range.value[0]))))
async function load(){
 loading.value=true
 try{rows.value=await request.get(base,{params:{activity:props.activity}})}finally{loading.value=false}
}
async function edit(r){
 if(!r) options.value=await request.get(base+'/options')
 draft.value=r?{id:r.id}:{kind:'ACTIVITY_VIEW'}
 period.value=r?[r.starts,r.ends].map(t=>t.replace(' ','T')):[]
 editing.value=true
}
async function save(){
 const d=draft.value
 if(!period.value?.length || (!d.id && (!d.target || !d.recipient || !d.reason?.trim())))return ElMessage.warning('请补全业务目标、组织、原因和有效期')
 busy.value=true
 try{
  const body={...d,starts:period.value[0],ends:period.value[1]}
  if(d.id)await request.put(base+'/'+d.id,body)
  else await request.post(base,body)
  editing.value=false
  await load()
 }finally{busy.value=false}
}
async function revoke(r){
 await ElMessageBox.confirm('撤销后立即停止该授权，确认撤销？','撤销授权')
 await request.post(base+'/'+r.id+'/revoke')
 await load()
}
async function open(r){
 item.value=r;brief.value=null;history.value=[];form.value={};times.value=[];file.value=null;action.value='PASS'
 const url=base+'/'+r.id
 if(received.value && r.activity_id)brief.value=await request.get(url+'/activity/'+r.activity_id)
 history.value=await request.get(url+'/history')
 show.value=true
}
async function submit(){
 const data=new FormData()
 const payload=review.value?{...form.value,assignee:brief.value.creator_id}:{...form.value,start:times.value?.[0],end:times.value?.[1]}
 data.append('data',new Blob([JSON.stringify({revision:brief.value.revision,action:review.value?action.value:'EXECUTE',form:payload})],{type:'application/json'}))
 if(file.value)data.append('file',file.value)
 busy.value=true
 try{
  await request.post(base+'/'+item.value.id+'/activity/'+item.value.activity_id,data)
  show.value=false;ElMessage.success('提交成功');await load()
 }finally{busy.value=false}
}
watch(()=>props.activity,()=>{if(enabled.value)load()})
async function evidence(f){
 const params={grant:item.value.id}
 const base='/execution/'+item.value.activity_id
 const blob=f.revision ? await request.get(base+'/files/'+f.file_id,{params,responseType:'blob'})
   : await request.get((await request.get(base+'/results/'+f.file_id,{params})).replace(/^\/api/,''),{responseType:'blob'})
 const link=document.createElement('a')
 link.href=URL.createObjectURL(blob);link.download=f.original_name;link.click()
 setTimeout(()=>URL.revokeObjectURL(link.href),1000)
}
onMounted(async()=>{
 if(!enabled.value)return
 await load()
 const r=rows.value.find(x=>x.id===Number(route.query.grant))
 if(!props.activity && r)await open(r)
})
</script>
<style scoped>
.grants{margin:12px 0}.line{display:flex;flex-wrap:wrap;gap:10px;align-items:center;margin-bottom:14px}
.line strong{margin-right:auto}.line :is(.el-input,.el-select){width:165px}
p{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.65;color:#44566e}
</style>
