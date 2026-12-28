<template>
 <el-button @click="open">通知情况</el-button>
 <el-drawer v-model="show" title="变更通知与知悉情况" size="min(960px,96vw)" append-to-body>
  <el-select v-model="id" filterable placeholder="暂无生效通知" @change="load">
   <el-option v-for="r in versions" :key="r.id" :value="r.id" :label="r.title+' · '+r.kind+' '+r.version_key+' · '+r.effective_at"/>
  </el-select>
  <template v-if="d">
   <p>{{d.reason}}</p>
   <div class="counts">
    <button v-for="(test,k) in filters" :key="k" :class="{active:k===filter}" @click="filter=k">
     {{k}} <strong>{{d.students.filter(test).length}}</strong>
    </button>
   </div>
   <p>统计以学生首条通知为准。每名学生每个版本 24 小时内最多再次提醒一次，已确认者不再提醒。</p>
   <el-button @click="load">刷新</el-button>
   <el-button :disabled="busy" @click="remind('UNREAD')">提醒未读学生</el-button>
   <el-button v-if="Number(d.ack_required)" :disabled="busy" type="primary" @click="remind('UNACK')">提醒未确认学生</el-button>
   <el-table :data="d.students.filter(filters[filter])" max-height="460" empty-text="没有符合条件的学生">
    <el-table-column prop="student_no" label="学号"/>
    <el-table-column prop="real_name" label="姓名"/>
    <el-table-column label="通知" width="105"><template #default="{row}">{{!row.notice_id?'待发送':Number(row.read_status)?'已读':'未读'}}</template></el-table-column>
    <el-table-column label="知悉时间" min-width="165"><template #default="{row}">{{row.acknowledged_at||(Number(d.ack_required)?'未确认':'无需确认')}}</template></el-table-column>
    <el-table-column label="提醒历史" min-width="210"><template #default="{row}">
     <div v-for="h in records(row)" :key="h.notice">{{h.time}} · {{h.mode==='UNREAD'?'未读':'未确认'}}</div>
    </template></el-table-column>
   </el-table>
  </template>
 </el-drawer>
</template>
<script setup>
import {ref} from 'vue'
import request from '@/utils/request'
import {ElMessageBox,ElMessage} from 'element-plus'
const show=ref(false),busy=ref(false),versions=ref([]),id=ref(),d=ref(),filter=ref('全部受影响')
const base='/activity-updates'
const records=r=>typeof r.reminders==='string'?JSON.parse(r.reminders):r.reminders||[]
const filters={
 全部受影响:()=>true,已通知:r=>!!r.notice_id,已读:r=>Number(r.read_status)===1,
 未读:r=>r.notice_id&&!Number(r.read_status),需确认:()=>Number(d.value.ack_required),
 已确认:r=>!!r.acknowledged_at,未确认:r=>Number(d.value.ack_required)&&!r.acknowledged_at
}
async function open(){
 versions.value=await request.get(base)
 id.value=versions.value[0]?.id
 show.value=true
 await load()
}
async function load(){
 const target=id.value
 d.value=null
 filter.value='全部受影响'
 if(!target)return
 const result=await request.get(base+'/'+target)
 if(id.value===target)d.value=result
}
async function remind(mode){
 const target=id.value
 await ElMessageBox.confirm('向该版本所有符合条件的'+(mode==='UNREAD'?'未读':'未确认')+'学生再次发送通知？','确认提醒')
 busy.value=true
 try{
  const count=await request.post(base+'/'+target+'/remind',null,{params:{mode}})
  ElMessage.success('已提醒 '+count+' 人')
  await load()
 }finally{busy.value=false}
}
</script>
<style scoped>
.counts{display:grid;grid-template-columns:repeat(4,1fr);gap:10px}
button:not(.el-button){background:#f1f6fa;color:#365777;border:1px solid transparent;border-radius:8px;padding:14px;cursor:pointer}
button.active:not(.el-button){border-color:#367aca;color:#145ba7}
strong{font-size:18px;margin-left:6px}p{color:#566c80;line-height:1.7}
</style>
