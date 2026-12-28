<template>
  <el-drawer v-model="visible" :title="profile.username + ' · 系统角色分配'" size="min(1150px, 96vw)"
             :before-close="close" @closed="$emit('close')">
    <el-descriptions :column="2" border>
      <el-descriptions-item label="姓名">{{ profile.realName || '—' }}</el-descriptions-item>
      <el-descriptions-item label="主要组织">{{ profile.primaryName || '未指定' }}</el-descriptions-item>
      <el-descriptions-item label="账号状态">{{ +profile.accountStatus ? '启用' : '停用' }}</el-descriptions-item>
      <el-descriptions-item label="有效角色">{{ profile.effectiveCount }} 个</el-descriptions-item>
      <el-descriptions-item label="内置系统角色">{{ profile.builtinNames || '无' }}</el-descriptions-item>
      <el-descriptions-item label="自定义系统角色">{{ profile.customNames || '无' }}</el-descriptions-item>
    </el-descriptions>
    <el-alert title="自定义角色在对应工作空间按已接入的权限生效。调整、停用或撤销请进入授权记录。" :closable="false" />
    <el-tabs v-model="tab">
      <el-tab-pane label="新增分配" name="grant" />
      <el-tab-pane label="授权记录" name="assigned" />
      <el-tab-pane label="分配历史" name="history" />
    </el-tabs>
    <AssignmentTable v-if="tab === 'assigned'" :user-id="user.userId" scope="GLOBAL" @changed="changed" />
    <AssignmentHistory v-else-if="tab === 'history'" :user-id="user.userId" scope="GLOBAL" />
    <div v-else v-loading="loading || saving" class="candidates">
      <el-button v-if="failed" @click="load">角色加载失败，点击重试</el-button>
      <template v-else>
        <el-alert v-if="blocked" type="warning" :closable="false" :title="blocked" />
        <div class="tools">
          <el-radio-group :model-value="source" @change="switchSource">
            <el-radio-button value="CUSTOM">自定义系统角色</el-radio-button>
            <el-radio-button value="BUILT_IN">系统内置角色</el-radio-button>
          </el-radio-group>
          <el-input v-model.trim="keyword" clearable placeholder="搜索角色名称或编码" />
          <span>已选 {{ choices.length }} 个</span>
        </div>
        <el-table :data="filtered" row-key="id" max-height="340" empty-text="暂无符合条件的角色">
          <el-table-column label="角色名称 / 编码" min-width="200">
            <template #default="{row}">
              <el-checkbox :model-value="selection.includes(row.id)" :disabled="!!blocked || !!reason(row)"
                           @change="checked => toggle(row.id, checked)">{{ row.name }}</el-checkbox>
              <br><small>{{ row.code }}</small>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="105">
            <template #default="{row}">
              <el-tag :type="builtin ? 'info' : 'primary'">{{ builtin ? '系统内置' : '自定义' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="description" label="角色说明" min-width="150" show-overflow-tooltip />
          <el-table-column label="状态" width="115">
            <template #default="{row}">{{ reason(row) || '启用' }}</template>
          </el-table-column>
          <el-table-column label="已配权限" min-width="145">
            <template #default="{row}">
              {{ row.permissionCount }} 项
              <el-button link type="primary" @click="permissions.open(row)">查看权限</el-button>
            </template>
          </el-table-column>
        </el-table>
        <template v-if="!blocked">
          <el-alert v-if="emptyRoles.length" type="warning" :closable="false"
                    :title="names(emptyRoles) + ' 尚未配置功能权限，分配后不会增加业务权限。'" />
          <GrantTerms :form="terms" :builtin="builtin" />
        </template>
      </template>
    </div>
    <template #footer>
      <el-button :disabled="saving" @click="close">关闭</el-button>
      <el-button v-if="tab === 'grant'" type="primary" :loading="saving"
                 :disabled="loading || failed || !!blocked || !choices.length" @click="save">确认分配</el-button>
    </template>
  </el-drawer>
  <PermissionDrawer ref="permissions" />
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getUserRoles } from '@/api/user'
import { roleCatalog } from '@/api/role'
import { grantRoles, assignmentUsers } from '@/api/roleAssignment'
import { useUserStore } from '@/stores/user'
import PermissionDrawer from '../PermissionDrawer.vue'
import AssignmentTable from '../AssignmentTable.vue'
import AssignmentHistory from '../AssignmentHistory.vue'
import GrantTerms from '../GrantTerms.vue'
import { period } from '../assignmentView'

const props = defineProps({ user: { type: Object, required: true }, initialTab: String })
const emit = defineEmits(['close', 'changed'])
const store = useUserStore()
const visible = ref(true), tab = ref(props.initialTab), profile = ref(props.user)
const permissions = ref(), assigned = ref([]), catalog = ref([])
const loading = ref(false), saving = ref(false), failed = ref(false)
const source = ref('CUSTOM'), keyword = ref(''), selection = ref([]), terms = ref({})
const builtin = computed(() => source.value === 'BUILT_IN')
const blocked = computed(() => {
  if (!+profile.value.accountStatus) return '账号已停用，不能新增分配。'
  if (profile.value.userId === store.userInfo.userId) return '不能为当前登录账号分配角色。'
  if (assigned.value.some(r => r.roleCode === 'STUDENT')) return '学生身份随学籍维护，不能分配管理角色。'
  return ''
})
const candidates = computed(() => catalog.value.filter(r => r.source === source.value))
const filtered = computed(() => candidates.value.filter(r =>
  (r.name + r.code).toLowerCase().includes(keyword.value.toLowerCase())))
const choices = computed(() => candidates.value.filter(r => selection.value.includes(r.id)))
const emptyRoles = computed(() => choices.value.filter(r => !builtin.value && !+r.permissionCount))
const dirty = computed(() => selection.value.length || terms.value.startsAt || terms.value.endsAt || terms.value.remark?.trim())
const names = list => list.map(r => r.name).join('、')
function reason(role) {
  if (!+role.enabled) return '已停用'
  if (builtin.value && assigned.value.some(r => r.id === role.base_id)) return '已分配'
  if (builtin.value && role.code === 'STUDENT') return '学籍维护'
  return ''
}
function toggle(id, checked) {
  selection.value = checked ? [...selection.value, id] : selection.value.filter(item => item !== id)
}
function reset() {
  selection.value = []
  keyword.value = ''
  terms.value = {}
}
const ask = message => ElMessageBox.confirm(message, '确认操作', {
  type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消'
}).then(() => true, () => false)
const canDiscard = async () => !saving.value && (!dirty.value || await ask('确认放弃未保存的分配内容？'))
onBeforeRouteLeave(canDiscard)
async function close() {
  if (await canDiscard()) visible.value = false
}
async function switchSource(value) {
  if (!(await canDiscard())) return
  reset()
  source.value = value
}
let seq = 0
async function load() {
  const request = ++seq
  loading.value = true
  failed.value = false
  try {
    const [roles, existing, users] = await Promise.all([
      roleCatalog(false), getUserRoles(props.user.userId),
      assignmentUsers({ userId: props.user.userId, page: 1, size: 1 })
    ])
    if (request !== seq) return
    const current = users.rows.find(row => row.userId === props.user.userId)
    if (!current) {
      failed.value = true
      return
    }
    profile.value = current
    catalog.value = roles
    assigned.value = existing
  } catch {
    if (request === seq) failed.value = true
  } finally {
    if (request === seq) loading.value = false
  }
}
onMounted(load)
function changed() {
  emit('changed')
  load()
}
async function save() {
  if (saving.value || failed.value || blocked.value || !choices.value.length || loading.value) return
  const { startsAt, endsAt, remark } = terms.value
  if (endsAt && startsAt && endsAt <= startsAt) return ElMessage.warning('授权结束时间必须晚于开始时间')
  if (endsAt && Date.parse(endsAt + '+08:00') <= Date.now()) return ElMessage.warning('授权结束时间必须晚于当前时间')
  const data = {
    scope: 'GLOBAL', userIds: [props.user.userId], directoryIds: choices.value.map(r => r.id),
    startsAt, endsAt, remark: remark?.trim()
  }
  const impact = builtin.value ? '内置角色立即生效，原登录会话将失效。' : '自定义角色在对应工作空间按已接入的权限生效。'
  const message = '为 ' + profile.value.username + ' 新增 ' + names(choices.value) + '，有效期为' +
    period(data) + '，不移除原有角色。' + impact +
    (emptyRoles.value.length ? names(emptyRoles.value) + ' 尚未配置功能权限。' : '')
  saving.value = true
  try {
    if (!(await ask(message))) return
    await grantRoles(data)
    ElMessage.success('系统角色已分配')
    reset()
    tab.value = 'assigned'
    changed()
  } catch {
    // 请求拦截器显示业务原因；保留表单便于修正。
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.el-alert { margin: 14px 0; }
.tools { display: flex; align-items: center; gap: 16px; flex-wrap: wrap; margin: 0 0 12px; }
.tools .el-input { width: 220px; }
.candidates { min-height: 200px; }
.el-table { margin-bottom: 18px; }
small, .tools span { color: var(--el-text-color-secondary); }
.el-checkbox { white-space: normal; height: auto; }
</style>
