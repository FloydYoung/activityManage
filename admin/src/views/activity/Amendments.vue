<template>
 <el-card shadow="never" v-loading="busy">
  <div class="line"><h2>{{owner?'我的变更申请':'活动变更审批'}}</h2>
   <UpdateRecipients v-if="store.userInfo.workspace!=='SYSTEM'"/>
   <el-button :loading="busy" @click="load">刷新</el-button>
   <template v-if="owner && store.organizationContext?.currentRoles?.includes('ACTIVITY_OWNER')">
    <el-select filterable placeholder="选择正式活动" v-model="activity" style="width:250px">
     <el-option v-for="x in activities" :key="x.id" :label="x.activity_name" :value="x.id"/>
    </el-select>
    <el-button type="primary" :disabled="!activity" @click="open(activity)">创建变更</el-button>
    <el-button @click="router.push('/owner/funds')">预算调整申请</el-button>
   </template>
  </div>
  <el-table :data="rows" empty-text="暂无变更申请">
   <el-table-column prop="activity_name" label="活动"/>
   <el-table-column prop="real_name" label="申请人"/>
   <el-table-column label="类别"><template #default="{row}">{{row.kind==='MAJOR'?'重大变更':'一般变更'}}</template></el-table-column>
   <el-table-column label="进度"><template #default="{row}">{{labels[row.stage]}}</template></el-table-column>
   <el-table-column prop="created" label="创建时间" width="175"/>
   <el-table-column label="操作"><template #default="{row}"><el-button link type="primary" @click="open(row.activity_id,row.id)">{{Number(row.actionable)?'办理':'查看'}}</el-button></template></el-table-column>
  </el-table>
 </el-card>
 <el-drawer v-model="visible" size="min(880px,96vw)" title="活动变更申请" destroy-on-close>
  <template v-if="d">
   <h3>{{d.original.title}} · {{labels[d.stage]||'新申请'}}</h3>
   <el-form v-if="editable" label-position="top">
    <div class="fields">
     <el-form-item v-for="(label,k) in fields" :key="k" :label="label"><el-input v-model="f[k]" :type="['description','plan'].includes(k)?'textarea':'text'" autosize/></el-form-item>
     <el-form-item v-for="(label,k) in dates" :key="k" :label="label"><el-date-picker v-model="f[k]" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm"/></el-form-item>
     <el-form-item label="人数上限（0 不限）"><el-input-number v-model="f.capacity" :min="0" :precision="0"/></el-form-item>
     <el-form-item label="地点"><el-input :disabled="!!f.rooms.length" v-model="f.location"/></el-form-item>
     <el-form-item v-for="(_,i) in f.rooms" :key="i" :label="'预约场地 '+(i+1)">
      <el-select v-model="f.rooms[i]" filterable><el-option v-for="o in d.venues" :key="o.id" :label="o.name" :value="o.id"/></el-select>
     </el-form-item>
     <el-form-item label="主办组织"><el-select v-model="f.host" filterable @change="changeHost">
      <el-option v-for="o in d.organizations" :key="o.id" :label="o.orgName" :value="o.id"/>
     </el-select></el-form-item>
     <el-form-item label="联合承办"><el-select v-model="f.partners" multiple filterable>
      <el-option v-for="o in d.organizations.filter(o=>o.orgType!=='SCHOOL'&&o.id!==f.host)" :key="o.id" :label="o.orgName" :value="o.id"/>
     </el-select></el-form-item>
    </div>
    <el-form-item label="强制参与"><el-switch v-model="f.forced" @change="toggle"/></el-form-item>
    <el-select v-if="f.forced" v-model="f.targets" multiple filterable value-key="scopeKey" placeholder="选择范围">
     <el-option v-for="t in targets" :key="t.scopeType+'-'+t.organizationId+'-'+t.classId" :value="t" :label="t.name"/>
    </el-select>
    <p>范围调整后保留已有报名和签到，符合条件的新成员将自动报名。预算请单独走财务调整流程。</p>
    <el-form-item label="变更原因"><el-input v-model="reason" type="textarea" maxlength="500"/></el-form-item>
   </el-form>
   <p v-else>申请原因 · {{d.reason}}</p>
   <p>现有报名 {{d.registered}} 人 · 预算基准 {{d.original.budget}} 元（只读）</p>
   <AmendmentDiff :snapshot="{original:d.original,proposed:f}" :organizations="d.organizations" :venues="d.venues"/>
   <p v-for="(n,i) in d.route" :key="i">{{i+1}} · {{n.name}} / {{n.step}} {{d.stage==='PENDING'&&i===d.position_no?'（当前）':''}}</p>
   <el-collapse>
    <el-collapse-item v-for="e in d.events" :key="e.id" :title="e.created+' · '+e.real_name+' · '+labels[e.operation]">
     <p>{{e.opinion}}</p><AmendmentDiff :snapshot="e.snapshot" :organizations="d.organizations" :venues="d.venues"/>
    </el-collapse-item>
   </el-collapse>
   <el-checkbox v-if="d.can && d.position_no===d.route.length-1" v-model="ack">要求学生确认知悉（不影响报名）</el-checkbox>
   <el-input v-if="d.can" v-model="opinion" type="textarea" placeholder="请填写审批意见" maxlength="1000"/>
  </template>
  <template #footer>
   <el-button v-for="op in actions" :key="op" :disabled="busy" :type="['SUBMIT','APPROVE'].includes(op)?'primary':'default'" @click="act(op)">{{labels[op]}}</el-button>
  </template>
 </el-drawer>
