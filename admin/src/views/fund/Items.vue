<template>
  <el-table :data="items" size="small" border>
    <el-table-column v-for="(label,k) in fields" :key="k" :label="label" :min-width="['unit','quantity'].includes(k)?75:110">
      <template #default="{row}">
        <el-input v-if="edit" v-model="row[k]" :aria-label="label"/>
        <span v-else>{{row[k]}}</span>
      </template>
    </el-table-column>
    <el-table-column label="小计" align="right" min-width="105"><template #default="{row}">{{money(line(row))}}</template></el-table-column>
    <el-table-column v-if="edit" width="55"><template #default="slot"><el-button link type="danger" @click="items.splice(slot.$index,1)">移除</el-button></template></el-table-column>
  </el-table>
</template>
<script setup>
import { line,money } from './money'
defineProps({items:Array,edit:Boolean})
const fields={item:'项目',quantity:'数量',unit:'单位',unitPrice:'单价',purpose:'用途',remark:'备注'}
</script>
