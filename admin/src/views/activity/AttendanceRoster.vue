<script setup>
import { ref, computed, watch, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { downloadExcel } from '@/utils/exportExcel'

const props=defineProps(['api','activity','dual','writable','canSign','canLeave','late','revision','tab'])
const emit=defineEmits(['refresh'])
const fields={student:'姓名',number:'学号',college:'学院',major:'专业',group:'班级'}
const filters=computed(()=>({
  source:['报名来源','SELF:自愿报名','FORCED:强制参与'],
  arrival:['签到状态','YES:已签到','NO:未签到'],
  ...(props.dual?{departure:['签退状态','YES:已签退','NO:已签到未签退']}:{}),
  completion:['有效参与','YES:出勤达标','NO:出勤未达标'],
  method:['签到方式','QR:扫码签到','MANUAL:手动补签']
}))
const actions={MANUAL_CHECK_IN:'补签到',MANUAL_CHECK_OUT:'补签退',REVOKE_CHECK_IN:'撤销签到',REVOKE_CHECK_OUT:'撤销签退'}
const form=ref({}), applied=ref({}), page=ref(1), opPage=ref(1), size=ref(20)
const data=ref({rows:[],total:0}), busy=ref(false), saving=ref(false), failed=ref(false), exporting=ref(false)
const operations=computed(()=>props.tab==='operations')
const minute=s=>s?s.replace('T',' ').slice(0,16):'—'
const method=m=>({QR:'扫码',MANUAL:'补签'})[m]||'—'
function state(row) {
  if (row.activityStatus===5) return '活动已取消'
  if (!row.check_time) return '未签到'
  if (!props.dual) return [4,6].includes(row.activityStatus)?'已完成参与':'已签到 · 出勤达标'
  return row.checkout_time?([4,6].includes(row.activityStatus)?'已签退 · 已完成':'已签退 · 出勤达标'):props.late?'未签退':'等待签退'
}
let sequence=0, disposed=false
async function load(silent=false) {
  if (disposed || props.tab==='sessions' || (silent && busy.value)) return
  const serial=++sequence
  busy.value=!silent
  try {
    const result=await (operations.value ? props.api.operations(opPage.value) :
      props.api.roster({...applied.value,page:page.value,size:size.value}))
    if (serial!==sequence) return
    data.value=result
    failed.value=false
  } catch {
    if (serial===sequence) failed.value=true
  } finally {
    if (serial===sequence) busy.value=false
  }
}
watch(()=>props.tab,()=>{
  sequence++
  data.value={rows:[],total:0}
  load()
},{immediate:true})
watch(()=>props.revision,()=>{if(props.tab==='roster') load(true)})
onBeforeUnmount(()=>{ disposed=true; sequence++ })
function query(reset=false) {
  if(reset) form.value={}
  applied.value={...form.value}
  page.value=1
  load()
}
async function download() {
  exporting.value=true
  try {
    const blob=await props.api.export(applied.value)
    if(!disposed) await downloadExcel(blob,'签到名单.xlsx')
  } catch { /* shared interceptor */ }
  finally { exporting.value=false }
}
async function correct(row,key) {
  if (saving.value) return
  saving.value=true
  const action=actions[key]
  try {
    const {value}=await ElMessageBox.prompt(
      props.activity.activityName+' · '+row.real_name+'（'+row.student_no+'） · '+state(row),
      '确认'+action,{inputType:'textarea',inputPlaceholder:'请填写操作原因（必填）',confirmButtonText:'确认'+action,
        inputValidator:s=>!!s?.trim() && s.length<=500 || '请输入1至500字原因',closeOnClickModal:false})
    if(disposed) return
    await props.api[key](row.id,value.trim())
    ElMessage.success(action+'成功')
    emit('refresh')
  } catch { /* cancellation or shared error */ }
  finally { saving.value=false }
}
</script>

<template>
  <form v-if="!operations" @submit.prevent="query()" class="filters">
    <el-input v-for="(name,key) in fields" :key="key" v-model="form[key]" :placeholder="name" clearable/>
    <el-select v-for="(options,key) in filters" :key="key" v-model="form[key]" :placeholder="options[0]" clearable>
      <el-option v-for="opt in options.slice(1)" :key="opt" :label="opt.split(':')[1]" :value="opt.split(':')[0]"/>
    </el-select>
    <el-button type="primary" native-type="submit">查询</el-button>
    <el-button @click="query(true)">重置</el-button>
    <el-button :loading="exporting" :disabled="busy||failed||!data.total" @click="download">导出 Excel</el-button>
  </form>
  <el-alert v-if="failed" type="error" title="名单加载失败" :closable="false"><el-button @click="load()">重试</el-button></el-alert>
  <el-table v-else :data="data.rows" v-loading="busy" :empty-text="operations?'暂无操作记录':'暂无符合条件的学生'" stripe>
    <el-table-column prop="real_name" label="姓名" min-width="94" fixed/>
    <el-table-column prop="student_no" label="学号" min-width="116"/>
    <template v-if="operations">
      <el-table-column label="操作"><template #default="{row}">{{actions[row.action]}}</template></el-table-column>
      <el-table-column prop="actor" label="操作人"/>
      <el-table-column label="操作时间" min-width="154"><template #default="{row}">{{minute(row.operated_at)}}</template></el-table-column>
      <el-table-column prop="reason" label="操作原因" min-width="200"/>
    </template>
    <template v-else>
      <el-table-column prop="college" label="学院" min-width="120"/>
      <el-table-column prop="major_name" label="专业" min-width="120"/>
      <el-table-column prop="class_name" label="班级" min-width="120"/>
      <el-table-column label="报名来源" width="96"><template #default="{row}">{{row.source_type==='FORCED'?'强制参与':'自愿报名'}}</template></el-table-column>
      <el-table-column v-for="key in (dual?['check','checkout']:['check'])" :key="key" :label="key==='check'?'签到方式 / 时间':'签退方式 / 时间'" width="192">
        <template #default="{row}">{{method(row[key+'_method'])}} {{minute(row[key+'_time'])}}</template>
      </el-table-column>
      <el-table-column label="参与状态" width="138"><template #default="{row}">{{state(row)}}</template></el-table-column>
      <el-table-column v-if="writable" label="操作" fixed="right" width="162">
        <template #default="{row}">
          <el-button v-if="!row.check_time" link type="primary" :disabled="saving||!canSign" @click="correct(row,'MANUAL_CHECK_IN')">补签到</el-button>
          <el-button v-else-if="row.checkout_time" link type="danger" :disabled="saving||!canLeave" @click="correct(row,'REVOKE_CHECK_OUT')">撤销签退</el-button>
          <template v-else>
            <el-button v-if="dual" link type="primary" :disabled="saving||!canLeave" @click="correct(row,'MANUAL_CHECK_OUT')">补签退</el-button>
            <el-button link type="danger" :disabled="saving" @click="correct(row,'REVOKE_CHECK_IN')">撤销签到</el-button>
          </template>
        </template>
      </el-table-column>
    </template>
  </el-table>
  <el-pagination v-if="operations" v-model:current-page="opPage" :page-size="20" :total="data.total" layout="total,prev,pager,next" @current-change="load()"/>
  <el-pagination v-else v-model:current-page="page" v-model:page-size="size" :page-sizes="[10,20,50,100]" :total="data.total" layout="total,sizes,prev,pager,next" @change="load()"/>
</template>
<style scoped>
.filters{display:flex;gap:8px;flex-wrap:wrap;margin:0 0 16px}
.filters>*{max-width:152px;margin:0}
.el-pagination{margin-top:16px;overflow:auto}
</style>
