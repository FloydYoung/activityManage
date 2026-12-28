<template>
  <div>
    <PageHeader
      title="年级管理"
      description="按专业维护年级字典，供学生档案、活动报名条件和统计口径使用。"
    >
      <template #actions>
        <el-button type="primary" :icon="Plus" @click="openAdd">新增年级</el-button>
      </template>
    </PageHeader>

    <div class="page-stack">
    <el-card class="filter-card">
      <el-form :inline="true">
        <el-form-item label="专业">
          <el-select v-model="filterMajorId" placeholder="全部" clearable style="width:180px">
            <el-option v-for="m in majors" :key="m.id" :label="majorLabel(m)" :value="m.id" />
          </el-select>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table v-loading="loading" :data="filteredRows" border stripe>
        <el-table-column prop="id" label="ID" width="80" align="center" />
        <el-table-column label="所属学院" min-width="135" show-overflow-tooltip>
          <template #default="{ row }">{{ row.collegeName || '未分配' }}</template>
        </el-table-column>
        <el-table-column label="所属系" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.departmentName || (row.collegeId ? '学院直属' : '—') }}</template>
        </el-table-column>
        <el-table-column prop="majorName" label="所属专业" min-width="160" />
        <el-table-column prop="gradeName" label="年级" min-width="120" />
        <el-table-column label="操作" width="160" align="center">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" plain @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    </div>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑年级' : '新增年级'" width="460px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="所属专业" prop="majorId">
          <el-select v-model="form.majorId" placeholder="请选择专业" style="width:100%">
            <el-option v-for="m in majors" :key="m.id" :label="majorLabel(m)" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="年级名称" prop="gradeName">
          <el-input v-model="form.gradeName" placeholder="如 2024级" maxlength="50" />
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
import { majorLabel } from '@/utils/major'
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { listGrades, addGrade, updateGrade, deleteGrade } from '@/api/grade'
import { listMajors } from '@/api/major'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const majors = ref([])
const filterMajorId = ref(null)

const filteredRows = computed(() => {
  if (!filterMajorId.value) return rows.value
  return rows.value.filter((r) => r.majorId === filterMajorId.value)
})

async function loadData() {
  loading.value = true
  try {
    rows.value = await listGrades()
  } finally {
    loading.value = false
  }
}

async function loadMajors() {
  majors.value = await listMajors()
}

const dialogVisible = ref(false)
const isEdit = ref(false)
const editId = ref(null)
const formRef = ref()
const form = reactive({ majorId: null, gradeName: '' })
const rules = {
  majorId: [{ required: true, message: '请选择所属专业', trigger: 'change' }],
  gradeName: [{ required: true, message: '请输入年级名称', trigger: 'blur' }]
}

function openAdd() {
  isEdit.value = false
  editId.value = null
  form.majorId = null
  form.gradeName = ''
  dialogVisible.value = true
}

function openEdit(row) {
  isEdit.value = true
  editId.value = row.id
  form.majorId = row.majorId
  form.gradeName = row.gradeName
  dialogVisible.value = true
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  submitting.value = true
  try {
    if (isEdit.value) {
      await updateGrade(editId.value, { majorId: form.majorId, gradeName: form.gradeName })
      ElMessage.success('修改成功')
    } else {
      await addGrade({ majorId: form.majorId, gradeName: form.gradeName })
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除年级「${row.gradeName}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteGrade(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(() => {
  loadData()
  loadMajors()
})
</script>

<style scoped>
.filter-card {
  margin-bottom: 12px;
}
</style>
