<template>
  <el-button @click="show">审批规则</el-button>
  <el-drawer v-model="visible" :title="finance?'财务审批规则':'立项审批规则'" size="min(920px, 96vw)" append-to-body>
    <el-alert :closable="false" :title="finance?'预算含下限、不含上限。':'优先级数字小者优先，同级先匹配具体活动类型，再匹配具体组织，仍冲突时拒绝提交。预算含下限、不含上限。'" />
    <section v-if="!finance" class="checks">
      <h3>组织审批人员 · 多人任选一人办理</h3>
      <el-select v-model="host" filterable placeholder="选择主办组织" style="width:240px">
        <el-option v-for="o in managed" :key="o.id" :label="o.orgName" :value="o.id"/>
      </el-select>
      <el-button v-if="system" link type="primary" @click="router.push('/platform/grants')">新增组织 ADMIN</el-button>
      <el-button link @click="router.push('/special-grants')">指定节点专项授权</el-button>
      <p>沿用有效组织 ADMIN。专项人员还可办理本职能部门被指定的额外节点。撤销仅影响本组织审批资格。</p>
      <el-table :data="people" empty-text="尚无组织 ADMIN，请联系系统管理员配置" max-height="220">
        <el-table-column prop="displayName" label="姓名"/>
        <el-table-column label="所属组织">{{orgName(host)}}</el-table-column>
        <el-table-column prop="validity" label="状态"/>
        <el-table-column label="专项" width="75"><template #default="{row}"><el-switch v-model="row.special" :disabled="selected?.orgType!=='FUNCTIONAL_DEPARTMENT'"/></template></el-table-column>
        <el-table-column label="失效时间" width="232"><template #default="{row}"><el-date-picker type="datetime" v-model="row.expires" value-format="YYYY-MM-DD HH:mm:ss" placeholder="长期有效"/></template></el-table-column>
        <el-table-column label="操作" width="120"><template #default="{row}">
          <el-button link type="primary" @click="configure(row,true)">{{row.validity==='有效'?'保存':'授权'}}</el-button>
          <el-button link type="danger" v-if="row.validity==='有效'" @click="configure(row,false)">撤销</el-button>
        </template></el-table-column>
      </el-table>
      <h3>已保存规则 · 路线预览与完整性检查</h3>
      <div class="fields">
        <el-select v-model="activityType" placeholder="选择活动类型"><el-option v-for="t in types" :key="t.id" :value="t.id" :label="t.typeName"/></el-select>
        <el-input v-model="amount" placeholder="预算金额（元）"/>
        <el-button @click="inspect" :disabled="!ready">重新检查</el-button>
      </div>
      <p v-if="!ready">请选择主办组织、活动类型并输入非负预算（最多两位小数）。</p>
      <template v-if="report">
        <el-alert v-for="msg in report.issues" :key="msg" type="warning" :closable="false" :title="msg"/>
        <p v-if="report.route">匹配规则 · {{report.route.name}}（预览未扣除申请人）</p>
        <div v-for="(n,i) in report.route?.nodes" :key="i">
          {{i+1}} · {{n.step}} → {{n.name}}
          <el-tag :type="n.count?'success':'danger'">{{n.count?n.count+' 人可选':'缺少有效审批人员'}}</el-tag>
          <el-button v-if="scope.includes(n.org)" link type="primary" @click="host=n.org">配置人员</el-button>
        </div>
        <el-button link type="primary" @click="edit()">为当前组织新建规则</el-button>
      </template>
    </section>
    <el-select v-model="orgFilter" clearable filterable placeholder="按适用组织筛选" style="width:260px;margin:12px 0">
      <el-option v-for="o in props.orgs" :key="o.id" :value="o.id" :label="o.orgName+' · '+o.orgCode"/>
    </el-select>
    <el-table :data="filteredList" max-height="300" stripe>
      <el-table-column prop="id" label="编号" width="60"/>
      <el-table-column prop="rule.name" label="规则"/>
      <el-table-column label="主办"><template #default="{row}">{{labels[row.rule.type]}}</template></el-table-column>
      <el-table-column label="适用组织" min-width="180"><template #default="{row}">{{row.rule.organizationId ? orgName(row.rule.organizationId) : '组织类型通用'}}</template></el-table-column>
      <el-table-column prop="rule.priority" label="优先级" width="85"/>
      <el-table-column label="审批路线" min-width="240"><template #default="{row}">{{row.rule.steps.map(s=>labels[s.type]+' · '+(s.organizationId?orgName(s.organizationId):'按主办层级')).join(' → ')}}</template></el-table-column>
      <el-table-column label="冲突" width="85"><template #default="{row}"><el-tag v-if="conflict(row)" type="danger">条件重叠</el-tag><span v-else>—</span></template></el-table-column>
      <el-table-column label="预算区间"><template #default="{row}">[{{row.rule.min}}, {{row.rule.max || '∞'}})</template></el-table-column>
      <el-table-column label="状态"><template #default="{row}">{{row.rule.enabled?'启用':'停用'}}</template></el-table-column>
      <el-table-column label="操作"><template #default="{row}"><el-button link type="primary" @click="edit(row)">编辑</el-button></template></el-table-column>
    </el-table>
    <el-button style="margin:16px 0" @click="edit()">新建规则</el-button>
    <el-form v-if="form" label-position="top">
      <div class="fields">
        <el-form-item label="规则名称"><el-input v-model="form.name" maxlength="100"/></el-form-item>
        <el-form-item label="主办组织类型"><el-select v-model="form.type" @change="preset">
          <el-option v-for="(v,k) in labels" :key="k" :value="k" :label="v"/>
        </el-select></el-form-item>
        <el-form-item v-if="!finance" label="适用组织"><el-select v-model="form.organizationId" clearable filterable placeholder="不选表示该类型通用">
          <el-option v-for="o in managed.filter(o=>o.orgType===form.type)" :key="o.id" :value="o.id" :label="o.orgName+' · '+o.orgCode"/>
        </el-select></el-form-item>
        <el-form-item label="活动类型"><el-select v-model="form.activityTypeId" clearable placeholder="全部类型">
          <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id"/>
        </el-select></el-form-item>
        <el-form-item label="预算下限（元）"><el-input v-model="form.min"/></el-form-item>
        <el-form-item label="预算上限（元）"><el-input v-model="form.max" placeholder="不限"/></el-form-item>
        <el-form-item label="优先级"><el-input-number v-model="form.priority" :precision="0" /></el-form-item>
      </div>
      <el-checkbox v-model="form.enabled">启用规则</el-checkbox>
      <el-checkbox v-if="!finance" v-model="form.allowWithdraw">已有节点通过后仍可撤回</el-checkbox>
      <el-checkbox v-if="!finance" :disabled="!system" v-model="form.allowGlobal">例外允许平台管理员参与本规则的审批节点</el-checkbox>
      <h3>审批顺序</h3>
      <p>默认沿主办组织上级链查找。可选固定组织作为额外节点。每级由一名有效{{finance?'财务审批人员':'管理员'}}办理，申请人回避。</p>
      <div v-for="(s,i) in form.steps" :key="i" class="step">
        {{i+1}}
        <el-input v-model="s.name" maxlength="100" placeholder="节点名称"/>
        <el-select v-model="s.type" @change="s.organizationId=null">
          <el-option v-for="(v,k) in labels" :key="k" :value="k" :label="v"/>
        </el-select>
        <el-select v-model="s.organizationId" clearable filterable placeholder="按主办层级">
          <el-option v-for="o in orgs.filter(o=>o.orgType===s.type)" :key="o.id" :label="o.orgName+' · '+o.orgCode" :value="o.id"/>
        </el-select>
        <el-button link :disabled="!i" @click="form.steps.splice(i-1,0,...form.steps.splice(i,1))">上移</el-button>
        <el-button link type="danger" @click="form.steps.splice(i,1)">移除</el-button>
      </div>
      <el-button @click="form.steps.push(step('SCHOOL'))">添加节点</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存规则</el-button>
    </el-form>
  </el-drawer>
