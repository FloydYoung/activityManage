<template>
  <div>
    <PageHeader title="用户角色分配" description="按用户维护系统角色。自定义角色在对应工作空间按已接入的权限生效。">
      <template #actions>
        <el-button :icon="Refresh" @click="refresh">刷新</el-button>
      </template>
    </PageHeader>
    <div class="page-stack">
      <el-card class="filter-card">
        <el-form inline @submit.prevent="apply">
          <el-form-item label="姓名"><el-input v-model.trim="form.realName" clearable placeholder="输入姓名" /></el-form-item>
          <el-form-item label="账号"><el-input v-model.trim="form.username" clearable placeholder="输入登录账号" /></el-form-item>
          <el-form-item label="所属组织">
            <el-tree-select v-model="form.organizationId" :data="tree" node-key="id" :props="{ label: 'orgName' }"
                            filterable clearable check-strictly placeholder="全部组织" />
          </el-form-item>
          <el-form-item label="系统角色">
            <el-select v-model="form.directoryId" clearable filterable placeholder="全部角色">
              <el-option v-for="role in catalog" :key="role.id" :value="role.id" :label="role.name + ' · ' + role.code" />
            </el-select>
          </el-form-item>
          <el-form-item label="账号状态">
            <el-select v-model="form.accountStatus" clearable placeholder="全部">
              <el-option label="启用" :value="1" /><el-option label="停用" :value="0" />
            </el-select>
          </el-form-item>
          <el-form-item label="有效自定义角色">
            <el-select v-model="form.hasCustom" clearable placeholder="全部">
              <el-option label="有" :value="true" /><el-option label="无" :value="false" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :icon="Search" native-type="submit">查询</el-button>
            <el-button @click="reset">重置</el-button>
          </el-form-item>
        </el-form>
        <el-button v-if="optionsFailed" link type="primary" @click="loadOptions">筛选选项加载失败，重试</el-button>
      </el-card>
      <el-card>
        <el-button v-if="failed" @click="reload">用户加载失败，点击重试</el-button>
        <el-table v-else v-loading="loading" :data="rows" empty-text="暂无符合条件的用户" stripe>
          <el-table-column label="用户 / 登录账号" min-width="145" show-overflow-tooltip>
            <template #default="{row}">{{ row.realName || '—' }}<br><small>{{ row.username }}</small></template>
          </el-table-column>
          <el-table-column label="所属组织 / 主要组织" min-width="180" show-overflow-tooltip>
            <template #default="{row}">{{ row.organizations || '—' }}<br><small>主要组织 · {{ row.primaryName || '未指定' }}</small></template>
          </el-table-column>
          <el-table-column label="账号状态" width="94">
            <template #default="{row}"><el-tag :type="+row.accountStatus ? 'success' : 'info'">{{ +row.accountStatus ? '启用' : '停用' }}</el-tag></template>
          </el-table-column>
          <el-table-column label="内置系统角色" min-width="130" show-overflow-tooltip>
            <template #default="{row}">{{ row.builtinNames || '—' }}</template>
          </el-table-column>
          <el-table-column label="自定义系统角色" min-width="145" show-overflow-tooltip>
            <template #default="{row}">{{ row.customNames || '—' }}</template>
          </el-table-column>
          <el-table-column label="有效角色" width="86" align="center">
            <template #default="{row}"><el-button link type="primary" @click="open(row, 'assigned')">{{ row.effectiveCount }}</el-button></template>
          </el-table-column>
          <el-table-column label="最近授权" width="150">
            <template #default="{row}">{{ minute(row.lastGranted) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="175" fixed="right">
            <template #default="{row}">
              <el-button link type="primary" @click="open(row, 'grant')">分配角色</el-button>
              <el-button link @click="open(row, 'history')">分配历史</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" :page-sizes="[10,20,50,100]"
                       layout="total, sizes, prev, pager, next, jumper" @current-change="reload" @size-change="search" />
      </el-card>
    </div>
    <GlobalRoleDrawer v-if="selected" :user="selected" :initial-tab="initialTab" @close="selected = null" @changed="reload" />
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { Search, Refresh } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { getOrganizationTree } from '@/api/organization'
import { roleCatalog } from '@/api/role'
import { assignmentUsers } from '@/api/roleAssignment'
import { minute, useAssignmentPage } from '../assignmentView'
import GlobalRoleDrawer from './GlobalRoleDrawer.vue'

const form = ref({}), filters = ref({})
const { page, size, total, rows, loading, failed, reload, search } = useAssignmentPage(assignmentUsers, () => filters.value)
const tree = ref([]), catalog = ref([]), optionsFailed = ref(false)
const selected = ref(), initialTab = ref('')
let requestId = 0
async function loadOptions() {
  const id = ++requestId
  try {
    const [orgs, roles] = await Promise.all([getOrganizationTree(), roleCatalog(false)])
    if (id !== requestId) return
    tree.value = orgs
    catalog.value = roles
    optionsFailed.value = false
  } catch {
    if (id === requestId) optionsFailed.value = true
  }
}
function refresh() {
  loadOptions()
  reload()
}
function apply() {
  filters.value = { ...form.value }
}
function reset() {
  form.value = {}
  apply()
}
function open(user, tab) {
  selected.value = user
  initialTab.value = tab
}
onMounted(loadOptions)
</script>

<style scoped>
.filter-card .el-input, .filter-card .el-select { width: 188px; }
.el-pagination { margin-top: 16px; flex-wrap: wrap; justify-content: flex-end; }
small { color: var(--el-text-color-secondary); }
</style>
