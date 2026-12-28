<script setup>
import {onMounted,ref} from 'vue'
import {ElMessage} from 'element-plus'
import request from '@/utils/request'
const props=defineProps({id:Number,can:Function}),emit=defineEmits(['changed'])
const path='/scoped/'+props.id+'/materials'
const data=ref(),busy=ref(false),form=ref(null)
const labels={phase:'执行阶段',location:'实际地点',leader:'负责人',content:'执行内容',difference:'计划偏差',problem:'存在问题',solution:'解决方式'}
onMounted(async()=>{data.value=await request.get(path)})
async function save(file){
 if(busy.value)return
 busy.value=true
 try{
  if(file){
   const body=new FormData()
   body.append('file',file)
   await request.post(path,body)
  }else{
   await request.post(path+'/record',{revision:data.value.revision,form:form.value})
  }
  ElMessage.success('保存成功')
  form.value=null
  emit('changed')
 }finally{busy.value=false}
}
async function download(item){
 const blob=await request.get(path+'/'+item.id,{responseType:'blob'})
 const a=document.createElement('a')
 a.href=URL.createObjectURL(blob);a.download=item.original_name;a.click()
 setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
</script>
<template>
 <el-card v-if="data" shadow="never" style="margin-bottom:16px" v-loading="busy">
  <strong>成果材料 · {{data.items.length}} 件</strong>
  <el-button v-if="data.manage&&can('execution:manage')" type="primary" plain @click="form={count:0}">追加执行记录</el-button>
  <el-upload v-if="data.upload&&can('execution:upload')" :show-file-list="false" :http-request="o=>save(o.file)">
   <el-button>上传成果照片</el-button>
  </el-upload>
  <div v-for="item in data.items" :key="item.id">{{item.original_name}}
   <el-button v-if="data.download&&can('execution:download')" link type="primary" @click="download(item)">下载</el-button>
  </div>
 </el-card>
 <el-dialog :model-value="!!form" title="追加执行记录" @close="form=null" width="min(540px,95vw)">
  <el-form v-if="form" label-width="100px" :disabled="busy">
   <el-form-item v-for="k in ['start','end']" :key="k" :label="k==='start'?'实际开始':'实际结束'" required>
    <el-date-picker v-model="form[k]" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DDTHH:mm"/>
   </el-form-item>
   <el-form-item label="参与人数" required><el-input-number v-model="form.count" :min="0" :precision="0"/></el-form-item>
   <el-form-item v-for="(label,k) in labels" :key="k" :label="label" required>
    <el-input v-model="form[k]" type="textarea" autosize/>
   </el-form-item>
  </el-form>
  <template #footer><el-button type="primary" :loading="busy" @click="save()">保存</el-button></template>
 </el-dialog>
</template>
