<script setup>
import PermissionDrawer from './PermissionDrawer.vue'
import RoleBatchDrawer from './RoleBatchDrawer.vue'
import AssignmentTable from './AssignmentTable.vue'
import AssignmentHistory from './AssignmentHistory.vue'
import { assignments, roleImpact } from '@/api/roleAssignment'
import { types, ranges } from './assignmentView'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import {computed,ref,onMounted} from 'vue'
import {ElMessage,ElMessageBox} from 'element-plus'
import request from '@/utils/request'
const permissions=ref(),batch=ref()
const props=defineProps({org:Boolean})
const url='/system/role/catalog'
const labels={code:'角色编码',name:'角色名称',description:'说明',scope:'作用域',source:'来源',types:'适用组织类型',enabled:'状态',sort_order:'排序',users:'人数',organizations:'组织数',createdBy:'创建人',created:'创建时间',updatedBy:'修改人',updated:'修改时间',version:'版本',deleted:'已删除'}
const scopes=Object.fromEntries(['SELF','CURRENT_ORGANIZATION','ORGANIZATION_AND_DESCENDANTS'].map(k=>[k,ranges[k]]))
labels.maxDataScope='最大数据范围'
labels.grantsCount='有效授权记录数'
labels.permissionCount='权限数量'
function display(k,v){
 if(v==null)return '未记录'
 if(['created','updated'].includes(k))return String(v).replace('T',' ').slice(0,16)
 if(k==='enabled')return +v?'启用':'停用'
 if(k==='deleted')return +v?'是':'否'
 if(k==='types')return v.split(',').map(x=>types[x]).join('、')||'—'
 if(k==='maxDataScope')return scopes[v]||'—'
 if(k==='scope'||k==='source')return ({GLOBAL:'全局',ORGANIZATION:'组织',BUILT_IN:'系统内置',CUSTOM:'自定义角色'})[v]||'—'
 return v===''?'—':v
}
const data=ref([]),loading=ref(false),error=ref(false),page=ref(1),query=ref({})
const list=computed(()=>data.value.filter(r=>Object.entries(query.value).every(([k,v])=>v==null||v===''||(k==='types'?r.types.split(',').includes(v):String(r[k]).includes(String(v).trim())))))
async function load(){
 loading.value=true
 try{data.value=await request.get(url,{params:{organization:props.org}});error.value=false;page.value=Math.min(page.value,Math.ceil(list.value.length/10)||1)}
 catch{error.value=true}finally{loading.value=false}
}
defineExpose({load})
onMounted(load)
const dialog=ref(false),form=ref({}),busy=ref(false),current=ref({}),drawer=ref(''),items=ref([]),pending=ref(false),failed=ref(false)
const original=ref('')
const activeOnly=ref(true)
const fields=computed(()=>Object.entries(labels).filter(([key])=>{
 if(key==='maxDataScope')return props.org&&!current.value.base_id
 return props.org||!['types','organizations'].includes(key)
}))
async function leave(){
 if(busy.value)return false
 if(!dialog.value||original.value===JSON.stringify(form.value))return true
 return ElMessageBox.confirm('放弃未保存的角色修改？','取消编辑',{type:'warning'}).then(()=>true,()=>false)
}
onBeforeRouteLeave(leave)
onBeforeRouteUpdate(leave)
async function cancel(){if(await leave())dialog.value=false}
function edit(r={}){
 current.value=r
 form.value={scope:props.org?'ORGANIZATION':'GLOBAL',code:r.code||'',name:r.name||'',description:r.description||'',sort:r.sort_order??0,enabled:r.enabled??1,types:r.types?r.types.split(','):[],version:r.version}
 if(props.org&&!r.base_id)form.value.maxDataScope=r.maxDataScope||'SELF'
 original.value=JSON.stringify(form.value)
 dialog.value=true
}
const impact=ref(null),affected=ref([]),impactPage=ref(1),impactStatus=ref('ACTIVE'),checking=ref(false),impactError=ref('')
let affectedSeq=0
async function listAffected(number=1){
 const token=++affectedSeq
 const r=current.value
 checking.value=true
 impactPage.value=number
 impactError.value=''
 affected.value=[]
 try{
  const result=await assignments({scope:r.scope,source:r.source,directoryId:r.id,status:impactStatus.value,page:number,size:8})
  if(token===affectedSeq)affected.value=result.rows
 }catch(e){if(token===affectedSeq)impactError.value=e.message||'加载受影响的用户失败'}
 finally{if(token===affectedSeq)checking.value=false}
}
async function save(remove=false,confirmed=false){
 if(busy.value)return
 const r=current.value,f=form.value
 if(!remove&&(!f.name.trim()||!/^[A-Z][A-Z0-9_]{0,49}$/.test(f.code.trim())||props.org&&!f.types.length||f.sort==null))return ElMessage.warning('请填写角色名称、合法编码、排序和适用范围')
 busy.value=true
 try{
 if(!confirmed&&(remove||r.enabled===1&&!f.enabled)){
  const info=await roleImpact(r.id)
  if(remove){
   if(info.blockingCount)return ElMessage.warning('仍有 '+info.blockingCount+' 条未解除的授权，请先在关联用户中处理。')
   await ElMessageBox.confirm('确认删除「'+r.name+'」？该角色将无法再分配，历史记录仍会保留。','删除角色',{type:'warning'})
  }else{
   impact.value=info
   impactStatus.value=info.grantsCount?'ACTIVE':'PENDING'
   await listAffected()
   return
  }
 }
 const body={...f,types:f.types.join(',')}
 if(remove)await request.delete(url+'/'+r.id,{data:{version:r.version}})
 else if(r.id)await request.put(url+'/'+r.id,body)
 else await request.post(url,body)
 impact.value=null
 dialog.value=false
 ElMessage.success('操作成功')
 await load()
 }catch(e){if(e!=='cancel'&&e!=='close')ElMessage.error(e.message||'操作失败')}finally{busy.value=false}
}
function quick(r,remove){edit(r);dialog.value=false;form.value.enabled=1-r.enabled;save(remove)}
let seq=0
async function open(r,tab){
 if(busy.value)return
 const n=++seq
 current.value=r;drawer.value=tab;items.value=[];activeOnly.value=!!r.users;failed.value=false;pending.value=false
 if(tab!=='操作历史')return
 pending.value=true
 try{const result=await request.get(url+'/'+r.id+'/changes');if(seq===n)items.value=result}
 catch{if(seq===n)failed.value=true}finally{if(seq===n)pending.value=false}
}
function snapshot(v){
 if(!v)return '无'
 const obj=typeof v==='string'?JSON.parse(v):v
 if(obj.codes)return obj.codes.join('、')||'无权限'
 if(obj.max_data_scope)obj.maxDataScope=obj.max_data_scope
 return Object.keys(labels).filter(k=>k in obj).map(k=>labels[k]+' '+display(k,obj[k])).join(' · ')
}
</script>
<template>
<PermissionDrawer ref="permissions" @saved="load"/>
<RoleBatchDrawer ref="batch" @saved="load"/>
<el-card shadow="never" v-loading="loading || (busy && !dialog && !impact)" class="catalog">
<div class="tools">
<el-button type="primary" @click="edit()">新增角色</el-button>
<el-input v-for="k in ['name','code']" :key="k" v-model="query[k]" :placeholder="labels[k]" clearable @input="page=1"/>
<el-select v-for="(options,k) in {source:{BUILT_IN:'系统内置',CUSTOM:'自定义角色'},enabled:{1:'启用',0:'停用'},...(org?{types}:{})}" :key="k" v-model="query[k]" :placeholder="labels[k]" clearable @change="page=1">
<el-option v-for="(label,value) in options" :key="value" :label="label" :value="value"/>
</el-select>
<el-button @click="page=1;load()">查询</el-button><el-button @click="query={};page=1">重置</el-button>
<el-button @click="$router.push(org?'/platform/grants':'/platform/assign')">{{org?'组织角色授权':'用户角色分配'}}</el-button>
</div>
<p>内置角色禁止停用或删除。自定义角色在对应工作空间按已接入的权限生效。人数按有效授权去重。{{org?'负责人组织范围在组织授权页维护。':''}}</p>
<el-button v-if="error" @click="load">加载失败，点击重试</el-button>
<el-table v-else :data="list.slice(page*10-10,page*10)" empty-text="暂无匹配角色">
<el-table-column label="角色名称" width="155" fixed><template #default="{row:r}"><el-button link type="primary" @click="open(r,'详情')">{{r.name}}</el-button></template></el-table-column>
<el-table-column v-for="k in ['code','description','source',...(org?['types','organizations']:[]),'sort_order','enabled','created']" :key="k" :label="labels[k]" :min-width="['enabled','sort_order','organizations'].includes(k)?80:165" show-overflow-tooltip>
<template #default="{row:r}"><el-tag v-if="k==='source'" :type="r.base_id?'primary':'success'">{{display(k,r[k])}}</el-tag><template v-else>{{display(k,r[k])}}</template></template>
</el-table-column>
<el-table-column :label="org?'已授权人数':'使用人数'" width="110"><template #default="{row:r}"><el-button link type="primary" @click="open(r,'关联用户')">{{r.users}}</el-button></template></el-table-column>
<el-table-column fixed="right" label="操作" width="292"><template #default="{row:r}">
<div class="operations">
<el-button link type="primary" :disabled="!r.enabled||busy||r.base_id&&r.code==='STUDENT'"
           :title="r.base_id&&r.code==='STUDENT'?'学生身份随学籍档案维护':''" @click="batch.open(r)">分配用户</el-button>