</template>
<script setup>
import { computed, ref, watch } from 'vue'
import request from '@/utils/request'
import {useUserStore} from '@/stores/user'
import {useRouter} from 'vue-router'
import {ElMessageBox} from 'element-plus'
import { ElMessage } from 'element-plus'
import { rules, saveRule } from '@/api/approval'
import * as fund from '@/api/fund'
const props=defineProps({ types:Array, orgs:Array, finance:Boolean })
const visible=ref(false), list=ref([]), form=ref(null), saving=ref(false)
const orgFilter=ref(null)
const store=useUserStore(),router=useRouter()
const system=computed(()=>store.userInfo.workspace==='SYSTEM')
const scope=ref([]),host=ref(),people=ref([]),report=ref(),activityType=ref(),amount=ref('0')
const managed=computed(()=>props.orgs.filter(o=>scope.value.includes(o.id)))
const selected=computed(()=>managed.value.find(o=>o.id===host.value))
const ready=computed(()=>host.value && activityType.value && /^[0-9]{1,16}([.][0-9]{1,2})?$/.test(amount.value))
let seq=0,timer
async function inspect(){
  const key=++seq
  report.value=null
  if(!ready.value)return
  const data=await request.get('/activity-approval/preview',{params:{org:host.value,type:activityType.value,amount:amount.value}})
  if(key===seq)report.value=data
}
async function staff(){
  const org=host.value
  people.value=[]
  if(!org)return
  const data=await request.get('/activity-approval/staff',{params:{org}})
  if(org===host.value)people.value=data.map(r=>({...r,special:!!Number(r.special)}))
}
watch(host,staff)
watch([host,activityType,amount],()=>{seq++;report.value=null;clearTimeout(timer);timer=setTimeout(inspect,300)})
async function configure(row,enabled){
  const org=host.value
  await ElMessageBox.confirm((enabled?'确认保存':'确认撤销')+row.displayName+'在'+orgName(org)+'的审批资格？')
  await request.post('/activity-approval/staff',{org,person:row.user_id,enabled,special:row.special,expires:row.expires})
  await staff()
  await inspect()
}

