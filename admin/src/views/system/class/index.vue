<template>
  <div>
    <PageHeader
      title="班级管理"
      description="按专业与年级维护班级字典，班级信息会同步出现在学生档案与统计中。"
    >
      <template #actions>
        <el-button type="primary" :icon="Plus" @click="openAdd">新增班级</el-button>
      </template>
    </PageHeader>

    <div class="page-stack">
    <el-card class="filter-card">
      <el-form :inline="true">
        <el-form-item label="专业">
          <el-select v-model="filterMajorId" placeholder="全部" clearable style="width:180px" @change="onFilterMajorChange">
            <el-option v-for="m in majors" :key="m.id" :label="majorLabel(m)" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="年级">
          <el-select v-model="filterGradeId" placeholder="全部" clearable style="width:160px">
            <el-option v-for="g in filterGradeOptions" :key="g.id" :label="g.gradeName" :value="g.id" />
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
        <el-table-column prop="majorName" label="专业" min-width="160" />
        <el-table-column prop="gradeName" label="年级" min-width="120" />
        <el-table-column prop="className" label="班级" min-width="120" />
        <el-table-column label="操作" width="160" align="center">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" plain @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    </div>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑班级' : '新增班级'" width="480px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="专业">
          <el-select v-model="form.majorId" placeholder="选择专业以筛选年级" clearable style="width:100%" @change="onFormMajorChange">
            <el-option v-for="m in majors" :key="m.id" :label="majorLabel(m)" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="所属年级" prop="gradeId">
          <el-select v-model="form.gradeId" placeholder="请选择年级" style="width:100%" @change="onFormGradeChange">
            <el-option v-for="g in formGradeOptions" :key="g.id" :label="g.gradeName" :value="g.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级名称" prop="className">
          <el-input v-model="form.className" placeholder="如 计科2401班" maxlength="100" />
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
import { listClasses, addClass, updateClass, deleteClass } from '@/api/class'
import { listMajors } from '@/api/major'
import { listGrades } from '@/api/grade'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const majors = ref([])
const grades = ref([])

const filterMajorId = ref(null)
const filterGradeId = ref(null)

const filterGradeOptions = computed(() => {
  if (!filterMajorId.value) return grades.value
  return grades.value.filter((g) => g.majorId === filterMajorId.value)
})

const filteredRows = computed(() => {
  let list = rows.value
  if (filterMajorId.value) list = list.filter((r) => r.majorId === filterMajorId.value)
  if (filterGradeId.value) list = list.filter((r) => r.gradeId === filterGradeId.value)
  return list
})

function onFilterMajorChange() {
  filterGradeId.value = null
}

async function loadData() {
  loading.value = true
  try {
    rows.value = await listClasses()
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [majorList, gradeList] = await Promise.all([listMajors(), listGrades()])
  majors.value = majorList
  grades.value = gradeList
}

const dialogVisible = ref(false)
const isEdit = ref(false)
const editId = ref(null)
const formRef = ref()
const form = reactive({ majorId: null, gradeId: null, className: '' })
const rules = {
  gradeId: [{ required: true, message: '请选择所属年级', trigger: 'change' }],
  className: [{ required: true, message: '请输入班级名称', trigger: 'blur' }]
}

const formGradeOptions = computed(() => {
  if (!form.majorId) return grades.value
  return grades.value.filter((g) => g.majorId === form.majorId)
})

function onFormMajorChange() {
  form.gradeId = null
}

function onFormGradeChange() {
  // 预留
}

function openAdd() {
  isEdit.value = false
  editId.value = null
  form.majorId = null
  form.gradeId = null
  form.className = ''
  dialogVisible.value = true
}

function openEdit(row) {
  isEdit.value = true
  editId.value = row.id
  form.majorId = row.majorId
  form.gradeId = row.gradeId
  form.className = row.className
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
      await updateClass(editId.value, { gradeId: form.gradeId, className: form.className })
      ElMessage.success('修改成功')
    } else {
      await addClass({ gradeId: form.gradeId, className: form.className })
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
    await ElMessageBox.confirm(`确定删除班级「${row.className}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteClass(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(() => {
  loadData()
  loadOptions()
})
</script>

<style scoped>
.filter-card {
  margin-bottom: 12px;
}
</style>
