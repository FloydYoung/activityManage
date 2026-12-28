<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { getOrganizationTree } from '@/api/organization'
import { roleCatalog, listRoles } from '@/api/role'
import { assignmentUsers } from '@/api/roleAssignment'
import { getUser } from '@/api/user'
import { statuses, types, useAssignmentPage } from './assignmentView'
import UserOrganizationDrawer from './user/UserOrganizationDrawer.vue'
import AssignmentTable from './AssignmentTable.vue'
import AssignmentHistory from './AssignmentHistory.vue'
import RoleBatchDrawer from './RoleBatchDrawer.vue'

const roots = ref([]), catalog = ref([]), builtin = ref([])
const tree = ref(), table = ref(), member = ref(), batch = ref()
const organizationId = ref(), source = ref(), status = ref(), role = ref(), treeSearch = ref('')
const loading = ref(false), error = ref(''), history = ref(false), choosing = ref(false)
const owner = computed(() => builtin.value.find(r => r.roleCode === 'ACTIVITY_OWNER'))
const roles = computed(() => catalog.value.filter(r => !source.value || r.source === source.value))
const flatten = nodes => nodes.flatMap(node => [node, ...flatten(node.children || [])])
const organizations = computed(() => flatten(roots.value))
const selectedOrg = computed(() => organizations.value.find(org => org.id === organizationId.value))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [orgs, options, built] = await Promise.all([getOrganizationTree(), roleCatalog(true), listRoles()])
    roots.value = orgs
    catalog.value = options
    builtin.value = built
  } catch (e) {
    error.value = e.message || '加载组织或角色失败'
  } finally { loading.value = false }
}
onMounted(load)
watch(treeSearch, value => tree.value?.filter(value.trim()))
function reset() {
  treeSearch.value = ''
  tree.value?.setCurrentKey(null)
  role.value = source.value = status.value = organizationId.value = undefined
  table.value?.reset()
}

// 由角色目录和组织授权页共用同一套人员选择、权限预览、批量确认与有效期设置。
const targetOrg = ref(), targetRole = ref()
const target = computed(() => organizations.value.find(org => org.id === targetOrg.value))
const allowed = computed(() => catalog.value.filter(r => r.enabled && r.types?.split(',').includes(target.value?.orgType)))
function chooseRole() {
  targetOrg.value = selectedOrg.value?.status ? organizationId.value : undefined
  targetRole.value = allowed.value.find(r => r.id === role.value)?.id
  choosing.value = true
}
function next() {
  const selected = allowed.value.find(r => r.id === targetRole.value)
  if (!selected || !target.value?.status) return
  choosing.value = false
  batch.value.open(selected, targetOrg.value)
}

// 维护用户归属和负责人组织范围时使用原有内置授权流程。
const usersVisible = ref(false), userKeyword = ref(''), userQuery = ref(''), opening = ref(false)
const { page, size, rows, total, loading: querying, failed, reload, search } =
  useAssignmentPage(params => usersVisible.value ? assignmentUsers(params) : { rows: [], total: 0 },
    () => ({ keyword: userQuery.value, ...(!usersVisible.value && { skip: true }) }))
function searchUsers() {
  const value = userKeyword.value.trim()
  if (userQuery.value === value) search()
  else userQuery.value = value
}
async function manageUser(user) {
  if (opening.value) return
  opening.value = true
  try {
    const data = await getUser(user.userId)
    if (usersVisible.value) member.value.open(data)
  } catch {
    // 请求拦截器已提示。
  } finally { opening.value = false }
}
function updated() {
  if (usersVisible.value) reload()
  table.value?.reload()
}
</script>

