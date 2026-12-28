<template>
 <el-card shadow="never" style="margin-bottom:16px" v-loading="loading">
  <div class="bar">
   <strong>业务初始化</strong>
   <span>启用组织 {{rows.length}} 个 · 待配置 {{pending.length}} 个</span>
   <el-checkbox v-model="only">仅看待配置</el-checkbox>
   <el-button size="small" @click="load">重新检查</el-button>
  </div>
  <p>按启用规则检查组织、区间冲突和节点人员。具体活动类型、预算和申请人回避以提交时为准。</p>
  <el-table :data="only?pending:rows" max-height="350" empty-text="没有符合条件的组织">
   <el-table-column label="组织" prop="org.name" min-width="150"/>
   <el-table-column label="管理员" width="100"><template #default="{row}">
    <el-button link :type="row.admins?'primary':'danger'" @click="router.push('/platform/grants')">{{row.admins || '去配置'}}</el-button>
   </template></el-table-column>
   <el-table-column label="审批人员" width="105"><template #default="{row}">
    <el-button link :type="row.reviewers?'primary':'danger'" @click="open(row.org.id)">{{row.reviewers || '无人审批'}}</el-button>
   </template></el-table-column>
   <el-table-column label="适用规则与异常" min-width="230"><template #default="{row}">
    <el-button link type="primary" @click="open(row.org.id)">{{row.rules}} 条 · 查看规则</el-button>
    <div v-for="issue in row.issues" :key="issue"><button class="issue" @click="open(row.org.id)">{{issue}}</button></div>
   </template></el-table-column>
   <el-table-column label="缺人节点" min-width="130"><template #default="{row}">
    <button v-for="(name,id) in row.missing" :key="id" class="issue" @click="open(id)">{{name}}</button>
    <span v-if="!Object.keys(row.missing).length">—</span>
   </template></el-table-column>
   <el-table-column label="状态" width="106"><template #default="{row}">
    <el-tag :type="row.ready?'success':'warning'">{{row.ready?'检查通过':'待配置'}}</el-tag>
   </template></el-table-column>
   <el-table-column label="授权记录" width="90"><template #default="{row}">
    <el-button link type="primary" @click="history(row)">历史</el-button>
   </template></el-table-column>
  </el-table>
 </el-card>
 <el-dialog v-model="show" :title="name+' · 组织角色授权历史'" width="760px">
  <el-table :data="logs" max-height="400" empty-text="尚无变更记录">
   <el-table-column prop="created" label="时间" width="165"/>
   <el-table-column prop="person" label="用户"/>
   <el-table-column label="变更前" min-width="145"><template #default="{row}">{{role(row.beforeCode,row.old_status)}}</template></el-table-column>
   <el-table-column label="变更后" min-width="145"><template #default="{row}">{{role(row.afterCode,row.new_status)}}</template></el-table-column>
   <el-table-column prop="operatorName" label="操作人"/>
  </el-table>
 </el-dialog>
</template>
<script setup>
import {computed,onMounted,ref} from 'vue'
import {useRouter} from 'vue-router'
import request from '@/utils/request'
const router=useRouter()
const rows=ref([]),loading=ref(false),only=ref(false),logs=ref([]),show=ref(false),name=ref('')
const pending=computed(()=>rows.value.filter(x=>!x.ready))
const open=org=>router.push({path:'/platform/project',query:{configureOrg:org}})
const role=(code,status)=>code?code+(Number(status)?' · 启用':' · 停用'):'无'
async function load(){
 loading.value=true
 try{rows.value=await request.get('/activity-approval/initialization')}finally{loading.value=false}
}
async function history(row){
 logs.value=await request.get('/activity-approval/role-history',{params:{org:row.org.id}})
 name.value=row.org.name
 show.value=true
}
onMounted(load)
</script>
<style scoped>
.bar{display:flex;align-items:center;gap:18px;flex-wrap:wrap}
p{color:#60738a;font-size:13px}
.issue{display:block;text-align:left;background:none;border:0;padding:4px 0;color:#b44326;cursor:pointer}
.issue:hover{text-decoration:underline}
</style>
