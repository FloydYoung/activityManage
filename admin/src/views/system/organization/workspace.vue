<template>
  <div v-if="ctx" class="page-stack">
    <PageHeader title="我的组织" description="通过顶部的组织菜单切换工作组织。组织角色仅在对应范围内生效。">
      <template #actions><el-button :icon="Refresh" @click="refresh">刷新</el-button></template>
    </PageHeader>
    <el-card shadow="never">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="主要组织">{{ primary?.orgName || '未指定' }}</el-descriptions-item>
        <el-descriptions-item label="工作组织">{{ store.workOrganization?.orgName || '未选择' }}</el-descriptions-item>
        <el-descriptions-item label="当前组织角色">{{ organizationRoles({ roles: ctx?.currentRoles || [] }) }}</el-descriptions-item>
        <el-descriptions-item label="组织数据范围">{{ scopeNames[ctx.dataScope] }}</el-descriptions-item>
      </el-descriptions>
    </el-card>
    <el-card shadow="never">
      <template #header><strong>有效归属</strong></template>
      <el-table :data="ctx.organizations" empty-text="暂无有效组织归属">
        <el-table-column label="组织" prop="orgName" />
        <el-table-column label="编码" prop="orgCode" />
        <el-table-column label="所属学院">
          <template #default="{ row }">{{ row.collegeName || '—' }}</template>
        </el-table-column>
        <el-table-column label="组织角色">
          <template #default="{ row }">{{ organizationRoles(row) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-card shadow="never">
      <template #header><strong>我的角色授权</strong></template>
      <el-alert title="自定义角色在对应工作空间按已接入的权限生效。即将到期指未来 7 天内到期。" :closable="false" />
      <AssignmentTable v-if="store.userInfo?.workspace" ref="mine" mine readonly />
      <el-empty v-else description="当前身份没有有效工作空间，请从顶部切换工作组织或选择其他身份。"/>
    </el-card>
    <el-card v-if="ctx.currentOrganizationId && ctx.permissions.includes('organization:manage')" shadow="never">
      <template #header><strong>管理范围内的组织</strong></template>
      <el-table v-loading="loading" :data="scope" empty-text="暂无可见组织">
        <el-table-column prop="orgName" label="组织名称" />
        <el-table-column prop="orgCode" label="组织编码" />
        <el-table-column label="类型">
          <template #default="{ row }">{{ types[row.orgType] }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { useUserStore } from '@/stores/user'
import { organizationRoles } from '@/utils/workOrganization'
import { getOrganizationScope } from '@/api/auth'
import AssignmentTable from '../AssignmentTable.vue'

const store = useUserStore()
const ctx = computed(() => store.organizationContext)
const primary = computed(() => ctx.value.organizations.find(o => o.organizationId === ctx.value.primaryOrganizationId))
const scopeNames = {
  GLOBAL: '全局', SELF: '仅本人', CURRENT_ORGANIZATION: '当前组织',
  ORGANIZATION_AND_DESCENDANTS: '当前组织及下级'
}
const types = { SCHOOL: '学校', COLLEGE: '二级学院', DEPARTMENT: '系', FUNCTIONAL_DEPARTMENT: '校级职能部门' }
const scope = ref([])
const loading = ref(false)
const mine = ref()
async function refresh() {
  await store.fetchInfo()
  await mine.value?.reload()
}

let requestId = 0
async function loadScope() {
  const id = ++requestId
  scope.value = []
  if (!ctx.value?.currentOrganizationId || !ctx.value.permissions.includes('organization:manage')) return
  loading.value = true
  try {
    const rows = await getOrganizationScope()
    if (id === requestId) scope.value = rows
  } catch {
    if (id === requestId) scope.value = []
  } finally {
    if (id === requestId) loading.value = false
  }
}

watch(ctx, loadScope, { immediate: true })
</script>
