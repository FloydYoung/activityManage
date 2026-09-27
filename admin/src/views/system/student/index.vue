<template>
  <div>
    <!-- 筛选栏 -->
    <el-card class="filter-card">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="专业">
          <el-select v-model="query.majorId" placeholder="全部" clearable style="width:150px" @change="onFilterMajorChange">
            <el-option v-for="m in majors" :key="m.id" :label="m.majorName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="年级">
          <el-select v-model="query.gradeId" placeholder="全部" clearable style="width:130px" @change="onFilterGradeChange">
            <el-option v-for="g in filterGradeOptions" :key="g.id" :label="g.gradeName" :value="g.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级">
          <el-select v-model="query.classId" placeholder="全部" clearable style="width:150px">
            <el-option v-for="c in filterClassOptions" :key="c.id" :label="c.className" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键字">
          <el-input v-model="query.keyword" placeholder="学号/姓名/账号" clearable style="width:160px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
        <el-form-item style="float:right">
          <el-button type="primary" :icon="Plus" @click="openAdd">新增学生</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 表格 -->
    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="id" label="ID" width="70" align="center" />
        <el-table-column prop="studentNo" label="学号" min-width="110" />
        <el-table-column prop="realName" label="姓名" min-width="100" />
        <el-table-column prop="username" label="登录账号" min-width="110" />
        <el-table-column prop="majorName" label="专业" min-width="130" />
        <el-table-column prop="gradeName" label="年级" min-width="100" />
        <el-table-column prop="className" label="班级" min-width="120" />
        <el-table-column label="账号状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.userStatus === 1 ? 'success' : 'info'">{{ row.userStatus === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160" align="center" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" @click="handleDelete(row)">删除</el-button>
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

    <!-- 新增学生 -->
    <el-dialog v-model="addVisible" title="新增学生" width="540px" destroy-on-close>
      <el-form ref="addFormRef" :model="addForm" :rules="addRules" label-width="90px">
        <el-form-item label="登录账号" prop="username">
          <el-input v-model="addForm.username" placeholder="登录账号" maxlength="50" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="addForm.password" type="password" show-password placeholder="6-64位" maxlength="64" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="addForm.realName" placeholder="姓名" maxlength="50" />
        </el-form-item>
        <el-form-item label="学号" prop="studentNo">
          <el-input v-model="addForm.studentNo" placeholder="学号" maxlength="50" />
        </el-form-item>
        <el-form-item label="专业">
          <el-select v-model="addForm.majorId" placeholder="选择专业以筛选年级" clearable style="width:100%" @change="onAddMajorChange">
            <el-option v-for="m in majors" :key="m.id" :label="m.majorName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="年级">
          <el-select v-model="addForm.gradeId" placeholder="选择年级以筛选班级" clearable style="width:100%" @change="onAddGradeChange">
            <el-option v-for="g in addGradeOptions" :key="g.id" :label="g.gradeName" :value="g.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级" prop="classId">
          <el-select v-model="addForm.classId" placeholder="请选择班级" style="width:100%">
            <el-option v-for="c in addClassOptions" :key="c.id" :label="c.className" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="手机">
          <el-input v-model="addForm.phone" placeholder="手机号" maxlength="20" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="addForm.email" placeholder="邮箱" maxlength="100" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAdd">确定</el-button>
      </template>
    </el-dialog>

    <!-- 编辑学生 -->
    <el-dialog v-model="editVisible" title="编辑学生" width="520px" destroy-on-close>
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="90px">
        <el-form-item label="登录账号">
          <el-input :model-value="editForm.username" disabled />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="editForm.realName" placeholder="姓名" maxlength="50" />
        </el-form-item>
        <el-form-item label="学号" prop="studentNo">
          <el-input v-model="editForm.studentNo" placeholder="学号" maxlength="50" />
        </el-form-item>
        <el-form-item label="专业">
          <el-select v-model="editForm.majorId" placeholder="选择专业以筛选年级" clearable style="width:100%" @change="onEditMajorChange">
            <el-option v-for="m in majors" :key="m.id" :label="m.majorName" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="年级">
          <el-select v-model="editForm.gradeId" placeholder="选择年级以筛选班级" clearable style="width:100%" @change="onEditGradeChange">
            <el-option v-for="g in editGradeOptions" :key="g.id" :label="g.gradeName" :value="g.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级" prop="classId">
          <el-select v-model="editForm.classId" placeholder="请选择班级" style="width:100%">
            <el-option v-for="c in editClassOptions" :key="c.id" :label="c.className" :value="c.id" />
          </el-select>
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
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
import { pageStudent, addStudent, updateStudent, deleteStudent } from '@/api/student'
import { listMajors } from '@/api/major'
import { listGrades } from '@/api/grade'
import { listClasses } from '@/api/class'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const majors = ref([])
const grades = ref([])
const classes = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, majorId: null, gradeId: null, classId: null, keyword: '' })

