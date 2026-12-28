<script setup>
import {computed,ref,onMounted} from 'vue'
import {useUserStore} from '@/stores/user'
import {centers} from '@/permissions/roleAccess'
import {customNames,customMenus,labels,ranges,hasPermission} from '@/permissions/custom'
import {statusName} from '@/constants/activity'
import request from '@/utils/request'
const notices=ref([])
const store=useUserStore(),counts=ref([]),failed=ref(false)
const roles=computed(()=>[...new Map(store.userInfo.customGrants.map(g=>[g.directoryId,g])).values()])
const links=computed(()=>customMenus(store).flatMap(g=>g.children).filter(c=>c.permission))
const grants=computed(()=>store.userInfo.customGrants.filter(g=>g.permission&&hasPermission(store,g.permission)))
const format=t=>t?new Date(t).toLocaleString('zh-CN',{hour12:false}):'长期有效'
async function load(){
 failed.value=false
 if(hasPermission(store,'home:notice'))try{notices.value=await request.get('/scoped/notices')}catch{failed.value=true}
 if(hasPermission(store,'home:view'))try{counts.value=await request.get('/scoped/home')}catch{failed.value=true}
}
onMounted(load)
</script>
<template>
<section class="identity">
 <el-card shadow="never">
  <el-tag>{{centers[store.userInfo.workspace]}} · 有效</el-tag>
  <h2>{{store.realName}} · {{customNames(store)}}</h2>
  <p>工作组织　{{store.workOrganization?.orgName||'不限定组织'}}　｜　可用权限 {{new Set(grants.map(g=>g.permission)).size}} 项</p>
  <p v-for="r in roles" :key="r.directoryId">{{r.roleName}} · {{ranges[r.range]}}　{{format(r.startsAt)}} 至 {{format(r.endsAt)}}<br>{{r.description}}</p>
  <el-button v-if="$route.path==='/dashboard'" link type="primary" @click="$router.push('/custom/access')">我的权限</el-button>
  <el-button link type="primary" @click="$router.push('/password')">修改密码</el-button>
 </el-card>
 <el-card v-if="$route.path==='/custom/access'" header="当前生效的功能与操作" shadow="never">
  <el-table :data="grants" empty-text="当前角色暂无可用业务功能，请联系平台管理员配置权限。">
   <el-table-column label="功能"><template #default="{row}">{{labels[row.permission]}}</template></el-table-column>
   <el-table-column label="类型"><template #default="{row}">{{row.kind==='PAGE'?'页面':'操作'}}</template></el-table-column>
   <el-table-column prop="roleName" label="授权角色"/>
   <el-table-column label="范围"><template #default="{row}">{{ranges[row.range]}}</template></el-table-column>
   <el-table-column label="有效至"><template #default="{row}">{{format(row.endsAt)}}</template></el-table-column>
  </el-table>
 </el-card>
 <template v-else>
  <el-card v-if="hasPermission(store,'home:notice')" header="本人公告 · 最近 30 条" shadow="never">
    <el-collapse><el-collapse-item v-for="n in notices" :key="n.id" :name="n.id" :title="n.title">{{n.content}}</el-collapse-item></el-collapse>
    <el-empty v-if="!notices.length" description="暂无公告"/>
  </el-card>
  <el-card v-if="counts.length||failed" shadow="never" header="活动概览">
   <el-button v-if="failed" @click="load">重新加载</el-button>
   <el-tag v-for="c in counts" :key="c.status" size="large">{{statusName(c.status)}}　{{c.total}}</el-tag>
  </el-card>
  <el-card v-if="links.length" shadow="never" header="常用功能">
   <div class="links"><el-button v-for="c in links" :key="c.path" plain type="primary" @click="$router.push(c.path)">{{c.title}}</el-button></div>
  </el-card>
  <el-empty v-if="!grants.length" description="当前角色暂无可用业务功能，请联系平台管理员配置权限。"/>
 </template>
</section>
</template>
<style scoped>
.identity{display:grid;gap:16px;overflow-wrap:anywhere;color:#26405e}p{color:#526b86;line-height:1.8}.links{display:grid;grid-template-columns:repeat(auto-fit,minmax(155px,1fr));gap:12px}.links button{margin:0;height:48px}.el-tag{margin:4px}
</style>
