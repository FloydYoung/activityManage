<script setup>
import { computed, ref } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getOrganizationTree } from '@/api/organization'
import { assignmentUsers, grantRoles } from '@/api/roleAssignment'
import { minute, ranges } from './assignmentView'
import PermissionDrawer from './PermissionDrawer.vue'
import GrantTerms from './GrantTerms.vue'
import AssignmentTable from './AssignmentTable.vue'

const emit = defineEmits(['saved'])
const visible = ref(false)
const busy = ref(false)
const role = ref({})
const orgRole = computed(() => role.value.scope === 'ORGANIZATION')
const builtin = computed(() => role.value.source === 'BUILT_IN')
const organizations = ref([])
const organizationId = ref()
const organization = computed(() => organizations.value.find(item => item.id === organizationId.value))
const page = ref(1)
const total = ref(0)
const rows = ref([])
const loading = ref(false)
const error = ref('')
const table = ref()
const keyword = ref('')
const selected = ref([])
const permissions = ref()
const tab = ref('users')
const terms = ref({})
const dirty = computed(() => selected.value.length || terms.value.remark?.trim() ||
  terms.value.startsAt || terms.value.endsAt || terms.value.dataScope !== 'SELF')
let sequence = 0

async function canClose() {
  if (!visible.value) return true
  if (busy.value) return false
  return !dirty.value || await ElMessageBox.confirm('放弃本次未保存的用户选择和授权设置？', '取消分配',
    { type: 'warning' }).then(() => true, () => false)
}
onBeforeRouteLeave(canClose)
onBeforeRouteUpdate(canClose)
async function close() {
  if (await canClose()) {
    sequence++
    visible.value = false
  }
}

async function open(r, orgId) {
  role.value = r
  organizations.value = []
  organizationId.value = undefined
  tab.value = 'users'
  keyword.value = ''
  terms.value = { dataScope: 'SELF', startsAt: null, endsAt: null, remark: '' }
  rows.value = []
  selected.value = []
  visible.value = true
  await init(orgId)
}
defineExpose({ open })

async function init(orgId) {
  const ticket = ++sequence
  error.value = ''
  loading.value = true
  try {
    const tree = await getOrganizationTree()
    if (ticket !== sequence) return
    const flatten = items => items.flatMap(item => [item, ...flatten(item.children || [])])
    const types = role.value.types?.split(',') || []
    organizations.value = flatten(tree).filter(item => item.status === 1 && (!orgRole.value || types.includes(item.orgType)))
    if (organizations.value.some(item => item.id === orgId)) organizationId.value = orgId
    await search()
  } catch (e) {
    if (ticket === sequence) {
      error.value = e.message || '加载组织失败'
      loading.value = false
    }
  }
}

async function search(number = 1) {
  const ticket = ++sequence
  error.value = ''
  page.value = number
  rows.value = []
  if (orgRole.value && !organization.value) {
    total.value = 0
    loading.value = false
    return
  }
  loading.value = true
  try {
    const result = await assignmentUsers({
      organizationId: organizationId.value, keyword: keyword.value.trim(), eligible: true,
      accountStatus: 1, page: number, size: 10
    })
    if (ticket !== sequence) return
    rows.value = result.rows
    total.value = result.total
  } catch (e) {
    if (ticket === sequence) error.value = e.message || '查询用户失败'
  } finally {
    if (ticket === sequence) loading.value = false
  }
}

async function changeOrganization(next) {
  if (orgRole.value && selected.value.length && !await ElMessageBox.confirm(
    '切换授权组织会清空已选用户和数据范围，继续吗？', '切换授权组织', { type: 'warning' }
  ).then(() => true, () => false)) return
  if (orgRole.value) {
    table.value?.clearSelection()
    selected.value = []
    terms.value.dataScope = 'SELF'
  }
  organizationId.value = next
  await search()
}