const filterGradeOptions = computed(() => {
  if (!query.majorId) return grades.value
  return grades.value.filter((g) => g.majorId === query.majorId)
})
const filterClassOptions = computed(() => {
  if (!query.gradeId) return classes.value
  return classes.value.filter((c) => c.gradeId === query.gradeId)
})

function onFilterMajorChange() {
  query.gradeId = null
  query.classId = null
}
function onFilterGradeChange() {
  query.classId = null
}

async function loadData() {
  loading.value = true
  try {
    const data = await pageStudent(query)
    rows.value = data.rows
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [majorList, gradeList, classList] = await Promise.all([listMajors(), listGrades(), listClasses()])
  majors.value = majorList
  grades.value = gradeList
  classes.value = classList
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.majorId = null
  query.gradeId = null
  query.classId = null
  query.keyword = ''
  query.pageNum = 1
  loadData()
}

// ---------- 新增 ----------
const addVisible = ref(false)
const addFormRef = ref()
const addForm = reactive({ username: '', password: '', realName: '', studentNo: '', majorId: null, gradeId: null, classId: null, phone: '', email: '' })
const addRules = {
  username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度需在6-64位之间', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  studentNo: [{ required: true, message: '请输入学号', trigger: 'blur' }],
  classId: [{ required: true, message: '请选择班级', trigger: 'change' }]
}

const addGradeOptions = computed(() => {
  if (!addForm.majorId) return grades.value
  return grades.value.filter((g) => g.majorId === addForm.majorId)
})
const addClassOptions = computed(() => {
  if (!addForm.gradeId) return classes.value
  return classes.value.filter((c) => c.gradeId === addForm.gradeId)
})

function onAddMajorChange() {
  addForm.gradeId = null
  addForm.classId = null
}
function onAddGradeChange() {
  addForm.classId = null
}

function openAdd() {
  Object.assign(addForm, { username: '', password: '', realName: '', studentNo: '', majorId: null, gradeId: null, classId: null, phone: '', email: '' })
  addVisible.value = true
}

async function submitAdd() {
  try {
    await addFormRef.value.validate()
  } catch (e) {
    return
  }
  submitting.value = true
  try {
    await addStudent({
      username: addForm.username,
      password: addForm.password,
      realName: addForm.realName,
      studentNo: addForm.studentNo,
      classId: addForm.classId,
      phone: addForm.phone,
      email: addForm.email
    })
    ElMessage.success('新增成功')
    addVisible.value = false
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
const editForm = reactive({ id: null, username: '', realName: '', studentNo: '', majorId: null, gradeId: null, classId: null, phone: '', email: '' })
const editRules = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  studentNo: [{ required: true, message: '请输入学号', trigger: 'blur' }],
  classId: [{ required: true, message: '请选择班级', trigger: 'change' }]
}

const editGradeOptions = computed(() => {
  if (!editForm.majorId) return grades.value
  return grades.value.filter((g) => g.majorId === editForm.majorId)
})
const editClassOptions = computed(() => {
  if (!editForm.gradeId) return classes.value
  return classes.value.filter((c) => c.gradeId === editForm.gradeId)
})

function onEditMajorChange() {
  editForm.gradeId = null
  editForm.classId = null
}
function onEditGradeChange() {
  editForm.classId = null
}

function openEdit(row) {
  Object.assign(editForm, {
    id: row.id,
    username: row.username,
    realName: row.realName,
    studentNo: row.studentNo,
    majorId: row.majorId,
    gradeId: row.gradeId,
    classId: row.classId,
    phone: row.phone || '',
    email: row.email || ''
  })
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
    await updateStudent(editForm.id, {
      studentNo: editForm.studentNo,
      classId: editForm.classId,
      realName: editForm.realName,
      phone: editForm.phone,
      email: editForm.email
    })
    ElMessage.success('修改成功')
    editVisible.value = false
    loadData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    submitting.value = false
  }
}

// ---------- 删除 ----------
async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除学生「${row.realName}（${row.studentNo}）」吗？关联账号将一并删除。`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteStudent(row.id)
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
.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
