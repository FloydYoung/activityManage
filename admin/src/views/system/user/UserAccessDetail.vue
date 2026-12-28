<template>
  <el-drawer :model-value="true" title="用户详情" size="min(1160px, 96vw)" @closed="$emit('close')">
    <el-descriptions :column="2" border>
      <el-descriptions-item label="账号">{{ user.username }}</el-descriptions-item>
      <el-descriptions-item label="姓名">{{ user.realName || '—' }}</el-descriptions-item>
      <el-descriptions-item label="账号状态">{{ user.status ? '启用' : '停用' }}</el-descriptions-item>
      <el-descriptions-item label="主要组织">{{ profile?.primaryName || '—' }}</el-descriptions-item>
      <el-descriptions-item label="所属组织" :span="2">{{ profile?.organizations || '—' }}</el-descriptions-item>
    </el-descriptions>
    <el-button v-if="failed" link type="primary" @click="load">组织信息获取失败，点击重试</el-button>
    <el-alert title="自定义角色在对应工作空间按已接入的权限生效。" :closable="false" />
    <el-tabs v-model="tab">
      <el-tab-pane label="系统角色" name="GLOBAL" />
      <el-tab-pane label="组织角色" name="ORGANIZATION" />
      <el-tab-pane label="自定义角色" name="CUSTOM" />
      <el-tab-pane label="授权历史" name="history" />
    </el-tabs>
    <AssignmentHistory v-if="tab === 'history'" :user-id="user.id" />
    <AssignmentTable v-else :key="tab" :user-id="user.id" readonly
                     :source="tab === 'CUSTOM' ? 'CUSTOM' : undefined"
                     :scope="tab === 'CUSTOM' ? undefined : tab" />
  </el-drawer>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { assignmentUsers } from '@/api/roleAssignment'
import AssignmentTable from '../AssignmentTable.vue'
import AssignmentHistory from '../AssignmentHistory.vue'

const props = defineProps({ user: { type: Object, required: true } })
defineEmits(['close'])
const tab = ref('GLOBAL')
const profile = ref()
const failed = ref(false)
async function load() {
  failed.value = false
  try {
    const { rows } = await assignmentUsers({ userId: props.user.id, page: 1, size: 1 })
    profile.value = rows.find(row => row.userId === props.user.id)
    failed.value = !profile.value
  } catch {
    failed.value = true
  }
}
onMounted(load)
</script>

<style scoped>
.el-alert { margin: 16px 0; }
</style>
