<script setup>
import {ref,computed} from 'vue'
import {onBeforeRouteLeave,onBeforeRouteUpdate} from 'vue-router'
import {ElMessage,ElMessageBox} from 'element-plus'
import request from '@/utils/request'
const emit=defineEmits(['saved'])
const visible=ref(false), busy=ref(false), failed=ref(false), data=ref(), editing=ref(false)
const selected=ref(new Set()), keyword=ref(''), group=ref(''), selectedOnly=ref(false), expanded=ref([])
const history=ref(null), page=ref(1), role=computed(()=>data.value?.role)
const entries=computed(()=>data.value?.entries||[])
const state=e=>e.category
const category=ref('全部权限'),onlyEditable=ref(false)
const categories=['普通动态权限','条件动态权限','内置保护权限','暂未接入','模块目录']
const counts=computed(()=>categories.map(k=>k+' '+entries.value.filter(e=>state(e)===k).length).join('　'))
const modules=computed(()=>entries.value.filter(e=>e.kind==='MODULE'))
const labels=codes=>codes.map(c=>entries.value.find(e=>e.code===c)?.title||c).join('、')||'无'
const diff=computed(()=>{
 const old=data.value?.codes||[], now=[...selected.value]
 return {新增:now.filter(c=>!old.includes(c)),移除:old.filter(c=>!selected.value.has(c)),保留:old.filter(c=>selected.value.has(c))}
})
const dirty=computed(()=>editing.value&&(diff.value.新增.length+diff.value.移除.length)>0)
const children=c=>entries.value.filter(e=>e.parentCode===c)
const branch=c=>children(c).flatMap(e=>[e,...children(e.code)])
const choices=c=>branch(c).filter(e=>e.editable&&match(e))
const count=c=>choices(c).filter(e=>selected.value.has(e.code)).length
const match=e=>(category.value==='全部权限'||category.value===e.category||(category.value==='已接入'&&e.integrated))&&
 (!onlyEditable.value||e.editable)&&(!selectedOnly.value||selected.value.has(e.code))&&(e.code+e.title).toLowerCase().includes(keyword.value.trim().toLowerCase())
