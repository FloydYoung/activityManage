<script setup>
import { computed, ref, watch } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh } from '@element-plus/icons-vue'
import { assignments, myAssignments, changeGrant } from '@/api/roleAssignment'
import { listRoles } from '@/api/role'
import { getUser, getUserRoles, assignUserRoles } from '@/api/user'
import { assignmentFilters, minute, period, ranges, statuses, types, useAssignmentPage } from './assignmentView'
import AssignmentHistory from './AssignmentHistory.vue'
import GrantTerms from './GrantTerms.vue'
import UserOrganizationDrawer from './user/UserOrganizationDrawer.vue'

const props = defineProps({ ...assignmentFilters, status: String, mine: Boolean, readonly: Boolean })
const emit = defineEmits(['changed'])
const store = useUserStore()
const readOnly = computed(() => props.mine || props.readonly)
const keyword = ref(''), submitted = ref('')
const filters = () => {
  const { mine, readonly, ...values } = props
  return { ...values, keyword: submitted.value }
}
const { page, size, total, rows, loading, failed, search, reload } =
  useAssignmentPage(params => props.mine ? myAssignments(params) : assignments(params), filters)
function submitSearch() {
  const value = keyword.value.trim()
  if (value === submitted.value) search()
  else submitted.value = value
}
function reset() {
  keyword.value = ''
  submitSearch()
}
defineExpose({ reload, reset })

const active = ref({}), dialog = ref(''), busy = ref(false), form = ref({})
const organizationDrawer = ref(), builtinRoles = ref([])
const custom = row => row.source === 'CUSTOM'
const scopeLabel = row => row.scope === 'GLOBAL' ? '系统角色' : row.orgName || '组织角色'
const rangeLabel = row => ranges[row.dataScope] || (custom(row) ? '未设置' : '按内置规则')
function canManage(row) {
  if (readOnly.value || row.status === 'REVOKED') return false
  if (custom(row)) return !!row.id
  if (row.scope === 'ORGANIZATION') return !!row.id
  return !!row.baseId && row.roleCode !== 'STUDENT' && row.userId !== store.userInfo?.userId
}
const subject = row => [row.username, scopeLabel(row), row.roleName].join(' · ')
const toTime = t => t ? String(t).replace(' ', 'T').slice(0, 16) + ':00' : null
function terms(row) {
  return {
    dataScope: row.scope === 'GLOBAL' ? null : row.dataScope,
    startsAt: toTime(row.startsAt), endsAt: toTime(row.endsAt), remark: row.remark?.trim() || ''
  }
}
const dirty = computed(() => dialog.value === '调整授权' &&
  JSON.stringify(terms(form.value)) !== JSON.stringify(terms(active.value)))
const confirm = (title, text) => ElMessageBox.confirm(text, title, {
  type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消'
}).then(() => true, () => false)
const canClose = async () => !busy.value && (!dirty.value || await confirm('关闭编辑', '确认放弃本次未保存的授权调整？'))
onBeforeRouteLeave(canClose)
async function close() {
  if (await canClose()) dialog.value = ''
}
function open(row, name) {
  if (busy.value) return
  active.value = row
  form.value = terms(row)
  dialog.value = name
}
watch(() => [props.scope, props.userId, props.directoryId, props.organizationId, props.mine], () => {
  dialog.value = ''
  active.value = {}
})
async function changed() {
  dialog.value = ''
  emit('changed')
  await reload()
}
async function perform(fn) {
  if (readOnly.value || busy.value) return
  busy.value = true
  try {
    await fn()
  } catch {
    // 请求拦截器已展示后端业务提示。
  } finally { busy.value = false }
}
function manageBuiltIn(row) {
  return perform(async () => {
    const [user, roles] = await Promise.all([getUser(row.userId), listRoles()])
    builtinRoles.value = roles
    organizationDrawer.value.open(user)
  })
}
function revokeGlobal(row) {
  return perform(async () => {
    const previous = (await getUserRoles(row.userId)).map(r => r.id)
    if (!previous.includes(row.baseId)) {
      ElMessage.warning('授权已变化，请重新核对')
      return reload()
    }
    if (!await confirm('撤销内置系统角色', subject(row) + '。撤销后原登录会话将失效，其他角色保持不变。')) return
    await assignUserRoles(row.userId, previous.filter(id => id !== row.baseId), previous)
    ElMessage.success('已撤销系统角色')
    await changed()
  })
}
const actions = { EDIT: '调整', DISABLE: '停用', RESTORE: '恢复', REVOKE: '撤销' }
function update(row, operation) {
  return perform(async () => {
    const changes = { operation, version: row.version }
    let message = subject(row) + '。'
    if (operation === 'EDIT') {
      if (!dirty.value) return ElMessage.info('授权未发生变化')
      const values = terms(form.value)
      if (values.endsAt && values.startsAt && values.endsAt <= values.startsAt)
        return ElMessage.warning('结束时间必须晚于开始时间')
      if (values.endsAt && Date.parse(values.endsAt + '+08:00') <= Date.now())
        return ElMessage.warning('请设置晚于当前时间的结束时间')
      Object.assign(changes, values)
      message += '有效期从「' + period(row) + '」改为「' + period(values) + '」。'
      if (row.scope === 'ORGANIZATION') message += '调整后范围为' + ranges[values.dataScope] + '。'
      if (values.remark !== terms(row).remark) message += '备注调整为「' + (values.remark || '空') + '」。'
    } else if (operation === 'REVOKE') message += '撤销后保留历史，重新授权需新增记录。'
    else if (operation === 'DISABLE') message += '停用后此条授权不再有效，其他组织的授权保持不变。'
    else message += '恢复后按账号、组织归属、角色状态及有效期重新判断。'
    if (!await confirm('确认' + actions[operation] + '授权', message)) return
    await changeGrant(row.id, changes)
    ElMessage.success('已' + actions[operation] + '授权')
    await changed()
  })
}
</script>

