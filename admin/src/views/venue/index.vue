<template>
<PageHeader title="公共场地" description="全校共享场地 · 占用时间含布置和撤场"/>
<el-card>
<el-tabs v-model="tab">
<el-tab-pane v-if="!platform" label="场地日历" name="calendar"/>
<el-tab-pane v-if="!platform" label="场地档案" name="room"/>
<el-tab-pane v-if="admin && !platform" label="校区" name="campus"/>
<el-tab-pane v-if="platform" label="场地类型" name="type"/>
</el-tabs>
<div class="bar">
<template v-if="['calendar','room'].includes(tab)">
<el-select clearable v-model="campus" placeholder="全部校区" @change="room=null"><el-option v-for="c in data.campuses" :key="c.id" :label="c.name" :value="c.id"/></el-select>
<el-select clearable v-model="type" placeholder="全部类型" @change="room=null"><el-option v-for="c in data.types" :key="c.id" :label="c.name" :value="c.id"/></el-select>
<el-input v-model="keyword" clearable placeholder="建筑、名称、编码" @input="room=null"/>
<el-select v-if="tab==='calendar'" filterable clearable v-model="room" placeholder="全部场地"><el-option v-for="r in rooms" :key="r.id" :label="label(r.id)" :value="r.id"/></el-select>
</template>
<el-button v-if="admin && tab!=='calendar'" type="primary" @click="edit()">新增</el-button>
<el-button v-if="admin && tab==='calendar'" type="primary" @click="block()">新增关闭时段</el-button>
<el-button @click="load">刷新</el-button>
</div>
<template v-if="tab==='calendar'">
<div class="bar">
<el-radio-group v-model="mode"><el-radio-button v-for="m in ['日','周','月']" :key="m" :value="m">{{m}}</el-radio-button></el-radio-group>
<el-button @click="shift(-1)">上一{{mode}}</el-button>
<el-date-picker v-model="date" :clearable="false" />
<el-button @click="shift(1)">下一{{mode}}</el-button>
<el-button @click="date=new Date()">今天</el-button>
<el-checkbox v-model="cancelled">显示已取消</el-checkbox>
</div>
<div class="calendar" :class="{single:mode==='日'}">
<section v-for="day in days" :key="day" :class="{today:day===fmt(new Date())}">
<b>{{day.slice(5)}} 周{{'日一二三四五六'[new Date(day+'T12:00').getDay()]}}</b>
<button v-for="e in daily(day)" :key="e.id||e.blockId||e.start+e.venueId" :class="e.status" @click="inspect(e)">
{{states[e.status]}} · {{label(e.venueId)}}<br>{{e.start.slice(5,16)}} – {{e.end.slice(5,16)}} {{e.title}}
</button>
</section>
</div>
</template>
<el-table v-else :data="tab==='room'?rooms:tab==='type'?data.types:data.campuses" stripe>
<el-table-column prop="code" label="编码"/><el-table-column prop="name" label="名称"/>
<template v-if="tab==='room'">
<el-table-column label="校区 / 类型"><template #default="{row:r}">{{name(data.campuses,r.campusId)}} / {{name(data.types,r.typeId)}}</template></el-table-column>
<el-table-column prop="building" label="建筑"/><el-table-column prop="capacity" label="容量"/>
<el-table-column label="开放时间" width="155"><template #default="{row:r}">{{r.openingTime}}–{{r.closingTime}}</template></el-table-column>
</template>
<el-table-column v-else prop="sortOrder" label="排序"/>
<el-table-column label="状态"><template #default="{row:r}">{{states[r.status]}}</template></el-table-column>
<el-table-column label="操作"><template #default="{row:r}"><el-button link type="primary" @click="edit(r)">详情</el-button><el-button link v-if="admin" type="danger" @click="del(r)">删除</el-button></template></el-table-column>
</el-table>
</el-card>
<el-dialog v-model="dialog" title="资源档案" width="min(680px,95vw)">
<el-form label-position="top" :disabled="!admin" class="fields">
<el-form-item label="编码"><el-input v-model="f.code" :placeholder="tab==='type'?'如 CLASSROOM / MEETING_ROOM':'必填'"/></el-form-item>
<el-form-item label="名称"><el-input v-model="f.name"/></el-form-item>
<template v-if="tab==='room'">
<el-form-item label="校区"><el-select v-model="f.campusId"><el-option v-for="c in data.campuses" :key="c.id" :label="c.name" :value="c.id"/></el-select></el-form-item>
<el-form-item label="类型"><el-select v-model="f.typeId"><el-option v-for="c in data.types" :key="c.id" :label="c.name" :value="c.id"/></el-select></el-form-item>
<el-form-item label="建筑"><el-input v-model="f.building"/></el-form-item>
<el-form-item label="楼层"><el-input v-model="f.floor"/></el-form-item>
<el-form-item label="容量"><el-input-number v-model="f.capacity" :min="1" :precision="0"/></el-form-item>
<el-form-item label="设施设备"><el-input v-model="f.facilities"/></el-form-item>
<el-form-item label="开放"><el-time-picker format="HH:mm" v-model="f.openingTime" value-format="HH:mm"/></el-form-item>
<el-form-item label="关闭（同一时刻表示全天）"><el-time-picker format="HH:mm" v-model="f.closingTime" value-format="HH:mm"/></el-form-item>
<el-form-item label="状态"><el-select v-model="f.status"><el-option v-for="s in ['ENABLED','DISABLED','MAINTENANCE']" :key="s" :label="states[s]" :value="s"/></el-select></el-form-item>
</template>
<template v-else><el-form-item label="排序"><el-input-number v-model="f.sortOrder" :precision="0"/></el-form-item><el-form-item label="启用"><el-switch v-model="f.status" :active-value="1" :inactive-value="0"/></el-form-item></template>
<el-form-item v-if="tab!=='type'" label="地址"><el-input v-model="f.address"/></el-form-item>
<el-form-item label="说明"><el-input v-model="f.description" type="textarea"/></el-form-item>
</el-form>
<el-button v-if="admin" type="primary" @click="save">保存</el-button>
</el-dialog>
<el-dialog v-model="detail" title="使用详情" width="min(680px,95vw)">
<h3>{{label(event.venueId)}} · {{states[event.status]}}</h3>
<p>占用 {{event.start}} 至 {{event.end}}</p>
<p v-if="event.finished">实际结束 {{event.finished}}</p>
<p v-if="event.title">{{event.title}} · {{event.organization}} · {{event.person}} · {{event.count}} 人</p>
<p v-if="event.window">使用 {{event.window.start}} 至 {{event.window.end}}</p>
<p>{{event.note}}</p>
<el-button v-if="event.blockId" @click="release">解除关闭</el-button>
<div v-if="event.manageable && event.status!=='COMPLETED'" class="bar">
<el-button @click="adjust">{{event.status==='CANCELLED'?'恢复预约':'调整时间 / 更换场地'}}</el-button>
<template v-if="event.status==='CONFIRMED'"><el-button @click="finish('CANCEL')">取消预约</el-button><el-button v-if="event.activityId" @click="finish('COMPLETE')">提前结束使用</el-button></template>
</div>
<div v-for="(h,i) in history" :key="i" class="log">{{h.created}} · {{h.operatorName}} · {{states[h.operation]}} · {{h.reason}}<br>{{h.info.venueName}} {{h.info.setup}} 至 {{h.info.cleanup}}</div>
</el-dialog>
<el-dialog v-model="changing" :title="f.operation?'调整使用（须覆盖正式活动，改期请在活动管理操作）':'关闭场地'" width="min(600px,95vw)">
<el-form label-width="130px">
<el-form-item label="场地"><el-select filterable v-model="f.venueId"><el-option v-for="r in data.rooms" :key="r.id" :value="r.id" :label="label(r.id)"/></el-select></el-form-item>
<el-form-item label="开始"><el-date-picker type="datetime" format="YYYY-MM-DD HH:mm" v-model="f.start" value-format="YYYY-MM-DD HH:mm"/></el-form-item>
<el-form-item label="结束"><el-date-picker type="datetime" format="YYYY-MM-DD HH:mm" v-model="f.end" value-format="YYYY-MM-DD HH:mm"/></el-form-item>
<template v-if="f.operation">
<el-form-item label="提前布置（分）"><el-input-number v-model="f.setupMinutes" :min="0" :precision="0"/></el-form-item>
<el-form-item label="延后撤场（分）"><el-input-number v-model="f.cleanupMinutes" :min="0" :precision="0"/></el-form-item>
</template>
<el-form-item v-else label="类别"><el-select v-model="f.type"><el-option v-for="s in ['MAINTENANCE','CLOSED','SCHOOL','OTHER']" :key="s" :label="states[s]" :value="s"/></el-select></el-form-item>
<el-form-item label="原因"><el-input v-model="f.reason" maxlength="500"/></el-form-item>
</el-form>
<el-button type="primary" @click="change">确认保存</el-button>
</el-dialog>
</template>
<script setup>
import {ref,computed,watch,onMounted} from 'vue'
import {ElMessage,ElMessageBox} from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import {useUserStore} from '@/stores/user'
import * as api from '@/api/venue'

