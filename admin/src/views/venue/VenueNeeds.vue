<template>
  <el-card header="公共场地需求" style="margin-bottom:16px">
    <p v-if="editing">使用上方活动起止时间和预计人数进行预检查。布置与撤场计入占用，终审通过时统一预约。</p>
    <p v-else-if="!form.venues?.length">未申请公共场地</p>
    <div v-for="(n,i) in form.venues" :key="i" class="need">
      <div v-if="editing" class="fields">
        <el-form-item label="校区">
          <el-select v-model="n.campusId" @change="n.venueId=null">
            <el-option v-for="c in data.campuses.filter(c=>c.status)" :key="c.id" :value="c.id" :label="c.name"/>
          </el-select>
        </el-form-item>
        <el-form-item label="场地类型">
          <el-select v-model="types[i]" clearable placeholder="不限" @change="n.venueId=null">
            <el-option v-for="t in data.types.filter(t=>t.status)" :key="t.id" :value="t.id" :label="t.name"/>
          </el-select>
        </el-form-item>
        <el-form-item label="场地">
          <el-select v-model="n.venueId" filterable @change="sync">
            <el-option v-for="r in choices(n,i)" :key="r.id" :value="r.id" :label="r.name+' · '+r.capacity+'人 · '+r.code"
              :disabled="form.venues.some((o,j)=>i!==j && o.venueId===r.id)"/>
          </el-select>
        </el-form-item>
        <el-form-item label="提前布置（分钟）"><el-input-number v-model="n.setupMinutes" :min="0" :max="10080" :precision="0"/></el-form-item>
        <el-form-item label="延后撤场（分钟）"><el-input-number v-model="n.cleanupMinutes" :min="0" :max="10080" :precision="0"/></el-form-item>
        <el-form-item label="使用说明"><el-input v-model="n.note" maxlength="500"/></el-form-item>
      </div>
      <p v-if="n.venueId"><strong>{{label(n)}}</strong> · 布置 {{n.setupMinutes}} 分钟 · 撤场 {{n.cleanupMinutes}} 分钟 · {{n.note}}</p>
      <template v-if="editing || pending">
        <el-alert :closable="false" :type="results[i]?.[n.venueId]===null?'success':'warning'"
          :title="results[i]?.[n.venueId]===null?'预检可用，尚未占用':results[i]?.[n.venueId] || hint || '请选择场地，等待预检'"/>
        <div v-if="editing" class="suggest">
          <el-checkbox v-model="enough">只看容量足够的场地</el-checkbox>
          <span>推荐</span>
          <el-button v-for="r in choices(n,i).filter(r=>results[i]?.[r.id]===null && !form.venues.some(o=>o.venueId===r.id)).slice(0,3)"
            :key="r.id" link type="primary" @click="n.venueId=r.id;sync()">{{r.name}} · {{r.capacity}}人</el-button>
          <el-button link type="danger" @click="form.venues.splice(i,1);types.splice(i,1);sync()">移除需求</el-button>
        </div>
      </template>
    </div>
    <el-button v-if="editing" type="primary" plain :disabled="form.venues.length>=20"
      @click="form.venues.push({setupMinutes:0,cleanupMinutes:0})">添加场地</el-button>
    <el-button v-if="editing && form.venues.length" @click="check">重新检查</el-button>
    <p v-if="editing && !data.rooms.length">暂无公共场地，请联系管理员维护。非公共地点仍可直接填写。</p>
  </el-card>
</template>
<script setup>
import { ref,watch,onMounted,onBeforeUnmount } from 'vue'
import {catalog,availability} from '@/api/venue'
const props=defineProps({form:Object,editing:Boolean,pending:Boolean})
const data=ref({campuses:[],types:[],rooms:[]}),types=ref([]),results=ref([]),hint=ref(''),enough=ref(false)
let timer,version=0
onMounted(async()=>{data.value=await catalog()})
function choices(n,i) {
  return data.value.rooms.filter(r=>r.campusId===n.campusId && (!types.value[i] || types.value[i]===r.typeId)
    && (!enough.value || r.capacity>=props.form.participants)).sort((a,b)=>a.capacity-b.capacity)
}
function label(n) {
  const r=data.value.rooms.find(r=>r.id===n.venueId)
  return r ? [data.value.campuses.find(c=>c.id===r.campusId)?.name,r.name,r.address].join(' · ') : '场地 #'+n.venueId
}
function sync() {
  props.form.location=props.form.venues.filter(n=>n.venueId).map(label).join('；').slice(0,200)
}
async function check() {
  const key=++version
  const {startTime:start,endTime:end,participants:count,venues}=props.form
  if(!count || !start || !end || start>=end) {hint.value='请补全预计人数及有效的活动时间';return}
  hint.value='正在检查'
  try {
    const cache=new Map()
    const rows=await Promise.all(venues.map(({setupMinutes,cleanupMinutes})=>{
      const query={start,end,count,setupMinutes,cleanupMinutes}
      const id=JSON.stringify(query)
      if(!cache.has(id)) cache.set(id,availability(query).then(items=>Object.fromEntries(items.map(x=>[x.venueId,x.reason || null]))))
      return cache.get(id)
    }))
    if(key===version) {results.value=rows;hint.value='请选择有效场地'}
  } catch { if(key===version) hint.value='暂时无法预检，请重试' }
}
watch(()=>[props.editing,props.pending,props.form.startTime,props.form.endTime,props.form.participants,
  props.form.venues?.map(n=>[n.venueId,n.setupMinutes,n.cleanupMinutes])],()=>{
  version++;clearTimeout(timer);results.value=[]
  if((props.editing || props.pending) && props.form.venues?.length) timer=setTimeout(check,350)
},{immediate:true})
onBeforeUnmount(()=>clearTimeout(timer))
</script>
<style scoped>
.need{border-top:1px solid #dce5ef;padding:14px 0}
.fields{display:grid;grid-template-columns:repeat(auto-fit,minmax(235px,1fr));gap:0 18px}
.suggest{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
p,.suggest{font-size:14px;color:#48617c}
</style>