<el-button link type="primary" @click="permissions.open(r)">查看权限</el-button>
<el-button v-if="!r.base_id" link type="primary" @click="permissions.open(r,true)">配置权限</el-button>
<el-button link :disabled="busy" @click="edit(r)">编辑</el-button><el-button link @click="open(r,'关联用户')">查看用户</el-button>
<el-button link @click="open(r,'授权历史')">授权历史</el-button><el-button link @click="open(r,'操作历史')">操作历史</el-button>
<el-button link :disabled="!!r.base_id||busy" @click="quick(r,false)">{{r.enabled?'停用':'启用'}}</el-button>
<el-button link type="danger" :disabled="!!r.base_id||busy" @click="quick(r,true)">删除</el-button>
</div>
</template></el-table-column></el-table>
<el-pagination v-model:current-page="page" :total="list.length" layout="total,prev,pager,next"/>
</el-card>

<el-dialog v-model="dialog" :before-close="cancel" :title="current.id?'编辑角色':'新增角色'" width="520px">
<el-form label-width="110px" :disabled="busy">
<el-form-item label="作用域">{{display('scope',form.scope)}}</el-form-item>
<el-form-item required label="角色名称"><el-input v-model.trim="form.name" maxlength="50" show-word-limit/></el-form-item>
<el-form-item required label="角色编码"><el-input v-model.trim="form.code" maxlength="50" :disabled="!!current.id" placeholder="大写字母开头，仅大写字母、数字、下划线"/></el-form-item>
<el-form-item label="说明"><el-input type="textarea" v-model="form.description" maxlength="200" show-word-limit/></el-form-item>
<el-form-item v-if="org" required label="适用组织"><el-select multiple v-model="form.types" :disabled="!!current.base_id"><el-option v-for="(label,value) in types" :key="value" :value="value" :label="label"/></el-select></el-form-item>
<el-form-item v-if="org&&!current.base_id" required label="最大数据范围">
  <el-select v-model="form.maxDataScope">
    <el-option v-for="(label,value) in scopes" :key="value" :label="label" :value="value"/>
  </el-select>
  <small>单次授权还受组织边界限制。系和职能部门不可授予下级范围。</small>