const store=useUserStore(),admin=computed(()=>store.userInfo?.workspace==='SYSTEM' || store.userInfo?.workspace==='SCHOOL' && store.organizationContext.currentRoles.includes('ADMIN'))
const platform=store.userInfo.workspace==='SYSTEM'
const tab=ref(platform?'type':'calendar'),mode=ref('周'),date=ref(new Date()),cancelled=ref(false)
const dialog=ref(false),detail=ref(false),changing=ref(false),f=ref({}),event=ref({}),history=ref([])
const data=ref({campuses:[],types:[],rooms:[]}),events=ref([]),campus=ref(),type=ref(),room=ref(),keyword=ref('')
const states={0:'停用',1:'启用',ENABLED:'启用',DISABLED:'停用',MAINTENANCE:'维护中',CLOSED:'临时关闭',SCHOOL:'学校占用',OTHER:'其他关闭',
 PENDING:'待确认',CONFIRMED:'已预约',COMPLETED:'已完成',CANCELLED:'已取消',CREATE:'创建',CONFIRM:'确认',MOVE:'更换场地',ADJUST:'调整',RESTORE:'恢复',LINK:'生成草稿',CANCEL:'取消',COMPLETE:'结束'}
const rooms=computed(()=>data.value.rooms.filter(r=>(!campus.value||r.campusId===campus.value)&&(!type.value||r.typeId===type.value)
 && [r.name,r.code,r.building].join(' ').includes(keyword.value.trim())))
