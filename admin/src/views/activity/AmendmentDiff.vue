<template>
 <el-table :data="diff" size="small" border empty-text="暂无差异">
  <el-table-column prop="name" label="变更项" width="110"/>
  <el-table-column prop="before" label="原内容"/>
  <el-table-column prop="after" label="申请内容"/>
 </el-table>
</template>
<script setup>
import {computed} from 'vue'
const props=defineProps({snapshot:Object,organizations:Array,venues:Array})
const labels={title:'名称',description:'简介',contact:'联系方式',material:'材料链接',plan:'实施方案',location:'地点',start:'开始时间',end:'结束时间',signupStart:'报名开始',signupEnd:'报名截止',capacity:'人数上限',host:'主办组织',partners:'承办组织',rooms:'预约场地',forced:'强制参与',targets:'参与范围'}
function show(k,v){
 if(k==='forced')return v?'是':'否'
 if(k==='targets')return v.map(t=>t.name).join('、')||'无'
 if(['host','partners','rooms'].includes(k))return [v].flat().map(id=>(k==='rooms'?props.venues:props.organizations)?.find(o=>o.id===id)?.[k==='rooms'?'name':'orgName']||'#'+id).join('、')||'无'
 return v??'—'
}
const diff=computed(()=>Object.entries(labels).filter(([k])=>show(k,props.snapshot.original[k])!==show(k,props.snapshot.proposed[k])).map(([k,name])=>({name,before:show(k,props.snapshot.original[k]),after:show(k,props.snapshot.proposed[k])})))
</script>