<template>
  <PageHeader title="组织角色授权" description="按授权组织查看人员。新增授权要求账号已归属该组织，数据范围单独设置。">
    <template #actions>
      <el-button :disabled="loading || !!error" @click="usersVisible = true">按用户维护归属与内置角色</el-button>
      <el-button type="primary" :icon="Plus" :disabled="loading || !!error" @click="chooseRole">新增组织授权</el-button>
    </template>
  </PageHeader>
  <el-result v-if="error" icon="error" :title="error"><template #extra><el-button @click="load">重新加载</el-button></template></el-result>
  <div v-else v-loading="loading" class="org-layout">
    <el-card shadow="never">
      <div class="heading">
        <strong>授权组织</strong>
        <el-button link type="primary" @click="organizationId = undefined; tree.setCurrentKey(null)">全部组织</el-button>
      </div>
      <el-input v-model="treeSearch" placeholder="搜索组织" clearable :prefix-icon="Search" />
      <el-tree ref="tree" :data="roots" node-key="id" :props="{ label: 'orgName' }" default-expand-all
        highlight-current :expand-on-click-node="false" :indent="12"
        :filter-node-method="(text, node) => node.orgName.includes(text)"
        @node-click="node => organizationId = node.id">
        <template #default="{ data }">
          <span class="org-name" :title="data.orgName + ' · ' + types[data.orgType]">{{ data.orgName }}</span>
          <el-tag v-if="!data.status" type="info" size="small">停用</el-tag>
        </template>
      </el-tree>
    </el-card>
    <el-card shadow="never">
      <div class="heading">
        <strong>{{ selectedOrg?.orgName || '全部组织' }}</strong>
        <el-button link type="primary" @click="history = true">授权历史</el-button>
      </div>
      <AssignmentTable ref="table" scope="ORGANIZATION" :organization-id="organizationId"
        :source="source" :status="status" :directory-id="role === 'owner' ? undefined : role"
        :base-id="role === 'owner' ? owner.id : undefined">
        <template #filters>
          <el-select v-model="source" placeholder="全部来源" clearable @change="role = undefined">
            <el-option label="系统内置" value="BUILT_IN" />
            <el-option label="自定义角色" value="CUSTOM" />
          </el-select>
          <el-select v-model="role" placeholder="全部角色" class="role" filterable clearable>
            <el-option v-for="r in roles" :key="r.id" :label="r.name + ' · ' + r.code" :value="r.id" />
            <el-option v-if="owner && source !== 'CUSTOM'" label="负责人组织范围 · ACTIVITY_OWNER" value="owner" />
          </el-select>
          <el-select v-model="status" placeholder="全部授权状态" clearable>
            <el-option v-for="([name], key) in statuses" :key="key" :value="key"
              :label="key === 'ACTIVE' ? '有效（含即将到期）' : key === 'EXPIRING' ? '7 天内到期' : name" />
          </el-select>
        </template>
        <template #actions><el-button @click="reset">重置</el-button></template>
      </AssignmentTable>
    </el-card>
  </div>

  <el-dialog v-model="choosing" title="新增组织授权" width="min(540px,94vw)" destroy-on-close>
    <el-form label-width="95px">
      <el-form-item required label="授权组织">
        <el-tree-select v-model="targetOrg" node-key="id" :data="roots" default-expand-all
          :props="{ label: 'orgName', disabled: node => !node.status }" check-strictly filterable
          placeholder="选择已启用的组织" @change="targetRole = undefined" />
      </el-form-item>
      <el-form-item required label="组织角色">
        <el-select v-model="targetRole" :disabled="!target" filterable placeholder="选择适用的组织角色">
          <el-option v-for="r in allowed" :key="r.id" :value="r.id"
            :label="r.name + ' · ' + (r.source === 'CUSTOM' ? '自定义' : '内置') + ' · ' + r.code" />
        </el-select>
      </el-form-item>
    </el-form>
    <el-alert :closable="false" title="下一步可查看权限、选择用户并设置有效期。负责人组织范围请从“按用户维护归属与内置角色”办理。" />
    <template #footer>
      <el-button @click="choosing = false">取消</el-button>
      <el-button type="primary" :disabled="!targetRole" @click="next">下一步，选择用户</el-button>
    </template>
  </el-dialog>
  <RoleBatchDrawer ref="batch" @saved="updated" />

  <el-drawer v-model="usersVisible" title="按用户维护归属与内置角色" size="min(820px,96vw)" destroy-on-close>
    <div class="heading">
      <el-input v-model="userKeyword" placeholder="搜索全部用户的姓名或账号" clearable @keyup.enter="searchUsers" @clear="searchUsers" />
      <el-button type="primary" :icon="Search" @click="searchUsers">查询</el-button>
    </div>
    <el-button v-if="failed" @click="reload">加载失败，重试</el-button>
    <el-table v-else v-loading="querying || opening" :data="rows" empty-text="暂无匹配用户">
      <el-table-column prop="realName" label="姓名" />
      <el-table-column prop="username" label="账号" min-width="140" show-overflow-tooltip />
      <el-table-column prop="organizations" label="所属组织" min-width="140" show-overflow-tooltip />
      <el-table-column prop="primaryName" label="主要组织" min-width="120" show-overflow-tooltip />
      <el-table-column label="操作" width="90">
        <template #default="{ row }"><el-button link type="primary" @click="manageUser(row)">维护授权</el-button></template>
      </el-table-column>
    </el-table>
    <el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" :page-sizes="[10,20,50]"
      layout="total, sizes, prev, pager, next" :pager-count="5" @current-change="reload" @size-change="search" />
  </el-drawer>
  <UserOrganizationDrawer ref="member" :roles="builtin" @changed="updated" />
  <el-drawer v-model="history" :title="(selectedOrg?.orgName || '全部组织') + ' · 授权历史'" destroy-on-close size="min(980px,96vw)">
    <AssignmentHistory scope="ORGANIZATION" :organization-id="organizationId" :source="source"
      :directory-id="role === 'owner' ? undefined : role" :base-id="role === 'owner' ? owner.id : undefined" />
  </el-drawer>
</template>

<style scoped>
.org-layout { display: grid; grid-template-columns: 225px minmax(0, 1fr); gap: 14px; }
.heading { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 14px; color: #244365; }
.el-tree { margin-top: 12px; max-height: 64vh; overflow: auto; }
.org-name { overflow: hidden; text-overflow: ellipsis; }
.el-select { width: 150px; }
.el-select.role { width: 210px; }
.el-form .el-select { width: 100%; }
.el-pagination { margin-top: 16px; flex-wrap: wrap; }
@media (max-width: 1100px) {
  .org-layout { grid-template-columns: minmax(0, 1fr); }
  .el-tree { max-height: 190px; }
}
</style>