const shown=computed(()=>modules.value.filter(m=>(!group.value||m.code===group.value)&&branch(m.code).some(match)))
const expand=()=>expanded.value=modules.value.map(m=>m.code)
function reset(){selected.value=new Set(data.value.codes)}
const filtered=computed(()=>entries.value.filter(e=>match(e)&&(!group.value||branch(group.value).includes(e))))
function all(nodes,check){
 const options=nodes.filter(e=>e.editable)
 if(check){
  for(const e of options){
   if(e.kind==='ACTION')selected.value.add(e.parentCode)
   selected.value.add(e.code)
  }
  return
 }
 // 保留未被筛选命中的操作及其必需的父页面。
 for(const e of options)if(e.kind==='ACTION')selected.value.delete(e.code)
 for(const e of options)if(e.kind==='PAGE'&&!children(e.code).some(a=>selected.value.has(a.code)))selected.value.delete(e.code)
}
async function toggle(e,check){
 if(!editing.value||!e.editable||busy.value)return
 if(check&&e.kind==='ACTION')selected.value.add(e.parentCode)
 if(!check&&e.kind==='PAGE'){
  const affected=children(e.code).filter(a=>selected.value.has(a.code))
  if(affected.length&&!await confirm('同时移除'+labels(affected.map(a=>a.code))))return
  all(affected,false)
 }
 all([e],check)
}
const confirm=msg=>ElMessageBox.confirm(msg,'请确认',{type:'warning'}).then(()=>true,()=>false)
async function leave(){return !visible.value||(!busy.value&&(!dirty.value||await confirm('放弃未保存的权限修改？')))}
onBeforeRouteLeave(leave)
onBeforeRouteUpdate(leave)
async function close(){if(await leave())visible.value=false}
let id
const endpoint=()=>'/system/role/catalog/'+id+'/permissions'
async function open(row,edit=false){
 id=row.id
 data.value=null; history.value=null; editing.value=false; visible.value=true; failed.value=false; busy.value=true
 keyword.value='';group.value='';selectedOnly.value=false;onlyEditable.value=false;category.value='全部权限'
 try{
  data.value=await request.get(endpoint())
  editing.value=edit&&!role.value.base_id
  reset();expand()
 }catch{failed.value=true}finally{busy.value=false}
}
defineExpose({open})
async function records(n){
 busy.value=true
 try{history.value=await request.get(endpoint()+'/history',{params:{page:n}});page.value=n}
 finally{busy.value=false}
}
function parse(x){return typeof x==='string'?JSON.parse(x):x}
async function save(){
 if(!dirty.value)return ElMessage.info('权限配置未发生变化')
 if(busy.value)return
 busy.value=true
 try{
 const pending=entries.value.filter(e=>state(e)==='暂未接入'&&selected.value.has(e.code))
 const changes='未接入（不生效）　'+labels(pending.map(e=>e.code))+'\n内置保护权限　'+entries.value.filter(e=>state(e)==='内置保护权限').length+' 项，不可授予\n'+Object.entries(diff.value).map(([k,v])=>k+'权限　'+labels(v)).join('\n')
 if(!await confirm(role.value.name+' · '+(selected.value.size?'保存权限配置？':'确认清空全部权限？')+'\n'+changes))return
 await request.put(endpoint(),{version:role.value.version,dictionaryVersion:data.value.dictionaryVersion,codes:[...selected.value],confirmClear:!selected.value.size})
 ElMessage.success('配置已保存，已接入权限在下次请求时生效')
 visible.value=false;emit('saved')
 }finally{busy.value=false}
}
</script>
<template>
<el-drawer v-model="visible" size="min(1050px,95vw)" :before-close="close" :title="editing?'配置权限':'查看权限'" destroy-on-close append-to-body>
<div v-loading="busy" style="min-height:180px">
<el-result v-if="failed" title="加载权限失败"><template #extra><el-button @click="open({id},false)">重新加载</el-button></template></el-result>
<template v-if="role">
<p>节点总数 {{entries.length}}　{{counts}}　当前可授权 {{entries.filter(e=>e.editable).length}} 项</p>
<h3>{{role.name}} · {{role.code}}　{{role.scope==='GLOBAL'?'系统':'组织'}} / {{role.base_id?'内置':'自定义'}} / {{role.enabled?'启用':'停用'}}　<el-tag>已选 {{selected.size}} 项</el-tag></h3>
<el-alert :closable="false" :title="role.code==='STUDENT'?'学生仅使用小程序，无管理端功能。':role.base_id?'内置映射只读。仍需满足当前工作空间、组织范围、活动归属和节点资格。平台审批仅限规则明确允许的例外。':'仅已接入的功能在对应自定义工作空间生效，仍受业务范围限制。勾选操作会自动加入前置页面。'"/>
<div class="bar">
<el-select v-model="category" style="width:160px" @change="expand">
 <el-option v-for="k in ['全部权限','已接入',...categories.slice(0,4)]" :key="k" :label="k" :value="k"/>
