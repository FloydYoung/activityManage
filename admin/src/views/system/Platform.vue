<template>
  <section v-loading="busy" class="platform">
    <header><h2>{{home ? '平台运行概览' : route.meta.title}}</h2>
      <el-button v-if="mode!=='audit'" @click="load">刷新</el-button>
    </header>
    <el-alert v-if="failed" type="error" title="加载失败，请刷新重试" :closable="false"/>
    <template v-else-if="home">
      <div class="metrics">
        <button v-for="[key,label,path] in metrics" :key="key" @click="router.push(path)">
          {{label}}<strong>{{overview[key] ?? '—'}}</strong>
        </button>
      </div>
      <el-card shadow="never" header="运行状态">
        <div class="line" v-if="overview.users!=null">
          <el-tag type="success">数据库已连接</el-tag>
          <el-tag :type="overview.redisReady?'success':'warning'">Redis {{overview.redisReady?'正常':'连接异常'}}</el-tag>
          <el-tag :type="overview.storageReady?'success':'warning'">文件目录{{overview.storageReady?'可写':'需检查'}}</el-tag>
          <el-button link type="primary" @click="router.push('/system/health')">配置健康检查</el-button>
        </div>
      </el-card>
      <el-card shadow="never" header="管理入口">
        <div class="line"><el-button v-for="[path,label] in shortcuts" :key="path" @click="router.push(path)">{{label}}</el-button></div>
        <p>业务办理请切换至对应工作空间。仅当审批快照明确允许平台管理员参与时，例外待办才会显示对应节点。</p>
      </el-card>
    </template>
    <RoleDirectory v-else-if="directory" ref="panel" :org="orgDirectory"/>
    <el-card v-else-if="history" shadow="never">
      <div class="line">
        <el-select v-model="org" filterable clearable placeholder="全部组织" style="width:260px">
          <el-option v-for="o in organizations" :key="o.id" :value="o.id" :label="o.orgName+' · '+o.orgCode"/>
        </el-select>
        <el-button @click="router.push('/special-grants')">专项授权记录</el-button>
      </div>
      <h3>用户角色授权历史</h3>
      <AssignmentHistory ref="panel" :organization-id="org"/>
    </el-card>
    <el-card v-else-if="mode==='audit'" shadow="never">
      <h3>正式活动审核 · 固定规则</h3>
      <p>仅待审核的活动可办理，由当前工作组织管理范围覆盖主办组织的行政管理员审核。平台管理员没有默认审核权。</p>
      <p>正式活动审核采用既有流程，不提供动态节点编辑。立项多级审批请在立项审批规则中配置。</p>
    </el-card>
    <el-card v-else shadow="never">
      <p>{{mode==='finance'?'维护经费审批步骤，实际办理须有独立财务授权。':'管理适用组织、审批人员、预算区间、路线与优先级。'}}</p>
      <ApprovalRules ref="panel" :types="types" :orgs="organizations" :finance="mode==='finance'"/>
    </el-card>
  </section>
</template>
<script setup>
import {ref,onMounted,nextTick} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import request from '@/utils/request'
import RoleDirectory from './RoleDirectory.vue'
import AssignmentHistory from './AssignmentHistory.vue'

import {activityOrganizationOptions,pageActivityTypes} from '@/api/activity'
import ApprovalRules from '../activity/ApprovalRules.vue'
const route=useRoute(),router=useRouter(),mode=route.path.split('/').pop()
const home=mode==='dashboard',history=mode==='history',orgDirectory=mode==='org-roles',directory=orgDirectory||mode==='roles'
const busy=ref(false),failed=ref(false),overview=ref({})
const organizations=ref([]),org=ref(),types=ref([]),panel=ref()

const metrics=[['users','用户账号','/system/user'],['organizations','启用组织','/system/organization'],['roles','内置角色编码','/platform/roles'],['grantsCount','启用的内置组织授权','/platform/grants'],['approvalRules','立项审批规则','/platform/project']]
const shortcuts=[['/platform/grants','组织角色授权'],['/platform/history','权限变更历史'],['/platform/project','审批配置'],['/todo','例外审批待办']]
async function load(){
  if(busy.value)return
  busy.value=true
  failed.value=false
  try{
    if(home)overview.value=await request.get('/system/health/overview')
    else if(directory)await panel.value?.load()
    else if(history){
      const tree=await request.get('/organization/tree')
      const flatten=list=>list.flatMap(o=>[o,...flatten(o.children||[])])
      organizations.value=flatten(tree)
      await panel.value?.reload()
    }else if(mode!=='audit'){
      const [options,dict]=await Promise.all([activityOrganizationOptions(),pageActivityTypes({pageNum:1,pageSize:100})])
      organizations.value=options.organizations
      types.value=dict.rows
      await nextTick()
      await panel.value.show(Number(route.query.configureOrg))
    }
  }catch{failed.value=true}finally{busy.value=false}
}
onMounted(()=>{ if(!directory)load() })
</script>
<style scoped>
.platform{display:grid;gap:18px;color:#203c5a}
header,.line{display:flex;gap:14px;align-items:center;flex-wrap:wrap}
header{justify-content:space-between}
h2{margin:0;font-size:22px}
p{color:#58718b;line-height:1.8}
.metrics{display:grid;grid-template-columns:repeat(auto-fit,minmax(155px,1fr));gap:14px}
.metrics button{background:white;border:1px solid #dde6f0;border-radius:12px;padding:20px;color:#54708e;text-align:left;cursor:pointer}
.metrics button:hover{border-color:#518ed0}
strong{display:block;font-size:28px;margin-top:12px;color:#164e8c}
.el-table{margin:16px 0}
.line .el-button{margin:0}
</style>