</el-form-item>
<el-form-item label="显示排序"><el-input-number v-model="form.sort" :precision="0" :min="0" :max="99999"/></el-form-item>
<el-form-item label="启用"><el-switch v-model="form.enabled" :active-value="1" :inactive-value="0" :disabled="!!current.base_id"/></el-form-item>
</el-form>
<template #footer><el-button @click="cancel">取消</el-button><el-button type="primary" :loading="busy" @click="save()">保存</el-button></template>
</el-dialog>
<el-dialog v-if="impact" :model-value="true" :title="'停用角色 · '+current.name" width="min(740px,95vw)"
           :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" @close="impact=null">
  <el-alert title="停用后不能新增授权，现有授权不再有效。重新启用时会校验账号、组织归属和有效期，已撤销或过期的授权不会恢复。" type="warning" :closable="false"/>
  <p>关联用户 {{impact.linkedUsers}} 人，关联组织 {{impact.linkedOrganizations}} 个，当前有效授权 {{impact.grantsCount}} 条。</p>
  <el-radio-group v-model="impactStatus" @change="listAffected()">
    <el-radio-button value="ACTIVE">生效中（{{impact.grantsCount}}）</el-radio-button>
    <el-radio-button value="PENDING">未生效（{{impact.pendingCount}}）</el-radio-button>
  </el-radio-group>
  <el-button v-if="impactError" link type="primary" @click="listAffected(impactPage)">{{impactError}}，点击重试</el-button>
  <el-table v-else v-loading="checking" :data="affected" empty-text="暂无受影响用户">
    <el-table-column prop="realName" label="姓名"/>
    <el-table-column prop="username" label="账号"/>
    <el-table-column v-if="org" prop="orgName" label="授权组织"/>
  </el-table>
  <el-pagination :current-page="impactPage" :page-size="8" :total="impactStatus==='ACTIVE'?impact.grantsCount:impact.pendingCount"
                 layout="total,prev,pager,next" @current-change="listAffected"/>
  <template #footer>
    <el-button :disabled="busy" @click="impact=null">取消</el-button>
    <el-button type="danger" :disabled="checking||!!impactError" :loading="busy" @click="save(false,true)">确认停用</el-button>
  </template>