const name=(list,id)=>list.find(x=>x.id===id)?.name
function label(id){
 const r=data.value.rooms.find(r=>r.id===id)
 return r?name(data.value.campuses,r.campusId)+' · '+r.name+' '+r.code:''
}
function fmt(d){return [d.getFullYear(),d.getMonth()+1,d.getDate()].map(n=>String(n).padStart(2,'0')).join('-')}
function plus(d,n){const next=new Date(d);next.setDate(next.getDate()+n);return next}
function shift(n){
 const d=date.value
 date.value=mode.value==='月'?new Date(d.getFullYear(),d.getMonth()+n,1):plus(d,n*(mode.value==='周'?7:1))
}
const days=computed(()=>{
 let d=date.value
 if(mode.value==='月')d=new Date(d.getFullYear(),d.getMonth(),1)
 if(mode.value!=='日')d=plus(d,-((d.getDay()+6)%7))
 return Array.from({length:mode.value==='日'?1:mode.value==='周'?7:42},(_,i)=>fmt(plus(d,i)))
})
function daily(day){
 const next=fmt(plus(new Date(day+'T12:00'),1))
 return events.value.filter(e=>e.start<next && (e.finished||e.end)>day+' 00:00' && (!room.value||room.value===e.venueId)
  && (cancelled.value||e.status!=='CANCELLED') && rooms.value.some(r=>r.id===e.venueId))
}
let version=0
async function calendar(){
 if(platform)return
 const v=++version
 const result=await api.calendar({start:days.value[0],end:fmt(plus(new Date(days.value.at(-1)+'T12:00'),1))})
 if(v===version)events.value=result
}
watch(days,calendar)
async function load(){data.value=await api.catalog();await calendar()}
onMounted(load)
function edit(row){
 f.value=row?{...row}:tab.value==='room'?{status:'ENABLED',capacity:1,openingTime:'08:00',closingTime:'22:00'}:{status:1,sortOrder:0}
 dialog.value=true
}
async function save(){await api.save(tab.value,f.value);dialog.value=false;ElMessage.success('已保存');await load()}
async function del(row){await ElMessageBox.confirm('确认删除 '+row.name+'？');await api.remove(tab.value,row.id);await load()}
function block(){f.value={venueId:room.value,type:'MAINTENANCE'};changing.value=true}
async function inspect(e){
 event.value=e;history.value=[];detail.value=true
 if(e.id){
  const rows=await api.history(e.id)
  if(event.value.id===e.id) history.value=rows.map(r=>({...r,info:JSON.parse(r.snapshot)}))
 }
}
async function release(){
 await ElMessageBox.confirm('确定解除此关闭时段？')
 await api.release(event.value.venueId,event.value.blockId);detail.value=false;await calendar()
}
async function finish(operation){
 const {value}=await ElMessageBox.prompt('请填写操作原因',operation==='CANCEL'?'确认取消预约':'确认提前结束使用',{inputPattern:/\S/})
 await api.change(event.value.id,{operation,revision:event.value.revision,reason:value})
 detail.value=false;await calendar()
}
function adjust(){
 const e=event.value,w=e.window
 const minutes=(a,b)=>Math.round((Date.parse(a.replace(' ','T'))-Date.parse(b.replace(' ','T')))/60000)
 f.value={operation:'ADJUST',revision:e.revision,venueId:e.venueId,start:w.start,end:w.end,
  setupMinutes:minutes(w.start,w.setup),cleanupMinutes:minutes(w.cleanup,w.end)}
 changing.value=true
}
async function change(){
 if(f.value.operation)await api.change(event.value.id,f.value)
 else await api.block(f.value)
 detail.value=false;changing.value=false;await calendar()
}
</script>
<style scoped>
.bar{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin:12px 0}
.bar .el-input,.bar .el-select{width:175px}
.fields{display:grid;grid-template-columns:1fr 1fr;gap:0 16px}
.calendar{display:grid;grid-template-columns:repeat(7,minmax(125px,1fr));overflow:auto;gap:1px;background:#dae4ef;border:1px solid #dae4ef}
.single{grid-template-columns:1fr}
section{background:white;min-height:105px;padding:9px;color:#53677d;font-size:13px}
.today{background:#edf6ff}
section button{border:none;border-left:3px solid #3575b8;background:#e3efff;color:#235588;display:block;text-align:left;margin:6px 0;width:100%;font-size:12px;padding:7px;cursor:pointer;overflow-wrap:anywhere}
section .MAINTENANCE{background:#fff0db;border-color:#cb8623;color:#885816}
section .CLOSED,section .SCHOOL,section .OTHER{background:#fee8eb;border-color:#c84c62;color:#992641}
section .COMPLETED{background:#ddf4ee;border-color:#239378;color:#24544a}
section .CANCELLED{background:#eee;color:#777;border-color:#aaa}
.log{font-size:13px;line-height:1.8;border-top:1px solid #dae4ef;padding:10px 0}
</style>