async function save() {
  if (busy.value || loading.value) return
  const count = selected.value.length
  if (count < 1 || count > 100) return ElMessage.warning('每次请选择 1 至 100 名用户')
  if (orgRole.value && !organization.value) return ElMessage.warning('请先选择授权组织')
  const { startsAt, endsAt, remark, dataScope } = terms.value
  if (endsAt && (Date.parse(endsAt + '+08:00') <= Date.now() || startsAt && endsAt <= startsAt)) {
    return ElMessage.warning('结束时间应晚于当前时间及开始时间')
  }
  const payload = {
    scope: role.value.scope, directoryIds: [role.value.id], userIds: selected.value.map(user => user.userId),
    remark: remark.trim(),
    ...(orgRole.value && { organizationId: organization.value.id }),
    ...(orgRole.value && !builtin.value && { dataScope }),
    ...(!builtin.value && { startsAt }),
    ...((orgRole.value || !builtin.value) && { endsAt })
  }
  const names = selected.value.slice(0, 5).map(user => user.username).join('、')
  const users = names + (count > 5 ? '等' : '') + '（共 ' + count + ' 人）'
  const hint = builtin.value ? '内置授权将按原有权限规则生效。'
    : (role.value.permissionCount ? '' : '该角色未配置功能权限。') + '本次建立授权关系，实际权限受工作空间与数据范围限制。'
  const period = minute(startsAt, '即刻') + ' 至 ' + minute(endsAt, '永久')
  const range = payload.dataScope ? '数据范围为' + ranges[dataScope] + '。' : ''
  busy.value = true
  try {
    const scope = orgRole.value ? organization.value.orgName : '系统'
    await ElMessageBox.confirm(
      '为 ' + users + ' 分配「' + scope + ' · ' + role.value.name + '」？有效期 ' + period + '。' + range + hint +
      ' 任一用户不符合授权条件，本批均不保存。', '确认分配', { type: 'warning' }
    )
    await grantRoles(payload)
    visible.value = false
    ElMessage.success('角色分配成功')
    emit('saved')
  } catch (e) {
    if (e !== 'cancel' && e !== 'close' && !e.message) ElMessage.error('保存失败，请重试')
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <PermissionDrawer ref="permissions" />
  <el-drawer v-model="visible" :title="'分配用户 · ' + role.name" size="min(960px,96vw)" append-to-body
             :before-close="close" destroy-on-close>
    <div class="line">
      <el-tag :type="builtin ? 'primary' : 'success'">{{ builtin ? '系统内置' : '自定义角色' }}</el-tag>
      <strong>{{ role.code }}</strong>
      <el-button link type="primary" @click="permissions.open(role)">查看权限</el-button>
    </div>
    <el-alert v-if="!builtin" :closable="false" :type="role.permissionCount ? 'info' : 'warning'"
              :title="(role.permissionCount ? '已配置 ' + role.permissionCount + ' 项权限' : '未配置功能权限') + '。授权关系保存后，已接入权限在对应工作空间生效。'" />
    <el-tabs v-model="tab">
      <el-tab-pane label="选择用户" name="users">
        <div class="line">
          <el-select :model-value="organizationId" filterable :clearable="!orgRole" :disabled="busy"
                     :placeholder="orgRole ? '请先选择授权组织' : '按所属组织筛选'" @change="changeOrganization">
            <el-option v-for="item in organizations" :key="item.id" :label="item.orgName" :value="item.id" />
          </el-select>
          <el-input v-model="keyword" placeholder="姓名或账号" clearable @clear="search()" @keyup.enter="search()" />
          <el-button :disabled="busy || loading" @click="search()">查询</el-button>
          <el-button link :disabled="!selected.length || busy" @click="table?.clearSelection()">清空已选</el-button>
        </div>
        <el-alert v-if="error" type="error" :closable="false" :title="error">
          <el-button link @click="organizations.length ? search(page) : init()">重试</el-button>
        </el-alert>
        <el-table ref="table" v-loading="loading" row-key="userId" :data="rows" max-height="315"
                  :empty-text="orgRole && !organization ? '请选择适用的授权组织' : '暂无符合条件的用户'"
                  @selection-change="value => selected = value">
          <el-table-column type="selection" reserve-selection width="46" />
          <el-table-column label="姓名" prop="realName" min-width="100" show-overflow-tooltip />
          <el-table-column label="登录账号" prop="username" min-width="155" show-overflow-tooltip />
          <el-table-column label="主要组织" prop="primaryName" min-width="140" show-overflow-tooltip />
          <el-table-column label="所属组织" prop="organizations" min-width="170" show-overflow-tooltip />
        </el-table>
        <el-pagination layout="total, prev, pager, next" :total="total" :current-page="page" @current-change="search" />
        <GrantTerms :form="terms" :org-type="orgRole ? organization?.orgType : undefined"
                    :max-data-scope="role.maxDataScope" :builtin="builtin" />
      </el-tab-pane>
      <el-tab-pane label="查看已有授权" name="existing" lazy>
        <AssignmentTable v-if="tab === 'existing'" :scope="role.scope" :directory-id="role.id"
                         :source="role.source" :organization-id="orgRole ? organizationId : undefined" @changed="emit('saved')" />
      </el-tab-pane>
    </el-tabs>
    <template #footer>
      <span class="selected">已选 {{ selected.length }} 人</span>
      <el-button :disabled="busy" @click="close">取消</el-button>
      <el-button v-if="tab === 'users'" type="primary" :loading="busy"
                 :disabled="!selected.length || loading || !!error" @click="save">确认分配</el-button>
    </template>
  </el-drawer>
</template>

<style scoped>
.line { display: flex; gap: 12px; flex-wrap: wrap; align-items: center; margin-bottom: 14px }
.line .el-input, .line .el-select { width: 220px }
.selected { color: #48657f; margin-right: 20px }
.el-pagination { margin: 12px 0 18px }
</style>