const filteredList=computed(()=>list.value.filter(x=>orgFilter.value==null||x.rule.organizationId===orgFilter.value))
const labels={DEPARTMENT:'系',COLLEGE:'学院',FUNCTIONAL_DEPARTMENT:'职能部门',SCHOOL:'学校'}
const orgName=id=>props.orgs.find(o=>o.id===id)?.orgName || '组织不可用'
function conflict(row) {
  return list.value.some(other=>other.id!==row.id && other.rule.enabled && row.rule.enabled
    && other.rule.type===row.rule.type && other.rule.organizationId===row.rule.organizationId
    && other.rule.activityTypeId===row.rule.activityTypeId && other.rule.priority===row.rule.priority
    && Number(other.rule.min)<Number(row.rule.max||Infinity)
    && Number(row.rule.min)<Number(other.rule.max||Infinity))
}
const step=type=>({type,name:labels[type]+'审批'})
defineExpose({show})
async function show(org) {
  list.value=await (props.finance ? fund.rules : rules)()
  if(!props.finance){
    scope.value=await request.get('/activity-approval/scope')
    const next=scope.value.includes(org)?org:selected.value?.id || managed.value[0]?.id
    if(next===host.value)await staff()
    host.value=next
    activityType.value??=props.types[0]?.id
    await inspect()
  }
  form.value=null
  visible.value=true
}
function edit(row) {
  form.value=row ? {...JSON.parse(JSON.stringify(row.rule)),id:row.id}
    : {name:'',type:'COLLEGE',organizationId:null,min:'0',priority:10,enabled:true,allowWithdraw:false,allowGlobal:false,steps:[step('COLLEGE')]}
  if(!row && selected.value && !props.finance){
    form.value.type=selected.value.orgType
    preset(form.value.type)
    form.value.organizationId=host.value
  }
}
function preset(type) {
  if(!props.finance)form.value.organizationId=null
  form.value.steps=(type==='DEPARTMENT'?['DEPARTMENT','COLLEGE']:[type]).map(step)
}
async function save() {
  const f=form.value
  if(!props.finance && !system.value && !f.organizationId)return ElMessage.warning('请指定授权范围内的主办组织')
  if(!f.name.trim() || !f.steps.length || f.steps.some(s=>!s.name.trim())) return ElMessage.warning('请填写规则和审批节点名称')
  if(!props.finance){
    const target=f.organizationId?orgName(f.organizationId):labels[f.type]+'通用'
    await ElMessageBox.confirm('确认保存「'+f.name+'」？适用范围为'+target+'，优先级 '+f.priority+'，状态为'+(f.enabled?'启用':'停用')+'。已提交审批实例保持不变。','确认审批规则')
  }
  saving.value=true
  try {
    await (props.finance ? fund.saveRule : saveRule)({...f,max:f.max || null})
    ElMessage.success('规则已保存')
    await show()
  } finally { saving.value=false }
}
</script>
<style scoped>
.checks{margin:14px 0;padding:12px;background:#f4f8fc;border-radius:8px;line-height:2}
.fields { display:grid; grid-template-columns:repeat(3,minmax(0,1fr));gap:0 14px }
.step { display:grid; grid-template-columns:24px 1fr 1fr 1.4fr 48px 60px;gap:8px;align-items:center;margin:10px 0 }
p { color:#526982;font-size:14px }
</style>
