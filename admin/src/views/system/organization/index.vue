<template>
  <div>
    <PageHeader title="组织架构" description="维护学校、二级学院、系和校级职能部门。停用组织前，请先停用下级组织。">
      <template #actions>
        <el-button :icon="Refresh" :loading="loading" @click="refresh(current?.id)">刷新</el-button>
      </template>
    </PageHeader>

    <Initialization v-if="!failed && roots.length" :key="revision" />
    <div v-loading="loading">
      <el-card v-if="failed">
        <el-result icon="warning" title="组织信息加载失败">
          <template #extra><el-button @click="refresh()">重新加载</el-button></template>
        </el-result>
      </el-card>
      <el-card v-else-if="!roots.length">
        <el-empty v-if="!loading" description="尚未创建学校。创建后，可在学校下添加二级学院和校级职能部门。">
          <el-button type="primary" :icon="Plus" @click="openForm(null)">创建学校</el-button>
        </el-empty>
      </el-card>
      <div v-else class="workspace">
        <el-card shadow="never">
          <template #header><strong>组织树</strong></template>
          <el-tree ref="tree" :data="roots" node-key="id" :props="{ label: 'orgName' }"
                   default-expand-all highlight-current :expand-on-click-node="false"
                   @node-click="selectNode">
            <template #default="{ data }">
              <div class="node">
                <span class="name" :title="data.orgName + ' · ' + data.orgCode">{{ data.orgName }}</span>
                <el-tag size="small" type="info">{{ types[data.orgType] }}</el-tag>
                <span :class="data.status ? 'enabled' : 'disabled'">{{ data.status ? '启用' : '停用' }}</span>
              </div>
            </template>
          </el-tree>
        </el-card>
        <el-card v-if="current" shadow="never">
          <template #header>
            <div class="heading">
              <strong>{{ current.orgName }}</strong>
              <el-tag :type="current.status ? 'success' : 'info'">{{ current.status ? '已启用' : '已停用' }}</el-tag>
            </div>
          </template>
          <el-descriptions :column="1" border :label-width="106">
            <el-descriptions-item label="组织编码">{{ current.orgCode }}</el-descriptions-item>
            <el-descriptions-item label="组织类型">{{ types[current.orgType] }}</el-descriptions-item>
            <el-descriptions-item label="上级组织">{{ current.parentName || '无（学校根节点）' }}</el-descriptions-item>
            <el-descriptions-item label="同级排序">{{ current.sortOrder }}</el-descriptions-item>
            <el-descriptions-item label="备注">{{ current.remark || '—' }}</el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ time(current.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="更新时间">{{ time(current.updateTime) }}</el-descriptions-item>
          </el-descriptions>
          <div class="actions">
            <el-button v-if="children[current.orgType]" type="primary" :icon="Plus"
                       :disabled="!current.status" @click="openForm(current)">新增下级组织</el-button>
            <el-button @click="openForm(current, true)">编辑</el-button>
            <el-button :type="current.status ? 'warning' : 'success'" plain @click="confirmAction(false)">
              {{ current.status ? '停用' : '启用' }}
            </el-button>
            <el-button type="danger" plain @click="confirmAction(true)">删除</el-button>
          </div>
        </el-card>
      </div>
    </div>

    <el-dialog v-model="visible" :title="editId ? '编辑组织' : form.parentId ? '新增下级组织' : '创建学校'"
               width="min(520px, 94vw)" destroy-on-close :close-on-click-modal="false">
      <el-form label-width="94px" @submit.prevent>
        <el-form-item label="组织类型" required>
          <el-select v-model="form.orgType" :disabled="options.length === 1">
            <el-option v-for="key in options" :key="key" :label="types[key]" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.orgType !== 'SCHOOL'" label="上级组织" required>
          <el-select v-model="form.parentId" filterable :disabled="!editId">
            <el-option v-for="p in parents" :key="p.id" :label="p.orgName + ' · ' + p.orgCode"
                       :value="p.id" :disabled="!p.status" />
          </el-select>
        </el-form-item>
        <el-form-item label="组织名称" required>
          <el-input v-model.trim="form.orgName" maxlength="100" placeholder="请输入组织全称" />
        </el-form-item>
        <el-form-item label="组织编码" required>
          <el-input v-model.trim="form.orgCode" maxlength="64" placeholder="全校唯一" />
        </el-form-item>
        <el-form-item label="同级排序">
          <el-input-number v-model="form.sortOrder" :precision="0" :min="-2147483648" :max="2147483647" />
          <span class="hint">数值小的排在前面</span>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="visible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import Initialization from './Initialization.vue'
import { computed, nextTick, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  getOrganizationTree, getOrganization, addOrganization, updateOrganization,
  setOrganizationStatus, deleteOrganization
} from '@/api/organization'

const types = { SCHOOL: '学校', COLLEGE: '二级学院', DEPARTMENT: '系', FUNCTIONAL_DEPARTMENT: '校级职能部门' }
const children = { SCHOOL: ['COLLEGE', 'FUNCTIONAL_DEPARTMENT'], COLLEGE: ['DEPARTMENT'] }
const revision = ref(0)
const roots = ref([])
const current = ref(null)
const tree = ref()
const loading = ref(false)
const failed = ref(false)
const visible = ref(false)
const saving = ref(false)
const editId = ref(null)
const form = ref({})
const options = ref([])
const parents = computed(() => form.value.orgType === 'DEPARTMENT'
  ? roots.value.flatMap(n => n.children).filter(n => n.orgType === 'COLLEGE')
  : roots.value)
const time = value => value?.replace('T', ' ') || '—'

async function refresh(id) {
  loading.value = true
  failed.value = false
  try {
    roots.value = await getOrganizationTree()
    revision.value++
    current.value = roots.value.length ? await getOrganization(id ?? roots.value[0].id) : null
    await nextTick()
    tree.value?.setCurrentKey(current.value?.id)
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}

function selectNode(node) {
  current.value = node
}

function openForm(node, editing = false) {
  editId.value = editing ? node.id : null
  options.value = editing ? [node.orgType] : node ? children[node.orgType] : ['SCHOOL']
  form.value = editing ? {
    parentId: node.parentId, orgType: node.orgType, orgName: node.orgName,
    orgCode: node.orgCode, sortOrder: node.sortOrder, remark: node.remark
  } : {
    parentId: node?.id ?? null, orgType: options.value[0], orgName: '', orgCode: '', sortOrder: 0, remark: ''
  }
  visible.value = true
}

async function save() {
  if (!form.value.orgName || !form.value.orgCode) return ElMessage.warning('请填写组织名称和编码')
  saving.value = true
  try {
    let id = editId.value
    if (id) await updateOrganization(id, form.value)
    else id = await addOrganization(form.value)
    visible.value = false
    ElMessage.success('组织已保存')
    await refresh(id)
  } catch {
    // 请求拦截器统一展示错误，保留输入内容。
  } finally {
    saving.value = false
  }
}

async function confirmAction(remove) {
  const node = current.value
  const action = remove ? '删除' : node.status ? '停用' : '启用'
  const message = '确认' + action + '「' + node.orgName + '」？' + (remove ? '删除后无法恢复。' : '')
  const ok = await ElMessageBox.confirm(message, action + '组织', {
    type: 'warning', confirmButtonText: '确认' + action, cancelButtonText: '取消'
  }).then(() => true, () => false)
  if (!ok) return
  loading.value = true
  try {
    if (remove) await deleteOrganization(node.id)
    else await setOrganizationStatus(node.id, node.status ? 0 : 1)
    ElMessage.success('组织已' + action)
    await refresh(remove ? node.parentId : node.id)
  } catch {
    // 请求拦截器统一展示错误。
  } finally {
    loading.value = false
  }
}

onMounted(() => refresh())
</script>

<style scoped>
.workspace { display: grid; grid-template-columns: minmax(350px, 2fr) minmax(0, 3fr); gap: 18px; }
.heading, .node, .actions { display: flex; align-items: center; gap: 10px; }
.heading strong, :deep(.el-descriptions__content) { overflow-wrap: anywhere; }
.node { flex: 1; min-width: 0; padding-right: 10px; }
.name { flex: 1; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.enabled, .disabled, .hint { font-size: 12px; color: var(--el-text-color-secondary); }
.enabled { color: #167561; }
.hint { margin-left: 10px; }
.actions { margin-top: 22px; flex-wrap: wrap; }
.actions .el-button { margin-left: 0; }
:deep(.el-tree-node__content) { height: 42px; border-radius: 6px; }
:deep(.el-tree-node.is-current > .el-tree-node__content) { background: #eaf2fd; color: #225ea5; }
@media (max-width: 1050px) { .workspace { grid-template-columns: minmax(0, 1fr); } }
</style>
