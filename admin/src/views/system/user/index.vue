<template>
  <div>
    <PageHeader title="用户账号" description="维护登录账号和账号状态，点击姓名可查看角色与授权记录。">
      <template #actions>
        <el-button type="primary" :icon="Plus" @click="openCreate">新增用户</el-button>
      </template>
    </PageHeader>

    <div class="page-stack">
    <!-- 筛选栏 -->
    <el-card class="filter-card">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="用户名">
          <el-input v-model="query.username" placeholder="用户名" clearable style="width:150px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="姓名">
          <el-input v-model="query.realName" placeholder="姓名" clearable style="width:150px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width:110px">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item label="全局角色">
          <el-select v-model="query.roleId" placeholder="全部" clearable style="width:150px">
            <el-option v-for="r in roles" :key="r.id" :label="r.roleName" :value="r.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 表格 -->
    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="id" label="ID" width="70" align="center" />
        <el-table-column prop="username" label="用户名" min-width="110" />
        <el-table-column label="姓名" min-width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="detailUser = row">{{ row.realName || '查看详情' }}</el-button>
          </template>
        </el-table-column>
        <el-table-column label="内置系统角色" min-width="190">
          <template #default="{ row }">
            <template v-if="row.roles && row.roles.length">
              <el-tag v-for="r in row.roles" :key="r.id" size="small" style="margin-right:4px">{{ r.roleCode==='ADMIN'?'平台系统管理员':r.roleName }}</el-tag>
            </template>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="手机" min-width="120">
          <template #default="{ row }">{{ row.phone || '—' }}</template>
        </el-table-column>
        <el-table-column label="邮箱" min-width="150">
          <template #default="{ row }">{{ row.email || '—' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="270" align="center" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>


            <el-button size="small" @click="openResetPwd(row)">重置密码</el-button>
            <el-button size="small" plain :type="row.status === 1 ? 'warning' : 'success'" @click="handleToggleStatus(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button size="small" type="danger" plain @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="loadData"
          @current-change="loadData"
        />
      </div>
    </el-card>
    </div>

    <UserAccessDetail v-if="detailUser" :user="detailUser" @close="detailUser = null" />

    <!-- 新增用户 -->
    <el-dialog v-model="createVisible" title="新增用户" width="520px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="90px">
        <el-form-item label="登录账号" prop="username">
          <el-input v-model="createForm.username" placeholder="登录账号" maxlength="50" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="createForm.password" type="password" show-password placeholder="6-64位" maxlength="64" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="createForm.realName" placeholder="姓名" maxlength="50" />
        </el-form-item>
        <el-form-item label="手机">
          <el-input v-model="createForm.phone" placeholder="手机号" maxlength="20" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="createForm.email" placeholder="邮箱" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">确定</el-button>
      </template>
    </el-dialog>

    <!-- 编辑用户 -->
    <el-dialog v-model="editVisible" title="编辑用户" width="480px" destroy-on-close>
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="90px">
        <el-form-item label="登录账号">
          <el-input :model-value="editForm.username" disabled />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="editForm.realName" placeholder="姓名" maxlength="50" />
        </el-form-item>
        <el-form-item label="手机">
          <el-input v-model="editForm.phone" placeholder="手机号" maxlength="20" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="editForm.email" placeholder="邮箱" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitEdit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="resetVisible" title="重置密码" width="440px" destroy-on-close>
      <el-form ref="resetFormRef" :model="resetForm" :rules="resetRules" label-width="90px">
        <el-form-item label="用户名">
          <span>{{ resetForm.username }}</span>
        </el-form-item>
        <el-form-item label="新密码" prop="password">
          <el-input v-model="resetForm.password" type="password" show-password placeholder="留空则重置为默认密码 123456" maxlength="64" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitReset">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import UserAccessDetail from './UserAccessDetail.vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { pageUser, addUser, updateUser, updateUserStatus, resetUserPassword, deleteUser } from '@/api/user'
import { listRoles } from '@/api/role'

const detailUser = ref(null)
const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const roles = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, username: '', realName: '', status: null, roleId: null })

async function loadData() {
  loading.value = true
  try {
    const data = await pageUser(query)
    rows.value = data.rows
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadRoles() {
  const allRoles = await listRoles()
  roles.value = allRoles.filter(r => ['ADMIN','ACTIVITY_OWNER','STUDENT'].includes(r.roleCode))
    .map(r=>r.roleCode==='ADMIN'?{...r,roleName:'平台系统管理员'}:r)
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.username = ''
  query.realName = ''
  query.status = null
  query.roleId = null
  query.pageNum = 1
  loadData()
}

// ---------- 新增 ----------
const createVisible = ref(false)
const createFormRef = ref()
const createForm = reactive({ username: '', password: '', realName: '', phone: '', email: '' })
const createRules = {
  username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在6-64位之间', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }]
}

function openCreate() {
  Object.assign(createForm, { username: '', password: '', realName: '', phone: '', email: '' })
  createVisible.value = true
}

async function submitCreate() {
  try {
    await createFormRef.value.validate()
  } catch (e) {
    return
  }
  submitting.value = true
  try {
    await addUser({ ...createForm })
    ElMessage.success('新增成功')
    createVisible.value = false
    loadData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 编辑 ----------
const editVisible = ref(false)
const editFormRef = ref()
const editForm = reactive({ id: null, username: '', realName: '', phone: '', email: '' })
const editRules = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }]
}

function openEdit(row) {
  Object.assign(editForm, { id: row.id, username: row.username, realName: row.realName, phone: row.phone || '', email: row.email || '' })
  editVisible.value = true
}

async function submitEdit() {
  try {
    await editFormRef.value.validate()
  } catch (e) {
    return
  }
  submitting.value = true
  try {
    await updateUser(editForm.id, { realName: editForm.realName, phone: editForm.phone, email: editForm.email })
    ElMessage.success('修改成功')
    editVisible.value = false
    loadData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 重置密码 ----------
const resetVisible = ref(false)
const resetFormRef = ref()
const resetForm = reactive({ id: null, username: '', password: '' })
const resetRules = {
  password: [{ min: 6, max: 64, message: '密码长度需在6-64位之间', trigger: 'blur' }]
}

function openResetPwd(row) {
  Object.assign(resetForm, { id: row.id, username: row.username, password: '' })
  resetVisible.value = true
}

async function submitReset() {
  try {
    await resetFormRef.value.validate()
  } catch (e) {
    return
  }
  submitting.value = true
  try {
    // 留空时传 null，后端重置为默认密码
    await resetUserPassword(resetForm.id, resetForm.password ? resetForm.password : null)
    ElMessage.success('密码已重置')
    resetVisible.value = false
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 启用/停用 ----------
async function handleToggleStatus(row) {
  const target = row.status === 1 ? 0 : 1
  const action = target === 0 ? '停用' : '启用'
  try {
    await ElMessageBox.confirm(`确定${action}用户「${row.username}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await updateUserStatus(row.id, target)
    ElMessage.success(`${action}成功`)
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 删除 ----------
async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除用户「${row.username}」吗？删除后不可恢复。`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteUser(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(() => {
  loadData()
  loadRoles()
})
</script>

<style scoped>
.filter-card {
  margin-bottom: 12px;
}
.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
