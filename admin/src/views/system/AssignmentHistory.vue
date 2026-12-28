<script setup>
import { ref } from 'vue'
import { assignmentHistory } from '@/api/roleAssignment'
import { assignmentFilters, minute, ranges, statuses, useAssignmentPage } from './assignmentView'

const props = defineProps(assignmentFilters)
const filter = ref({})
const applied = ref({})
function apply(reset = false) {
  if (reset) filter.value = {}
  const { dates, category, ...rest } = filter.value
  applied.value = {
    ...rest, fromDate: dates?.[0], toDate: dates?.[1],
    scope: props.scope || (category === 'CUSTOM' ? undefined : category),
    source: props.source || (category === 'CUSTOM' ? 'CUSTOM' : category ? 'BUILT_IN' : undefined)
  }
}
const { page, size, total, rows, loading, failed, reload, search } =
  useAssignmentPage(assignmentHistory, () => ({ ...props, ...applied.value, scope: props.scope || applied.value.scope, source: props.source || applied.value.source }))

const actions = {
  UPDATE_SCOPE: '修改数据范围', UPDATE_VALIDITY: '调整有效期', GRANT: '新增授权', ASSIGN: '分配角色', BATCH_GRANT: '批量授权', EDIT: '调整授权', UPDATE: '修改授权',
  DISABLE: '停用授权', ENABLE: '恢复授权', RESTORE: '恢复授权', REVOKE: '撤销授权', REMOVE: '移除角色'
}
function snapshot(data) {
  if (!data) return '无'
  let values = data
  if (typeof data === 'string') {
    try { values = JSON.parse(data) } catch { return data }
  }
  if (!values || typeof values !== 'object') return String(values ?? '无')
  const labels = {
    dataScope: '数据范围', startsAt: '生效', endsAt: '到期', expiresAt: '到期', status: '状态',
    roleCode: '角色编码', roleName: '角色名称', enabled: '启用', remark: '备注', version: '版本',
    organizationId: '组织 ID', directoryId: '角色目录 ID', roleId: '角色 ID', role: '角色'
  }
  return Object.entries(values).map(([key, value]) => {
    const name = key.replace(/_([a-z])/g, (_, c) => c.toUpperCase())
    let text = value ?? '—'
    if (name === 'dataScope') text = ranges[value] || text
    if (name === 'startsAt') text = minute(value, '立即')
    if (['endsAt', 'expiresAt'].includes(name)) text = minute(value, '长期')
    if (name === 'status') text = statuses[value]?.[0] || ({ 0: '已停用', 1: '启用' })[value] || text
    if (name === 'enabled') text = +value ? '是' : '否'
    return (labels[name] || key) + ' ' + text
  }).join(' · ') || '无'
}
defineExpose({ reload })
</script>

<template>
  <el-form inline @submit.prevent="apply()">
    <el-form-item><el-input v-model.trim="filter.keyword" clearable placeholder="账号、姓名、角色或组织" /></el-form-item>
    <el-form-item v-if="!source && !scope">
      <el-select v-model="filter.category" clearable placeholder="全部授权" style="width:150px">
        <el-option label="全局内置授权" value="GLOBAL" /><el-option label="组织内置授权" value="ORGANIZATION" />
        <el-option label="自定义角色授权" value="CUSTOM" />
      </el-select>
    </el-form-item>
    <el-form-item><el-select v-model="filter.operation" clearable placeholder="全部操作" style="width:145px">
      <el-option v-for="k in ['GRANT','REVOKE','ENABLE','DISABLE','UPDATE_SCOPE','UPDATE_VALIDITY','UPDATE']"
        :key="k" :value="k" :label="actions[k]" />
    </el-select></el-form-item>
    <el-form-item><el-input v-model.trim="filter.operator" clearable placeholder="操作人" style="width:140px"/></el-form-item>
    <el-form-item><el-date-picker v-model="filter.dates" type="daterange" value-format="YYYY-MM-DD"
      start-placeholder="起始日期" end-placeholder="结束日期" style="width:245px" /></el-form-item>
    <el-form-item><el-button type="primary" native-type="submit">查询</el-button><el-button @click="apply(true)">重置</el-button></el-form-item>
  </el-form>
  <el-button v-if="failed" type="primary" plain @click="reload">授权历史加载失败，重试</el-button>
  <template v-else>
    <el-table v-loading="loading" :data="rows" empty-text="暂无授权变更记录">
      <el-table-column type="expand">
        <template #default="{ row }">
          <el-descriptions border :column="1" size="small">
            <el-descriptions-item label="被授权用户">{{ row.username || row.userId }} · {{ row.realName || '未记录' }}</el-descriptions-item>
            <el-descriptions-item label="授权来源">{{ row.source === 'CUSTOM' ? '自定义' : '内置' }} · {{ row.scope === 'GLOBAL' ? '全局' : row.orgName || row.organizationId }}</el-descriptions-item>
            <el-descriptions-item label="操作前">{{ snapshot(row.beforeData) }}</el-descriptions-item>
            <el-descriptions-item label="操作后">{{ snapshot(row.afterData) }}</el-descriptions-item>
            <el-descriptions-item label="操作备注">{{ row.remark || '未记录' }}</el-descriptions-item>
          </el-descriptions>
        </template>
      </el-table-column>
      <el-table-column label="时间" width="150"><template #default="{ row }">{{ minute(row.createdAt) }}</template></el-table-column>
      <el-table-column label="操作" width="110"><template #default="{ row }">{{ row.originalOperation === 'BATCH_GRANT' ? '批量授权' : actions[row.operation] || row.operation }}</template></el-table-column>
      <el-table-column prop="username" label="授权账号" min-width="115" show-overflow-tooltip />
      <el-table-column label="角色 / 编码" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.roleName || '未记录' }}<br><small>{{ row.roleCode }}</small></template>
      </el-table-column>
      <el-table-column label="授权范围" min-width="130" show-overflow-tooltip>
        <template #default="{ row }">{{ row.scope === 'GLOBAL' ? '系统角色' : row.orgName || '组织角色' }}</template>
      </el-table-column>
      <el-table-column prop="actor" label="操作人" min-width="100" show-overflow-tooltip />
    </el-table>
    <el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next" :pager-count="5" @current-change="reload" @size-change="search" />
  </template>
</template>

<style scoped>
.el-pagination { margin-top: 16px; flex-wrap: wrap; }
.el-descriptions { margin: 0 24px; word-break: break-word; }
small { color: var(--el-text-color-secondary); }
</style>
