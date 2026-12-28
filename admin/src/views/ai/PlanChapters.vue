<script setup>
import {computed, ref} from 'vue'
import {ElMessage, ElMessageBox} from 'element-plus'
import {defaultChapters, hasContent} from './planContent'

const props = defineProps({plan:Object, chapters:Array})
const emit = defineEmits(['apply'])
const opened = ref(false)
const draft = ref([])
const expanded = ref('')
const enabled = computed(() => draft.value.filter(c => c.visible).length)
let initial
let serial = 0
function open() {
  draft.value = props.chapters.map(c => ({...c}))
  initial = JSON.stringify(draft.value)
  expanded.value = ''
  opened.value = true
}
defineExpose({open})

async function close() {
  if (initial !== JSON.stringify(draft.value)) {
    try { await ElMessageBox.confirm('放弃本次未确认的章节调整？','尚未保存') }
    catch { return }
  }
  opened.value = false
}
function move(from,to) {
  if (from < 1 || to < 1 || to >= draft.value.length) return
  const [row] = draft.value.splice(from,1)
  draft.value.splice(to,0,row)
}
function restore(showAll=false) {
  const items = draft.value
  draft.value = [...defaultChapters().map(d => items.find(c => c.key === d.key)), ...items.filter(c => c.custom)]
  if (showAll) draft.value.forEach(c => {c.visible=true})
}
function add() {
  const key = 'custom-' + ++serial
  draft.value.push({key,custom:true,type:'text',title:'',body:'',visible:true})
  expanded.value = key
}
async function remove(c) {
  if (!c.custom) return
  if (hasContent(props.plan,c)) {
    try { await ElMessageBox.confirm('删除后将移除该章节正文，是否继续？','删除自定义章节',{type:'warning'}) }
    catch { return }
  }
  draft.value = draft.value.filter(item => item.key !== c.key)
}
function apply() {
  const names = new Set()
  for (const c of draft.value) {
    const title = c.title.trim()
    if (!title || title.length > 30 || names.has(title)) {
      const target = c.custom ? c : draft.value.find(x => x.custom && x.title.trim() === title)
      expanded.value = target.key
      return ElMessage.warning('章节名称须为 1 至 30 字，且不能重复')
    }
    c.title = title
    names.add(title)
  }
  emit('apply',draft.value.map(c => ({...c})))
  opened.value = false
}
</script>
<template>
  <el-drawer v-model="opened" title="策划书章节管理" size="min(640px, 96vw)" :before-close="close" destroy-on-close>
    <div class="hint">可根据活动实际需要调整策划书内容及展示顺序。</div>
    <p class="hint">隐藏不会删除正文。自定义章节仅用于本次策划预览和复制，不写入立项或活动表单。</p>
    <div class="tools">
      <b>已开启 {{ enabled }} / {{ draft.length }}</b>
      <el-button link type="primary" @click="draft.forEach(c=>c.visible=true)">全部显示</el-button>
      <el-button link @click="restore()">恢复默认排序</el-button>
      <el-button link @click="restore(true)">恢复默认配置</el-button>
    </div>
    <article v-for="(c,i) in draft" :key="c.key" :data-chapter="c.key">
      <div class="row">
        <el-switch v-model="c.visible" :aria-label="c.title" :disabled="c.required"/>
        <strong>{{ c.title || '新章节' }}</strong>
        <el-tag v-if="c.required" size="small">必选</el-tag>
        <el-tag v-if="c.custom" size="small" type="success">自定义</el-tag>
        <small v-if="!hasContent(plan,c)">暂无内容</small>
        <template v-if="!c.required">
          <el-button link :disabled="i===1" @click="move(i,i-1)">上移</el-button>
          <el-button link :disabled="i===draft.length-1" @click="move(i,i+1)">下移</el-button>
        </template>
        <template v-if="c.custom">
          <el-button link type="primary" @click="expanded=expanded===c.key?'':c.key">{{ expanded===c.key?'收起':'编辑' }}</el-button>
          <el-button link type="danger" @click="remove(c)">删除</el-button>
        </template>
      </div>
      <el-form v-if="c.custom && expanded===c.key" label-width="90px" class="form">
        <el-form-item label="章节名称" required>
          <el-input v-model="c.title" maxlength="30" show-word-limit placeholder="例如比赛规则"/>
        </el-form-item>
        <el-form-item label="显示位置">
          <el-select :model-value="i" @change="v=>move(i,v)">
            <el-option v-for="n in draft.length-1" :key="n" :label="'第 '+(n+1)+' 位'" :value="n"/>
          </el-select>
        </el-form-item>
        <el-form-item label="正文格式">
          <el-radio-group v-model="c.type"><el-radio value="text">多行文本</el-radio><el-radio value="list">条目列表</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="章节内容">
          <el-input v-model="c.body" type="textarea" :autosize="{minRows:3,maxRows:9}" :placeholder="c.type==='list'?'每行一项':'填写正文'"/>
        </el-form-item>
      </el-form>
    </article>
    <el-button type="primary" plain class="add" @click="add">新增自定义章节</el-button>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" @click="apply">确认配置</el-button>
    </template>
  </el-drawer>
</template>
<style scoped>
.hint,small{color:#62748a;font-size:13px}
.tools,.row{display:flex;align-items:center;gap:10px;flex-wrap:wrap;padding:12px 4px;color:#284866}
.tools{background:#f0f6fc;padding:12px}
article{border-bottom:1px solid #e2eaf2}
strong,.tools b{flex:1;min-width:95px;font-size:14px;overflow-wrap:anywhere}
.row .el-button,.tools .el-button{margin:0}
.add{width:100%;margin-top:16px}
.form{padding:12px;background:#f7f9fc}
</style>
