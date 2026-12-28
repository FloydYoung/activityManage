<template>
 <main v-loading="loading">
  <div class="head"><div><h2>配置健康检查</h2><p>检查只读取业务数据和运行依赖，不会自动修改配置或记录。</p></div><el-button type="primary" :loading="loading" @click="load">重新检查</el-button></div>
  <el-alert v-if="failed" type="error" title="检查失败，请确认权限或服务状态后重试" show-icon :closable="false" />
  <section v-if="!failed" class="cards"><article><small>总体状态</small><el-tag :type="tone[data.status]">{{labels[data.status]}}</el-tag></article><article><small>严重错误</small><strong class="danger">{{data.errors||0}}</strong></article><article><small>配置警告</small><strong>{{data.warnings||0}}</strong></article><article><small>普通提醒</small><strong>{{data.reminders||0}}</strong></article></section>
  <el-card shadow="never"><div class="filters"><el-select v-model="organizationId" clearable filterable placeholder="全部授权组织" @change="load"><el-option v-for="o in organizations" :key="o.organizationId" :label="o.orgName" :value="o.organizationId"/></el-select><el-select v-model="category" clearable placeholder="检查分类"><el-option v-for="c in categories" :key="c" :label="c" :value="c"/></el-select><el-select v-model="level" clearable placeholder="严重程度"><el-option label="严重错误" value="ERROR"/><el-option label="配置警告" value="WARNING"/><el-option label="普通提醒" value="INFO"/></el-select><el-button @click="category=level='';organizationId=null;load()">清空筛选</el-button></div>
   <el-table :data="visible" empty-text="当前范围未发现问题"><el-table-column prop="category" label="分类" width="115"/><el-table-column label="级别" width="110"><template #default="{row}"><el-tag :type="tone[row.level]">{{levelLabel[row.level]}}</el-tag></template></el-table-column><el-table-column prop="title" label="检查项" width="210"/><el-table-column prop="detail" label="关联记录" min-width="270"/><el-table-column label="处理入口" width="135"><template #default="{row}"><el-button v-if="destination(row.route)" link type="primary" @click="router.push(destination(row.route))">进入配置</el-button><span v-else>请切换业务空间</span></template></el-table-column></el-table>
   <small>检查时间 {{data.checkedAt||'—'}} · 全部记录按当前工作空间权限过滤</small>
  </el-card>
 </main>
</template>
<script setup>
import {computed,onMounted,ref} from 'vue'
import {useRouter} from 'vue-router'
import request from '@/utils/request'
import {inspectHealth} from '@/api/health'
const router=useRouter(),loading=ref(false),failed=ref(false),data=ref({issues:[]}),organizationId=ref(null),category=ref(''),level=ref(''),organizations=ref([])
function destination(path){
  const target=({'/system/approval-rules':'/platform/project','/system/approval-staff':'/platform/project',
    '/system/user-organization':'/platform/grants','/system/user':'/platform/grants'})[path] || path
  return target.startsWith('/system/') || target.startsWith('/platform/') ? target : null
}
const labels={OK:'正常',WARNING:'需关注',ERROR:'存在问题'},levelLabel={ERROR:'严重错误',WARNING:'配置警告',INFO:'普通提醒'},tone={OK:'success',WARNING:'warning',ERROR:'danger',INFO:'info'}
const visible=computed(()=>data.value.issues.filter(x=>(!category.value||x.category===category.value)&&(!level.value||x.level===level.value)))
const categories=computed(()=>[...new Set(data.value.issues.map(x=>x.category))])
async function load(){loading.value=true;failed.value=false;try{data.value=await inspectHealth(organizationId.value?{organizationId:organizationId.value}:{});organizations.value=await request.get('/organization/tree').then(x=>flat(x))}catch{failed.value=true}finally{loading.value=false}}
function flat(nodes,out=[]){for(const n of nodes||[]){out.push({organizationId:n.id,orgName:n.orgName});flat(n.children,out)}return out}
onMounted(load)
</script>
<style scoped>
main{display:grid;gap:16px;color:#294762}.head,.filters{display:flex;gap:12px;align-items:center;justify-content:space-between;flex-wrap:wrap}p,small{color:#6a7e91}.cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(145px,1fr));gap:12px}.cards article{display:flex;align-items:center;justify-content:space-between;background:#fff;border:1px solid #e1e9f1;border-radius:10px;padding:18px}.cards strong{font-size:24px}.danger{color:#bd3f39}.el-card{display:grid;gap:14px}
</style>