</template>
<script setup>
import {ref,computed,onMounted} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {ElMessage,ElMessageBox} from 'element-plus'
import {useUserStore} from '@/stores/user'
import request from '@/utils/request'
import AmendmentDiff from './AmendmentDiff.vue'
import UpdateRecipients from './UpdateRecipients.vue'
const ack=ref(false)
const labels={SAVE:'保存草稿',SUBMIT:'提交审批',APPROVE:'通过',RETURN:'退回修改',REJECT:'驳回',WITHDRAW:'撤回',DRAFT:'草稿',PENDING:'审批中',APPROVED:'已生效',RETURNED:'待修改',REJECTED:'已驳回',WITHDRAWN:'已撤回'}
const fields={title:'活动名称',contact:'联系方式',description:'活动简介',plan:'核心实施方案',material:'材料链接或说明'}
const dates={start:'活动开始',end:'活动结束',signupStart:'报名开始',signupEnd:'报名截止'}
const route=useRoute(),router=useRouter(),store=useUserStore(),base='/amendments'
const owner=computed(()=>store.userInfo.workspace==='OWNER')
const rows=ref([]),activities=ref([]),activity=ref(),d=ref(),f=ref(),visible=ref(false),busy=ref(false),reason=ref(''),opinion=ref(''),targets=ref([])
const editable=computed(()=>owner.value&&[undefined,'DRAFT','RETURNED','WITHDRAWN'].includes(d.value?.stage))
const actions=computed(()=>editable.value?['SAVE','SUBMIT']:d.value?.can?['APPROVE','RETURN','REJECT']:owner.value&&d.value?.stage==='PENDING'?['WITHDRAW']:[])
async function load(){
 const result=await request.get(base)
 rows.value=result.rows;activities.value=result.activities;activity.value=null
}
const keyed=rows=>rows.map(t=>({...t,scopeKey:[t.scopeType,t.organizationId,t.classId].join(':')}))
async function toggle(){
 if(!f.value.forced){f.value.targets=[];return}
 targets.value=keyed(await request.get(base+'/'+d.value.activity_id+'/targets',{params:{host:f.value.host}}))
}
function changeHost(){f.value.targets=[];f.value.partners=f.value.partners.filter(i=>i!==f.value.host);toggle()}
async function open(key,id){
 const result=await request.get(base+'/'+key,{params:{id}})
 d.value={...result,activity_id:key};f.value=JSON.parse(JSON.stringify(result.proposed||result.original))
 if(editable.value && result.baseline)d.value.original=result.baseline
 ack.value=result.kind==='MAJOR'
 reason.value=result.reason||'';opinion.value='';targets.value=f.value.targets=keyed(f.value.targets)
 visible.value=true
 if(editable.value&&f.value.forced)await toggle()
}
async function act(operation){
 if(operation!=='SAVE')await ElMessageBox.confirm('确认'+labels[operation]+'？','活动变更')
 busy.value=true
 try{
  await request.post(base+'/'+d.value.activity_id,{id:d.value.id||0,revision:d.value.revision||0,operation,requireAck:ack.value,baseline:d.value.baseline,form:{...f.value,targets:f.value.targets.map(({scopeKey,...t})=>t)},reason:d.value.can?opinion.value:reason.value})
  visible.value=false;ElMessage.success('操作成功');await load()
 }finally{busy.value=false}
}
onMounted(async()=>{
 await load()
 const found=rows.value.find(r=>r.id===Number(route.query.id)||r.activity_id===Number(route.query.activity)&&['DRAFT','PENDING','WITHDRAWN','RETURNED'].includes(r.stage))
 if(found)await open(found.activity_id,found.id)
 else if(route.query.activity)await open(Number(route.query.activity))
})
</script>
<style scoped>
.line{display:flex;align-items:center;gap:12px;margin-bottom:16px}.line h2{margin-right:auto}
.fields{display:grid;grid-template-columns:1fr 1fr;gap:0 18px}
p{color:#506883;line-height:1.7}.el-collapse{margin:18px 0}
</style>
