<script setup>
defineProps({ rows: Array, states: Object, financial: Boolean, formatTime: Function })
</script>

<template>
  <el-table :data="rows" stripe>
    <el-table-column prop="version" :label="financial ? '财务版本' : '版本'" width="96" />
    <el-table-column :prop="financial ? 'org_name' : 'orgName'" label="审批组织" />
    <el-table-column label="审批节点">
      <template #default="{ row }">{{ financial ? row.step_name : row.step + ' · ' + row.nodeName }}</template>
    </el-table-column>
    <el-table-column label="状态">
      <template #default="{ row }">
        <el-tag :type="(row.nodeStatus ?? row.stage) === 'PENDING' ? 'warning' : 'info'">
          {{ states[row.nodeStatus ?? row.stage] ?? '未记录' }}
        </el-tag>
      </template>
    </el-table-column>
    <el-table-column label="办理人" prop="actor" />
    <el-table-column label="审批意见" prop="opinion" min-width="160" />
    <el-table-column v-if="!financial" label="办理时间" width="175">
      <template #default="{ row }">{{ formatTime(row.processed) }}</template>
    </el-table-column>
  </el-table>
</template>
