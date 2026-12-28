<template>
  <el-button type="primary" plain @click="open">活动筹备</el-button>
  <el-drawer v-model="visible" append-to-body title="活动筹备" size="min(860px, 100vw)" :before-close="close">
    <section v-loading="busy" class="prep">
      <header><strong>{{ activity.activityName }}</strong><el-tag>{{ statusName(activity.status) }}</el-tag></header>
      <div v-if="failed"><el-empty description="清单加载失败，请检查权限或网络"><el-button @click="load">重试</el-button></el-empty></div>
      <template v-else-if="list">
        <div class="progress">
          <header>
            <span>{{ progress.recorded ? '已完成 '+progress.completed+' / '+progress.total+' 项' : '未记录' }}</span>
            <el-tag v-if="progress.confirmedAt" type="success">已确认 · {{ String(progress.confirmedAt).replace('T',' ').slice(0,16) }}</el-tag>
            <span v-else>{{list.writable?'尚未确认':'只读'}}</span>
          </header>
          <el-progress :percentage="progress.percent" :stroke-width="9"/>
        </div>
        <p>物资准备仅记录进度，不会占用预算。需正式采购时请使用
          <router-link v-if="list.writable" to="/owner/purchase">采购申请</router-link><span v-else>采购申请</span>。
        </p>
        <header>
          <div>
            <el-button :disabled="busy" @click="load">刷新</el-button>
            <el-button v-if="editable" type="primary" @click="edit()">新增事项</el-button>
          </div>
          <el-button v-if="list.writable && progress.confirmedAt" @click="confirmAction('REOPEN','重新打开清单后可继续修改，确定吗？')">重新打开</el-button>
          <el-button v-else-if="editable" type="success" :disabled="!progress.total || progress.completed!==progress.total"
            @click="confirmAction('CONFIRM','确认筹备完成？活动开始前仍可重新打开。')">确认筹备完成</el-button>
        </header>
        <el-empty v-if="!list.items.length" :description="progress.recorded?'暂无筹备事项':'未记录'" :image-size="80"/>
        <article v-for="item in list.items" :key="item.id">
          <header>
            <strong>{{ item.fields.title }}</strong>
            <el-select v-if="editable" :model-value="item.fields.state" style="width:112px" @change="state=>save('EDIT',item.id,{...item.fields,state})">
              <el-option v-for="(label,key) in states" :key="key" :value="key" :label="label"/>
            </el-select>
            <el-tag v-else>{{states[item.fields.state]}}</el-tag>
          </header>
          <p>负责人 / 协作人　{{item.fields.assignee || '未填写'}}　·　计划完成　{{item.fields.due || '未设置'}}</p>
          <div class="note">{{item.fields.note || '暂无备注'}}</div>
          <div v-if="editable">
            <el-button link type="primary" @click="edit(item)">编辑</el-button>
            <el-button link type="danger" @click="confirmAction('REMOVE','确定删除「'+item.fields.title+'」？',item.id)">删除</el-button>
          </div>
        </article>
      </template>
    </section>
    <el-dialog v-model="editing" append-to-body :title="current?'编辑事项':'新增事项'" width="min(480px, 94vw)" :close-on-click-modal="false">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="事项名称" required><el-input v-model.trim="form.title" maxlength="100" show-word-limit placeholder="例如场地确认、人员安排、物资准备"/></el-form-item>
        <el-form-item label="状态"><el-radio-group v-model="form.state"><el-radio v-for="(label,key) in states" :key="key" :value="key">{{label}}</el-radio></el-radio-group></el-form-item>
        <el-form-item label="负责人或协作人"><el-input v-model.trim="form.assignee" maxlength="80" placeholder="填写姓名，不改变活动授权"/></el-form-item>
        <el-form-item label="计划完成日期"><el-date-picker v-model="form.due" value-format="YYYY-MM-DD"/></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.note" type="textarea" :rows="3" maxlength="500" show-word-limit/></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editing=false">取消</el-button>
        <el-button type="primary" :loading="busy" :disabled="!form.title?.trim()" @click="save(current?'EDIT':'ADD',current,form)">保存</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>
<script setup>
import { ref, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { statusName } from '@/constants/activity'
import { getPreparation, changePreparation } from '@/api/activity'
const props=defineProps({activity:{type:Object,required:true}})
const visible=ref(false), editing=ref(false), busy=ref(false), failed=ref(false)
const list=ref(null), form=ref({}), current=ref(null)
const progress=computed(()=>list.value?.progress)
const editable=computed(()=>list.value?.writable && !progress.value.confirmedAt)
const states={TODO:'未开始',DOING:'进行中',DONE:'已完成'}
function open(){ visible.value=true; load() }
function close(done){ if(!busy.value) done() }
async function load(){
  if(busy.value) return
  busy.value=true
  failed.value=false
  list.value=null
  try { list.value=await getPreparation(props.activity.id) }
  catch { failed.value=true }
  finally { busy.value=false }
}
function edit(item){
  current.value=item?.id || null
  form.value=item ? {...item.fields} : {title:'',state:'TODO',assignee:'',due:null,note:''}
  editing.value=true
}
async function confirmAction(action,text,id){
  try { await ElMessageBox.confirm(text,'活动筹备') } catch { return }
  await save(action,id)
}
async function save(action,id,fields){
  if(busy.value) return
  busy.value=true
  try {
    list.value=await changePreparation(props.activity.id,{revision:list.value.revision,action,id,fields})
    editing.value=false
    ElMessage.success('筹备清单已更新')
  } catch {
    // 请求拦截器展示业务错误，保留输入以便修正。
  } finally { busy.value=false }
}
</script>
<style scoped>
.prep{min-height:180px;color:#334a63;overflow-wrap:anywhere}
header{display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}
.progress{background:#f1f6fc;padding:16px;border-radius:10px;margin-top:16px}
.progress header{margin-bottom:12px}
article{border-bottom:1px solid #e2eaf3;padding:18px 0}
p,.note{font-size:14px;color:#61748a;line-height:1.7}
.note{white-space:pre-wrap;margin-bottom:8px}
a{color:#1764c0}
</style>
