<template>
  <el-drawer v-model="visible" title="组织归属与内置组织角色" size="min(780px, 96vw)" destroy-on-close append-to-body
             :close-on-click-modal="!busy" :close-on-press-escape="!busy" :show-close="!busy">
    <div v-loading="busy" class="content">
      <div class="heading">
        <div>
          <strong>{{ user.realName }}</strong>
          <span class="muted">{{ user.username }} · {{ user.status ? '账号启用' : '账号停用' }}</span>
        </div>
        <el-button :icon="Refresh" @click="refresh">刷新</el-button>
      </div>
      <div class="global">全局角色
        <el-tag v-for="r in user.roles" :key="r.id" type="info">{{ r.roleCode==='ADMIN'?'平台系统管理员':r.roleName }}</el-tag>
        <span v-if="!user.roles?.length">无</span>
      </div>
      <el-alert v-if="failed" type="error" title="数据加载失败，请刷新后重试" :closable="false" />
      <template v-else-if="data">
        <template v-if="data.student">
          <el-alert type="info" title="学生组织随学籍自动更新，请在学生综合管理中维护学籍。" :closable="false" />
          <el-descriptions v-if="data.academic" :column="1" border>
            <el-descriptions-item label="学号">{{ data.academic.studentNo }}</el-descriptions-item>
            <el-descriptions-item label="所属学院">{{ data.academic.collegeName || '专业暂未分配组织' }}</el-descriptions-item>
            <el-descriptions-item label="所属系">{{ data.academic.departmentName || (data.academic.collegeId ? '学院直属' : '—') }}</el-descriptions-item>
            <el-descriptions-item label="专业">{{ data.academic.majorName }}</el-descriptions-item>
          </el-descriptions>
          <el-empty v-else description="该学生账号缺少学籍档案，无法推导所属组织" />
        </template>
        <template v-else>
          <el-alert type="info" :closable="false" title="在此维护内置组织角色。负责人组织范围须配合全局负责人角色使用。自定义组织角色请通过“新增组织授权”分配。" />
          <div class="heading">
            <div>主要组织 <strong>{{ primary ? label(primary) : '暂无' }}</strong></div>
            <el-button type="primary" :icon="Plus" :disabled="!hasChoice" @click="editMember()">添加组织</el-button>
          </div>
          <el-empty v-if="!data.memberships.length" :image-size="86"
                    :description="hasChoice ? '尚未添加组织，首个有效归属将自动设为主要组织' : '暂无启用的组织，请先在组织架构中创建或启用组织'" />
          <el-card v-for="m in data.memberships" :key="m.organizationId" shadow="never">
            <div class="heading">
              <strong>{{ label(m) }}</strong>
              <div class="tags">
                <el-tag v-if="m.isPrimary">主要组织</el-tag>
                <el-tag :type="m.status ? 'success' : 'info'">{{ m.status ? '归属启用' : '归属停用' }}</el-tag>
                <el-tag v-if="!m.organizationStatus" type="warning">组织停用</el-tag>
              </div>
            </div>
            <div class="actions">
              <el-button v-if="!m.isPrimary && m.status" link type="primary" @click="makePrimary(m)">设为主要</el-button>
              <el-button link type="primary" :disabled="!hasChoice || !!rolesOf(m).length" @click="editMember(m)">变更组织</el-button>
              <el-button link :type="m.status ? 'warning' : 'success'" :disabled="!m.organizationStatus && !m.status"
                         @click="toggleMember(m)">{{ m.status ? '停用归属' : '恢复归属' }}</el-button>
              <el-button link type="danger" @click="remove(m)">移除归属</el-button>
              <el-button size="small" type="primary" plain :disabled="!m.status || !m.organizationStatus || !availableRoles(m).length"
                         @click="editRole(m)">添加角色</el-button>
            </div>
            <el-table :data="rolesOf(m)" empty-text="暂未授权" size="small">
              <el-table-column label="组织角色" min-width="130"><template #default="{row}">{{orgLabel(row)}}</template></el-table-column>
              <el-table-column label="有效至" min-width="155"><template #default="{row}">{{ minute(row.expiresAt, '长期') }}</template></el-table-column>
              <el-table-column label="授权状态" width="92">
                <template #default="{ row }">
                  <el-tag size="small" :type="row.validity==='有效' ? 'success' : 'info'">{{ row.validity }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="185">
                <template #default="{ row }">
                  <el-button link type="primary" :disabled="!m.status || !m.organizationStatus" @click="editRole(m, row)">修改</el-button>
                  <el-button link :type="row.status ? 'warning' : 'success'" :disabled="!m.status" @click="toggleGrant(row)">
                    {{ row.status ? '停用' : '恢复' }}
                  </el-button>
                  <el-button link type="danger" @click="revoke(row)">撤销</el-button>
                </template>
              </el-table-column>
            </el-table>
            <small v-if="rolesOf(m).length" class="muted">变更组织前请撤销全部授权。停用归属前请停用或撤销有效授权。</small>
          </el-card>
        </template>
      </template>
    </div>
    <el-dialog v-model="editing" :title="title" width="min(440px, 92vw)" append-to-body destroy-on-close :before-close="cancelEdit"
               :close-on-click-modal="false">
      <p v-if="member">{{ label(member) }}</p>
      <el-tree-select v-if="mode === 'member'" v-model="choice" :data="options" node-key="id" check-strictly
                      default-expand-all filterable style="width:100%" placeholder="选择启用的组织" />
      <el-select v-else v-model="choice" placeholder="选择组织角色" style="width:100%">
        <el-option v-for="r in availableRoles(member,grant)" :key="r.id" :value="r.id" :label="orgLabel(r) + ' · ' + r.roleCode" />
      </el-select>
      <el-form-item v-if="mode==='role'" label="授权有效至" style="margin-top:18px">
        <el-date-picker v-model="expiry" type="datetime" value-format="YYYY-MM-DD HH:mm" format="YYYY-MM-DD HH:mm" clearable placeholder="留空表示长期有效"/>
      </el-form-item>
      <template #footer>
        <el-button :disabled="busy" @click="cancelEdit">取消</el-button>
        <el-button type="primary" :loading="busy" :disabled="!choice" @click="save">确定</el-button>
      </template>
    </el-dialog>
  </el-drawer>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import { getOrganizationTree } from '@/api/organization'
import * as api from '@/api/userOrganization'
import { minute } from '../assignmentView'

const props = defineProps({ roles: { type: Array, required: true } })
const visible = ref(false)
const busy = ref(false)
const failed = ref(false)
const user = ref({})
const data = ref(null)
const tree = ref([])
const editing = ref(false)
const mode = ref('member')
const member = ref(null)
const grant = ref(null)
const choice = ref(null)
const label = m => m.orgName + ' · ' + m.orgCode
const primary = computed(() => data.value?.memberships.find(m => m.isPrimary))
const orgLabel=r=>r.roleCode==='ADMIN'?'组织管理员':r.roleCode==='ACTIVITY_OWNER'?'负责人组织范围':r.roleName
const rolesOf = m => data.value.grants.filter(g => g.organizationId === m.organizationId)
const expiry=ref(null)
const emit=defineEmits(['changed'])
const availableRoles = (m,current=null) => props.roles.filter(r => ['ADMIN', 'ACTIVITY_OWNER', 'FINANCE_APPROVER', 'FINANCE_MANAGER'].includes(r.roleCode)
  && !rolesOf(m).some(g => g.roleId === r.id && g.id !== current?.id))
const title = computed(() => mode.value === 'member'
  ? (member.value ? '变更组织' : '添加组织') : (grant.value ? '修改组织角色' : '添加组织角色'))

function choices(nodes) {
  return nodes.map(n => ({
    id: n.id, label: label(n), children: choices(n.children || []),
    disabled: !n.status || data.value.memberships.some(m => m.organizationId === n.id)
  }))
}
const options = computed(() => choices(tree.value))
const canSelect = nodes => nodes.some(n => !n.disabled || canSelect(n.children))
const hasChoice = computed(() => canSelect(options.value))

async function refresh() {
  busy.value = true
  failed.value = false
  try {
    data.value = await api.getMemberships(user.value.id)
    tree.value = data.value.student ? [] : await getOrganizationTree()
  } catch {
    failed.value = true
  } finally {
    busy.value = false
  }
}

function open(row) {
  user.value = row
  data.value = null
  tree.value = []
  editing.value = false
  visible.value = true
  refresh()
}
defineExpose({ open })

function editMember(m = null) {
  mode.value = 'member'
  member.value = m
  choice.value = null
  editing.value = true
}

function editRole(m, row = null) {
  mode.value = 'role'
  member.value = m
  grant.value = row
  choice.value = row?.roleId || null
  expiry.value = minute(row?.expiresAt, null)
  editing.value = true
}

async function cancelEdit() {
  if (busy.value) return
  const dirty = mode.value === 'member' ? !!choice.value
    : choice.value !== (grant.value?.roleId || null) || expiry.value !== minute(grant.value?.expiresAt, null)
  if (dirty && !await ElMessageBox.confirm('放弃未保存的组织授权修改？', '取消编辑',
    { type: 'warning' }).then(() => true, () => false)) return
  editing.value = false
}

async function run(action, confirmation) {
  if (busy.value) return
  busy.value = true
  try {
    if (confirmation) {
      await ElMessageBox.confirm(confirmation, '确认操作', { type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消' })
    }
    await action(user.value.id)
    emit('changed')
    editing.value = false
    ElMessage.success('已更新组织授权信息')
    await refresh()
  } catch {
    // 复用请求拦截器提示业务错误。
  } finally {
    busy.value = false
  }
}

function save() {
  const org = member.value?.organizationId
  const value = choice.value
  if (mode.value === 'member') {
    return run(id => org ? api.moveMembership(id, org, value) : api.addMembership(id, value))
  }
  const sameExpiry = (expiry.value || null) === minute(grant.value?.expiresAt, null)
  if (grant.value?.roleId === value && sameExpiry) return ElMessage.info('授权未发生变化')
  const expiresAt = (sameExpiry ? grant.value?.expiresAt : expiry.value) || null
  return run(id => grant.value ? api.changeRole(id, org, grant.value.id, value, expiresAt) : api.grantRole(id, org, value, expiresAt),
    '确认将「'+label(member.value)+'」下的组织角色设置为 '+props.roles.find(r=>r.id===value)?.roleCode+'，有效至 '+(expiry.value||'长期')+'？全局角色不变。')
}

const makePrimary = m => run(id => api.setPrimary(id, m.organizationId), '确认将「' + label(m) + '」设为主要组织？')
const toggleMember = m => run(id => api.setMembershipStatus(id, m.organizationId, 1 - m.status),
  '确认' + (m.status ? '停用' : '恢复') + '「' + label(m) + '」的归属？')
const remove = m => run(id => api.removeMembership(id, m.organizationId),
  '确认移除「' + label(m) + '」的归属？该组织下已停用的授权将一并撤销。')
const toggleGrant = g => run(id => api.setGrantStatus(id, g.organizationId, g.id, 1 - g.status),
  '确认' + (g.status ? '停用' : '恢复') + '「' + g.orgName + '」的' + orgLabel(g) + '授权？')
const revoke = g => run(id => api.revokeRole(id, g.organizationId, g.id),
  '确认撤销「' + g.orgName + '」的' + orgLabel(g) + '授权？')
</script>

<style scoped>
.content { display: grid; gap: 16px; grid-template-columns: minmax(0, 1fr); min-height: 110px; }
.heading, .actions, .global, .tags { display: flex; flex-wrap: wrap; align-items: center; gap: 10px; }
.heading { justify-content: space-between; }
.heading strong { overflow-wrap: anywhere; color: #244365; }
.heading .muted { margin-left: 10px; }
.muted { color: var(--el-text-color-secondary); }
small { display: block; margin-top: 12px; }
.actions { margin: 14px 0; }
.actions .el-button { margin: 0; }
</style>
