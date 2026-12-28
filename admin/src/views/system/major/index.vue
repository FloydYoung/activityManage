<template>
  <div>
    <PageHeader
      title="专业管理"
      description="专业可直属学院，也可归属学院下的系。历史专业的归属需人工确认。"
    >
      <template #actions>
        <el-button type="primary" :icon="Plus" @click="openAdd">新增专业</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="loaded && !colleges.some(c => c.status)" type="info" :closable="false" show-icon>
      <template #title>
        当前没有可用的二级学院，请先在
        <router-link to="/system/organization">组织架构</router-link> 中创建或启用学院。
      </template>
    </el-alert>
    <el-card>
      <div class="toolbar">
        <el-select v-model="query.collegeId" clearable filterable placeholder="全部学院" :disabled="query.unassigned"
                   @change="query.departmentId = null">
          <el-option v-for="c in colleges" :key="c.id" :value="c.id" :label="orgLabel(c)" />
        </el-select>
        <el-select v-model="query.departmentId" clearable filterable placeholder="全部系" :disabled="!query.collegeId">
          <el-option v-for="d in departments(query.collegeId)" :key="d.id" :value="d.id" :label="orgLabel(d)" />
        </el-select>
        <el-input v-model.trim="query.majorName" clearable placeholder="专业名称" @keyup.enter="loadData" />
        <el-input v-model.trim="query.majorCode" clearable placeholder="专业编码" @keyup.enter="loadData" />
        <el-checkbox v-model="query.unassigned" @change="clearOrganization">仅未分配</el-checkbox>
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
      <el-table v-loading="loading" :data="list" border stripe>
        <el-table-column prop="id" label="ID" width="80" align="center" />
        <el-table-column prop="majorCode" label="专业编码" />
        <el-table-column prop="majorName" label="专业名称" />
        <el-table-column prop="collegeName" label="所属学院" min-width="140">
          <template #default="{ row }">{{ row.collegeName || '—' }}</template>
        </el-table-column>
        <el-table-column label="所属系" min-width="120">
          <template #default="{ row }">{{ row.departmentName || (row.collegeId ? '学院直属' : '—') }}</template>
        </el-table-column>
        <el-table-column label="组织编码" min-width="110">
          <template #default="{ row }">{{ row.organizationCode || '—' }}</template>
        </el-table-column>
        <el-table-column label="组织归属" width="110">
          <template #default="{ row }">
            <el-tag :type="row.organizationId ? 'success' : 'warning'">{{ row.organizationId ? '已分配' : '未分配' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" align="center">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" plain @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑专业' : '新增专业'" width="480px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属学院" :required="!legacy">
          <el-select v-model="form.collegeId" filterable :clearable="legacy" placeholder="选择学院" @change="form.departmentId = null">
            <el-option v-for="c in colleges" :key="c.id" :label="orgLabel(c)" :value="c.id" :disabled="!c.status" />
          </el-select>
          <small v-if="legacy && !form.collegeId">历史专业可暂时保留未分配状态。</small>
        </el-form-item>
        <el-form-item label="所属系">
          <el-select v-model="form.departmentId" filterable clearable :disabled="!form.collegeId"
                     :placeholder="form.collegeId ? '学院直属（不选系）' : '请先选择学院'">
            <el-option v-for="d in departments(form.collegeId)" :key="d.id" :label="orgLabel(d)" :value="d.id" :disabled="!d.status" />
          </el-select>
        </el-form-item>
        <el-form-item label="专业编码" prop="majorCode">
          <el-input v-model="form.majorCode" placeholder="如 CS" maxlength="50" />
        </el-form-item>
        <el-form-item label="专业名称" prop="majorName">
          <el-input v-model="form.majorName" placeholder="如 计算机科学与技术" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { getOrganizationTree } from '@/api/organization'
import { listMajors, addMajor, updateMajor, deleteMajor } from '@/api/major'

const loading = ref(false)
const list = ref([])

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const editId = ref(null)
const formRef = ref()
const colleges = ref([])
const loaded = ref(false)
const legacy = ref(false)
const form = reactive({ majorCode: '', majorName: '', collegeId: null, departmentId: null })
const query = reactive({ majorCode: '', majorName: '', collegeId: null, departmentId: null, unassigned: false })
const departments = id => colleges.value.find(c => c.id === id)?.children.filter(d => d.orgType === 'DEPARTMENT') || []
const orgLabel = org => org.orgName + ' · ' + org.orgCode + (org.status ? '' : '（停用）')

function clearOrganization() {
  query.collegeId = null
  query.departmentId = null
}

function reset() {
  clearOrganization()
  Object.assign(query, { majorCode: '', majorName: '', unassigned: false })
  loadData()
}

const rules = {
  majorCode: [{ required: true, message: '请输入专业编码', trigger: 'blur' }],
  majorName: [{ required: true, message: '请输入专业名称', trigger: 'blur' }]
}

async function loadData() {
  loading.value = true
  try {
    const [rows, roots] = await Promise.all([listMajors({ ...query }), getOrganizationTree()])
    list.value = rows
    colleges.value = roots.flatMap(root => root.children).filter(c => c.orgType === 'COLLEGE')
    loaded.value = true
  } finally {
    loading.value = false
  }
}

function openAdd() {
  legacy.value = false
  form.collegeId = query.collegeId
  form.departmentId = query.departmentId
  isEdit.value = false
  editId.value = null
  form.majorCode = ''
  form.majorName = ''
  dialogVisible.value = true
}

function openEdit(row) {
  legacy.value = !row.organizationId
  form.collegeId = row.collegeId
  form.departmentId = row.departmentId
  isEdit.value = true
  editId.value = row.id
  form.majorCode = row.majorCode
  form.majorName = row.majorName
  dialogVisible.value = true
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  if (!legacy.value && !form.collegeId) return ElMessage.warning('请选择专业所属学院')
  const data = {
    majorName: form.majorName.trim(), majorCode: form.majorCode.trim(),
    organizationId: form.departmentId || form.collegeId || null
  }
  submitting.value = true
  try {
    if (isEdit.value) {
      await updateMajor(editId.value, data)
      ElMessage.success('修改成功')
    } else {
      await addMajor(data)
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    await loadData()
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除专业「${row.majorName}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteMajor(row.id)
    ElMessage.success('删除成功')
    await loadData()
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  }
}

onMounted(loadData)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}
.toolbar .el-select, .toolbar .el-input { width: 165px; }
.toolbar .el-button { margin-left: 0; }
.el-alert { margin-bottom: 16px; }
</style>
