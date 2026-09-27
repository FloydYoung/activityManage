<template>
  <div>
    <!-- 筛选栏 -->
    <el-card class="filter-card">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="类型名称">
          <el-input v-model="query.typeName" placeholder="类型名称" clearable style="width:180px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
        <el-form-item v-if="isAdmin" style="float:right">
          <el-button type="primary" :icon="Plus" @click="openAdd">新增类型</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 表格 -->
    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="id" label="ID" width="80" align="center" />
        <el-table-column prop="typeCode" label="类型编码" min-width="140" />
        <el-table-column prop="typeName" label="类型名称" min-width="160" />
        <el-table-column prop="sortOrder" label="排序" width="100" align="center" />
        <el-table-column v-if="isAdmin" label="操作" width="160" align="center" fixed="right">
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

    <!-- 新增/编辑 -->
    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑类型' : '新增类型'" width="480px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="类型编码" prop="typeCode">
          <el-input v-model="form.typeCode" placeholder="如 LECTURE" maxlength="50" />
        </el-form-item>
        <el-form-item label="类型名称" prop="typeName">
          <el-input v-model="form.typeName" placeholder="如 学术讲座" maxlength="100" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :step="1" style="width:200px" />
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
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { pageActivityTypes, addActivityType, updateActivityType, deleteActivityType } from '@/api/activity'

const userStore = useUserStore()
const isAdmin = computed(() => userStore.roles.includes('ADMIN'))

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)

const query = reactive({ pageNum: 1, pageSize: 10, typeName: '' })

async function loadData() {
  loading.value = true
  try {
    const data = await pageActivityTypes(query)
    rows.value = data.rows
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.typeName = ''
  query.pageNum = 1
  loadData()
}

// ---------- 新增/编辑 ----------
const dialogVisible = ref(false)
const isEdit = ref(false)
const editId = ref(null)
const formRef = ref()
const form = reactive({ typeCode: '', typeName: '', sortOrder: 0 })
const rules = {
  typeCode: [{ required: true, message: '请输入类型编码', trigger: 'blur' }],
  typeName: [{ required: true, message: '请输入类型名称', trigger: 'blur' }]
}

function openAdd() {
  isEdit.value = false
  editId.value = null
  form.typeCode = ''
  form.typeName = ''
  form.sortOrder = 0
  dialogVisible.value = true
}

function openEdit(row) {
  isEdit.value = true
  editId.value = row.id
  form.typeCode = row.typeCode
  form.typeName = row.typeName
  form.sortOrder = row.sortOrder ?? 0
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
    const payload = { typeCode: form.typeCode, typeName: form.typeName, sortOrder: form.sortOrder }
    if (isEdit.value) {
      await updateActivityType(editId.value, payload)
      ElMessage.success('修改成功')
    } else {
      await addActivityType(payload)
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

// ---------- 删除 ----------
async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除类型「${row.typeName}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteActivityType(row.id)
    ElMessage.success('删除成功')
    await loadData()
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  }
}

onMounted(loadData)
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