</el-dialog>
<el-drawer :model-value="!!drawer" @close="drawer=''" :title="current.name+' · '+drawer" size="min(1280px,95vw)" destroy-on-close>
<el-descriptions v-if="drawer==='详情'" border :column="2"><el-descriptions-item v-for="[k,label] in fields" :key="k" :label="label">{{display(k,current[k])}}</el-descriptions-item></el-descriptions>
<el-button v-else-if="failed" @click="open(current,drawer)">加载失败，重试</el-button>
<template v-else-if="drawer==='关联用户'">
<el-switch v-model="activeOnly" active-text="仅有效授权" inactive-text="全部授权" />
<p>每条授权单独展示，同一用户在多个组织获得授权时会显示多条记录。</p>
<AssignmentTable :key="String(activeOnly)" :directory-id="current.id" :scope="current.scope" :source="current.source" :status="activeOnly?'ACTIVE':undefined" @changed="load" />
</template>
<AssignmentHistory v-else-if="drawer==='授权历史'" :directory-id="current.id" :scope="current.scope" :source="current.source" />
<el-table v-else v-loading="pending" :data="items" empty-text="暂无操作记录">
<el-table-column prop="username" label="操作人"/><el-table-column prop="operation" label="操作"/>
<el-table-column label="时间"><template #default="{row}">{{display('created',row.created)}}</template></el-table-column>
<el-table-column v-for="k in ['before_data','after_data']" :key="k" :label="k==='before_data'?'操作前':'操作后'" min-width="230"><template #default="{row}">{{snapshot(row[k])}}</template></el-table-column>
</el-table>
</el-drawer>
</template>
<style scoped>
.tools{display:flex;gap:10px;flex-wrap:wrap}.tools .el-input,.tools .el-select{width:160px}.el-pagination{margin-top:16px}p{color:#516780;font-size:14px}
.operations{display:flex;gap:7px 10px;flex-wrap:wrap}.operations .el-button{margin:0}
.catalog{min-width:0}
</style>