<template>
  <section class="assignments">
    <div class="tools">
      <slot name="filters" />
      <template v-if="!userId && !mine">
        <el-input v-model="keyword" placeholder="姓名或账号" clearable @keyup.enter="submitSearch" @clear="submitSearch" />
        <el-button type="primary" :icon="Search" @click="submitSearch">查询</el-button>
      </template>
      <el-button :icon="Refresh" :loading="loading" @click="reload">刷新</el-button>
      <slot name="actions" />
    </div>
    <el-alert v-if="!mine && rows.some(custom)" type="info" :closable="false"
      title="自定义角色的授权状态仅说明关联关系是否有效，实际权限受工作空间与数据范围限制。" />
    <el-button v-if="failed" plain @click="reload">授权查询失败，点击重试</el-button>
    <template v-else>
      <el-table v-loading="loading" :data="rows" empty-text="暂无匹配授权">
        <el-table-column v-if="!mine && !userId" label="姓名 / 账号" min-width="155" show-overflow-tooltip>
          <template #default="{ row }">{{ row.realName || '未记录' }}<br><small>{{ row.username }}</small></template>
        </el-table-column>
        <el-table-column label="角色 / 编码" min-width="177" show-overflow-tooltip>
          <template #default="{ row }">
            <el-tag size="small" :type="custom(row) ? 'success' : 'primary'">{{ custom(row) ? '自定义' : '内置' }}</el-tag>
            {{ row.roleName }}<br><small>{{ row.roleCode }}</small>
          </template>
        </el-table-column>
        <el-table-column v-if="scope !== 'GLOBAL'" label="授权组织 / 数据范围" min-width="152" show-overflow-tooltip>
          <template #default="{ row }">{{ scopeLabel(row) }}<br><small>{{ rangeLabel(row) }}</small></template>
        </el-table-column>
        <el-table-column label="生效 / 截止" width="158">
          <template #default="{ row }">
            {{ minute(row.startsAt, row.source === 'BUILT_IN' ? '授予时' : '立即') }}<br>
            <small>{{ minute(row.endsAt, '长期有效') }}</small>
          </template>
        </el-table-column>
        <el-table-column label="授权状态" width="98">
          <template #default="{ row }">
            <el-tag :type="statuses[row.status]?.[1] || 'info'">{{ statuses[row.status]?.[0] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="!mine" label="操作人 / 最近操作" min-width="155" show-overflow-tooltip>
          <template #default="{ row }">{{ row.actor || '未记录' }}<br><small>{{ minute(row.updatedAt || row.createdAt) }}</small></template>
        </el-table-column>
        <el-table-column v-if="!mine && !userId" label="所属组织 / 主要组织" min-width="153" show-overflow-tooltip>
          <template #default="{ row }">{{ row.organizations || '无' }}<br><small>{{ row.primaryName || '无' }}</small></template>
        </el-table-column>
        <el-table-column label="操作" :width="readOnly ? 72 : 162" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row, '授权详情')">详情</el-button>
            <template v-if="!readOnly">
              <el-button link @click="open(row, '授权历史')">历史</el-button>
              <el-dropdown v-if="canManage(row)" trigger="click" :disabled="busy">
                <el-button link type="primary" :disabled="busy">管理</el-button>
                <template #dropdown>
                  <el-dropdown-menu v-if="custom(row)">
                    <el-dropdown-item @click="open(row, '调整授权')">调整授权</el-dropdown-item>
                    <el-dropdown-item v-if="row.enabled === 0" :disabled="!row.roleEnabled || !row.accountStatus || row.status === 'EXPIRED'" @click="update(row, 'RESTORE')">恢复授权</el-dropdown-item>
                    <el-dropdown-item v-else @click="update(row, 'DISABLE')">停用授权</el-dropdown-item>
                    <el-dropdown-item divided @click="update(row, 'REVOKE')"><span class="danger">撤销授权</span></el-dropdown-item>
                  </el-dropdown-menu>
                  <el-dropdown-menu v-else>
                    <el-dropdown-item v-if="row.scope === 'GLOBAL'" @click="revokeGlobal(row)"><span class="danger">撤销系统角色</span></el-dropdown-item>
                    <el-dropdown-item v-else @click="manageBuiltIn(row)">维护内置授权</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" :page-sizes="[10,20,50]"
        layout="total, sizes, prev, pager, next" :pager-count="5" @current-change="reload" @size-change="search" />
    </template>
    <UserOrganizationDrawer v-if="!readOnly" ref="organizationDrawer" :roles="builtinRoles" @changed="changed" />
    <el-dialog :model-value="!!dialog" :title="dialog" :before-close="close" :show-close="!busy" destroy-on-close
      :width="dialog === '授权历史' ? 'min(950px,95vw)' : 'min(680px,95vw)'" append-to-body>
      <p class="subject">{{ subject(active) }}</p>
      <el-descriptions v-if="dialog === '授权详情'" :column="2" border>
        <el-descriptions-item label="姓名">{{ active.realName || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="账号状态">{{ +active.accountStatus ? '启用' : '停用' }}</el-descriptions-item>
        <el-descriptions-item label="角色编码">{{ active.roleCode }}</el-descriptions-item>
        <el-descriptions-item label="角色来源">{{ custom(active) ? '自定义，实际权限受工作空间与数据范围限制' : '系统内置' }}</el-descriptions-item>
        <el-descriptions-item label="所属组织" :span="2">{{ active.organizations || '无' }}</el-descriptions-item>
        <el-descriptions-item label="主要组织">{{ active.primaryName || '无' }}</el-descriptions-item>
        <el-descriptions-item label="授权状态">{{ statuses[active.status]?.[0] }}</el-descriptions-item>
        <template v-if="active.scope === 'ORGANIZATION'">
          <el-descriptions-item label="组织类型">{{ types[active.orgType] || '未记录' }}</el-descriptions-item>
          <el-descriptions-item label="是否主要组织">{{ +active.isPrimary ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="数据范围" :span="2">{{ rangeLabel(active) }}</el-descriptions-item>
        </template>
        <el-descriptions-item label="有效期" :span="2">{{ period(active) }}</el-descriptions-item>
        <el-descriptions-item label="授权时间">{{ minute(active.createdAt) }}</el-descriptions-item>
        <el-descriptions-item label="最近操作">{{ minute(active.updatedAt) }}</el-descriptions-item>
        <el-descriptions-item label="操作人">{{ active.actor || '未记录' }}</el-descriptions-item>
        <el-descriptions-item label="备注">{{ active.remark || '无' }}</el-descriptions-item>
      </el-descriptions>
      <AssignmentHistory v-if="dialog === '授权历史' && !readOnly" :user-id="active.userId" :scope="active.scope"
        :directory-id="active.directoryId" :organization-id="active.organizationId" :source="active.source"
        :base-id="active.baseId" :assignment-id="custom(active) ? active.id : undefined" />
      <GrantTerms v-if="dialog === '调整授权'" :form="form" :org-type="active.orgType" :max-data-scope="active.maxDataScope" />
      <template v-if="dialog === '调整授权'" #footer>
        <el-button :disabled="busy" @click="close">取消</el-button>
        <el-button type="primary" :loading="busy" @click="update(active, 'EDIT')">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.assignments { min-width: 0; }
.tools { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.tools .el-button { margin-left: 0; }
.tools .el-input { width: 170px; }
.el-alert { margin-bottom: 12px; }
.el-pagination { margin-top: 16px; flex-wrap: wrap; }
.el-dropdown { vertical-align: middle; margin-left: 12px; }
.danger { color: var(--el-color-danger); }
small { color: var(--el-text-color-secondary); }
.subject { color: #25456a; font-weight: 600; margin-top: 0; }
.el-descriptions { word-break: break-word; }
</style>
