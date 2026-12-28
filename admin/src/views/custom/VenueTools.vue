<script setup>
import {ref,computed} from 'vue'
import {ElMessage,ElMessageBox} from 'element-plus'
import request from '@/utils/request'
const props=defineProps({can:Function}),emit=defineEmits(['changed'])
const catalog=ref(),blocks=ref([]),open=ref(false),busy=ref(false),room=ref(),block=ref()
const fields={code:'场地编码',name:'名称',building:'楼宇',floor:'楼层',address:'地址',facilities:'设施',description:'说明'}
const names=computed(()=>Object.fromEntries(catalog.value.rooms.map(r=>[r.id,r.name])))
async function load(){
 const [resources,periods]=await Promise.all([request.get('/venue/resources'),props.can('venue:block')?request.get('/scoped/venues/blocks'):[]])
 catalog.value=resources;blocks.value=periods;open.value=true
}
async function submit(action,message){
 if(busy.value)return
 busy.value=true
 try{
  if(message&&!await ElMessageBox.confirm(message,'场地维护',{type:'warning'}).then(()=>true,()=>false))return
  await action()
  room.value=block.value=null
  ElMessage.success('场地信息已更新')
  await load();emit('changed')
 }finally{busy.value=false}
}
function toggle(r){
 const status=r.status==='ENABLED'?'DISABLED':'ENABLED'
 submit(()=>request.post('/venue/room',{...r,status}), (status==='ENABLED'?'启用':'停用')+'「'+r.name+'」？')
}
function save(){
 if(room.value)submit(()=>request.post('/venue/room',room.value))
 else submit(()=>request.post('/venue/block',block.value),'确认设置关闭时段？')
}
</script>
<template>
 <el-button type="primary" @click="load">公共场地维护</el-button>
 <el-drawer v-model="open" title="公共场地维护 · 学校统一资源" size="min(870px,96vw)">
  <template v-if="catalog">
   <el-button v-if="can('venue:create')" type="primary" @click="room={status:'ENABLED',capacity:30,openingTime:'08:00:00',closingTime:'21:00:00'}">新增场地</el-button>
   <el-table :data="catalog.rooms" v-loading="busy">
    <el-table-column prop="name" label="场地"/><el-table-column prop="capacity" label="容量" width="72"/>
    <el-table-column label="状态" width="85"><template #default="{row}">{{({ENABLED:'启用',DISABLED:'停用',MAINTENANCE:'维修中'})[row.status]}}</template></el-table-column>
    <el-table-column label="维护" width="240"><template #default="{row}">
     <el-button v-if="can('venue:update')" link type="primary" @click="room={...row}">编辑</el-button>
     <el-button v-if="can('venue:disable')" link @click="toggle(row)">{{row.status==='ENABLED'?'停用':'启用'}}</el-button>
     <el-button v-if="can('venue:block')" link type="primary" @click="block={venueId:row.id,type:'MAINTENANCE'}">维修 / 关闭</el-button>
    </template></el-table-column>
   </el-table>
   <template v-if="can('venue:block')">
    <h4>生效中及计划关闭时段</h4>
    <div v-for="b in blocks" :key="b.id">{{names[b.venue_id]}}　{{b.start_time.slice(0,16)}} — {{b.end_time.slice(0,16)}}
     <el-button link type="danger" @click="submit(()=>request.delete('/venue/block/'+b.venue_id+'/'+b.id),'解除此关闭时段？')">解除</el-button>
    </div>
   </template>
  </template>
 </el-drawer>
 <el-dialog append-to-body :model-value="!!room||!!block" @close="room=block=null" :title="room?'场地档案':'设置维修或关闭时段'" width="min(530px,95vw)">
  <el-form label-width="96px" :disabled="busy">
   <template v-if="room">
    <el-form-item v-for="(label,k) in fields" :key="k" :label="label" :required="['name','code','address'].includes(k)"><el-input v-model.trim="room[k]"/></el-form-item>
    <el-form-item v-for="(key,k) in {campusId:'campuses',typeId:'types'}" :key="k" :label="k==='campusId'?'校区':'分类'" required>
     <el-select v-model="room[k]"><el-option v-for="opt in catalog[key]" :key="opt.id" :value="opt.id" :label="opt.name" :disabled="!opt.status"/></el-select>
    </el-form-item>
    <el-form-item label="容量" required><el-input-number v-model="room.capacity" :min="1" :precision="0"/></el-form-item>
    <el-form-item v-for="k in ['openingTime','closingTime']" :key="k" :label="k==='openingTime'?'开放':'关闭'" required>
     <el-time-picker v-model="room[k]" format="HH:mm" value-format="HH:mm:ss"/>
    </el-form-item>
   </template>
   <template v-if="block">
    <el-form-item label="场地">{{names[block.venueId]}}</el-form-item>
    <el-form-item label="类型"><el-radio-group v-model="block.type"><el-radio value="MAINTENANCE">维修</el-radio><el-radio value="CLOSED">临时关闭</el-radio></el-radio-group></el-form-item>
    <el-form-item v-for="k in ['start','end']" :key="k" :label="k==='start'?'开始':'结束'" required>
     <el-date-picker v-model="block[k]" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm:ss"/>
    </el-form-item>
    <el-form-item label="原因" required><el-input v-model.trim="block.reason" maxlength="500"/></el-form-item>
   </template>
  </el-form>
  <template #footer><el-button type="primary" :loading="busy" @click="save">保存</el-button></template>
 </el-dialog>
</template>