</el-select>
<el-checkbox v-model="onlyEditable" @change="expand">仅可配置</el-checkbox>
<el-input v-model="keyword"  clearable placeholder="搜索权限名称或编码" style="width:210px" @input="expand"/>
<el-button @click="expand">展开全部</el-button><el-button @click="expanded=[]">收起全部</el-button>
<el-checkbox v-model="selectedOnly" @change="expand">仅看已选</el-checkbox>
<template v-if="editing"><el-button @click="all(filtered,true)">全选筛选内可配项</el-button><el-button @click="all(filtered,false)">取消筛选内已选项</el-button></template>
<el-button link type="primary" @click="records(1)">权限历史</el-button>
</div>
<section>
<aside><el-menu :default-active="group" @select="v=>{group=v;expand()}"><el-menu-item index="">全部模块</el-menu-item><el-menu-item v-for="m in modules" :key="m.code" :index="m.code">{{m.title}}</el-menu-item></el-menu></aside>
<main>
<el-empty v-if="!shown.length" description="暂无匹配的权限"/>
<el-collapse v-model="expanded">
<el-collapse-item v-for="m in shown" :key="m.code" :name="m.code">
<template #title>
<span @click.stop><el-checkbox v-if="editing" :disabled="!choices(m.code).length" :indeterminate="count(m.code)>0&&count(m.code)<choices(m.code).length" :model-value="count(m.code)>0&&count(m.code)===choices(m.code).length" @change="v=>all(choices(m.code),v)"/></span>
<b>{{m.title}}</b><small>{{m.code}} · 模块目录</small>　{{branch(m.code).filter(e=>selected.has(e.code)).length}} / {{branch(m.code).length}}
</template>
<template v-for="p in children(m.code)" :key="p.code">
<div v-if="match(p)||children(p.code).some(match)" class="page">
<div v-for="e in [p,...children(p.code).filter(match)]" :key="e.code" :class="{action:e.kind==='ACTION'}">
<el-checkbox :model-value="selected.has(e.code)" :disabled="!editing||!e.editable" @change="v=>toggle(e,v)">{{e.title}}</el-checkbox>
<small>{{e.code}} · {{e.kind==='PAGE'?'页面':'操作'}} · {{state(e)}} · {{e.editable?'可配置':'不可配置'}}</small>
<small class="requirement" :title="e.requirement">{{e.kind==='ACTION'?'依赖 '+labels([e.parentCode])+' · ':''}}{{e.requirement}}</small>
<el-tag v-if="e.is_sensitive" type="warning" size="small">{{e.integrated?'敏感 · 受限访问':'敏感 · 内置限定'}}</el-tag>
<small v-else-if="e.scope!=='BOTH'">{{e.scope==='GLOBAL'?'系统':'组织'}}角色</small>
<small v-if="!e.enabled">停用</small>
</div>

</div>
</template>
</el-collapse-item></el-collapse>
</main></section>
</template>
</div>
<template #footer><el-button :disabled="busy" @click="close">取消</el-button>
<template v-if="editing"><el-button :disabled="busy" @click="reset">重置本次修改</el-button><el-button type="primary" :loading="busy" @click="save">保存权限</el-button></template></template>
<el-dialog v-if="history" :model-value="true" append-to-body title="权限变更历史" @close="history=null">
<el-empty v-if="!history.total" description="暂无变更"/>
<div v-for="(r,i) in history.rows" :key="i"><b>{{r.created}} · {{r.username}}</b>
<p>新增　{{labels(parse(r.after_data).added)}}</p><p>移除　{{labels(parse(r.after_data).removed)}}</p>
<details><summary>查看快照</summary>修改前　{{labels(parse(r.before_data).codes)}}<br>修改后　{{labels(parse(r.after_data).codes)}}</details><hr></div>
<el-pagination :current-page="page" :total="history.total" layout="total,prev,pager,next" @current-change="records"/>
</el-dialog>
</el-drawer>
</template>
<style scoped>
.bar{display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin:16px 0}
section{display:grid;grid-template-columns:165px 1fr;gap:18px}
aside,main{max-height:57vh;overflow:auto}
.page{padding:8px;border-bottom:1px solid #e4ebf3}
.action{padding-left:26px}.requirement{display:block;margin:0 0 6px 24px;line-height:1.6}
small{margin:0 10px;color:#526882}
b{margin-left:8px;color:#214569}
:deep(.is-checked .el-checkbox__label){color:#1766ae!important}
:deep(.is-disabled.is-checked .el-checkbox__inner){background:#357fbe}
</style>
