<template>
  <div>
    <PageHeader
      title="标签管理"
      description="维护兴趣与技能标签的一级分类和具体标签。已被学生或活动条件引用的标签只能停用，不能被删除。"
    >
      <template #actions>
        <el-button :icon="FolderOpened" @click="openCategoryManager">分类管理</el-button>
        <el-button type="primary" :icon="Plus" @click="openAdd">新增标签</el-button>
      </template>
    </PageHeader>

    <div class="page-stack">
      <el-card class="filter-card">
        <el-form :inline="true" :model="query" @submit.prevent>
          <el-form-item label="标签类型">
            <el-radio-group v-model="query.tagType" @change="handleTypeChange">
              <el-radio-button :value="1">兴趣标签</el-radio-button>
              <el-radio-button :value="2">技能标签</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="一级分类">
            <el-select v-model="query.categoryId" placeholder="全部分类" clearable style="width:190px" @change="handleSearch">
              <el-option
                v-for="item in filterCategoryOptions"
                :key="item.id"
                :label="item.categoryName"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="标签名称">
            <el-input v-model="query.tagName" placeholder="标签名称" clearable style="width:180px" @keyup.enter="handleSearch" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="query.status" placeholder="全部" clearable style="width:120px">
              <el-option label="启用" :value="1" />
              <el-option label="停用" :value="0" />
            </el-select>
          </el-form-item>
          <el-form-item label="审核状态">
            <el-select v-model="query.reviewStatus" placeholder="全部" clearable style="width:130px">
              <el-option label="待审核" :value="0" />
              <el-option label="已通过" :value="1" />
              <el-option label="已驳回" :value="2" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
            <el-button :icon="Refresh" @click="handleReset">重置</el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <el-card>
        <el-table v-loading="loading" :data="rows" border stripe>
          <el-table-column prop="id" label="ID" width="70" align="center" />
          <el-table-column prop="categoryName" label="一级分类" min-width="150">
            <template #default="{ row }">{{ row.categoryName || '未分类' }}</template>
          </el-table-column>
          <el-table-column prop="tagName" label="标签名称" min-width="160" />
          <el-table-column label="类型" width="90" align="center">
            <template #default="{ row }">{{ row.tagType === 1 ? '兴趣' : '技能' }}</template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="审核状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag v-if="!row.createdBy" type="info">系统/管理员</el-tag>
              <el-tag v-else-if="row.reviewStatus === 0" type="warning">待审核</el-tag>
              <el-tag v-else-if="row.reviewStatus === 2" type="danger">已驳回</el-tag>
              <el-tag v-else type="success">已通过</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="studentRefCount" label="学生引用" width="90" align="center" />
          <el-table-column prop="activityRefCount" label="活动条件引用" width="115" align="center" />
          <el-table-column prop="activityInterestRefCount" label="活动兴趣引用" width="115" align="center" />
          <el-table-column label="操作" width="320" align="center" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.createdBy && row.reviewStatus !== 1"
                size="small"
                type="success"
                plain
                @click="handleReview(row, 1)"
              >通过</el-button>
              <el-button
                v-if="row.createdBy && row.reviewStatus !== 2"
                size="small"
                type="danger"
                plain
                @click="handleReview(row, 2)"
              >驳回</el-button>
              <el-button size="small" @click="openEdit(row)">编辑</el-button>
              <el-button size="small" type="warning" plain @click="handleToggleStatus(row)">
                {{ row.status === 1 ? '停用' : '启用' }}
              </el-button>
              <el-button
                size="small"
                type="danger"
                plain
                :disabled="hasRefs(row)"
                :title="hasRefs(row) ? '已被引用，不能删除' : ''"
                @click="handleDelete(row)"
              >删除</el-button>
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

    <!-- 标签新增/编辑 -->
    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑标签' : '新增标签'" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="标签类型" prop="tagType">
          <el-radio-group v-model="form.tagType" :disabled="typeLocked" @change="onFormTypeChange">
            <el-radio :value="1">兴趣</el-radio>
            <el-radio :value="2">技能</el-radio>
          </el-radio-group>
          <div v-if="typeLocked" class="form-tip">已被引用，类型不可修改</div>
        </el-form-item>
        <el-form-item label="一级分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择一级分类" style="width:100%">
            <el-option
              v-for="item in formCategoryOptions"
              :key="item.id"
              :label="item.categoryName"
              :value="item.id"
            />
          </el-select>
          <div v-if="!formCategoryOptions.length" class="form-tip">当前类型暂无分类，请先在“分类管理”中新增</div>
        </el-form-item>
        <el-form-item label="标签名称" prop="tagName">
          <el-input v-model="form.tagName" placeholder="如 摄影" maxlength="50" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :step="1" style="width:200px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 分类管理 -->
    <el-dialog v-model="categoryVisible" title="标签分类管理" width="760px" destroy-on-close>
      <div class="category-toolbar">
        <span class="text-muted">分类按兴趣/技能隔离；分类下仍有标签时不能删除。</span>
        <el-button type="primary" size="small" :icon="Plus" @click="openCategoryAdd">新增分类</el-button>
      </div>
      <el-table v-loading="categoryLoading" :data="categories" border stripe max-height="460">
        <el-table-column prop="id" label="ID" width="70" align="center" />
        <el-table-column prop="categoryName" label="分类名称" min-width="170" />
        <el-table-column label="类型" width="90" align="center">
          <template #default="{ row }">{{ row.tagType === 1 ? '兴趣' : '技能' }}</template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
        <el-table-column prop="tagCount" label="标签数" width="90" align="center" />
        <el-table-column label="操作" width="170" align="center">
          <template #default="{ row }">
            <el-button size="small" @click="openCategoryEdit(row)">编辑</el-button>
            <el-button
              size="small"
              type="danger"
              plain
              :disabled="Number(row.tagCount) > 0"
              :title="Number(row.tagCount) > 0 ? '分类下仍有标签，不能删除' : ''"
              @click="handleDeleteCategory(row)"
            >删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <el-dialog v-model="categoryFormVisible" :title="categoryEditId ? '编辑分类' : '新增分类'" width="460px" destroy-on-close>
      <el-form ref="categoryFormRef" :model="categoryForm" :rules="categoryRules" label-width="90px">
        <el-form-item label="分类类型" prop="tagType">
          <el-radio-group v-model="categoryForm.tagType" :disabled="categoryTypeLocked">
            <el-radio :value="1">兴趣</el-radio>
            <el-radio :value="2">技能</el-radio>
          </el-radio-group>
          <div v-if="categoryTypeLocked" class="form-tip">分类下已有标签，类型不可修改</div>
        </el-form-item>
        <el-form-item label="分类名称" prop="categoryName">
          <el-input v-model="categoryForm.categoryName" maxlength="100" placeholder="如 科技创新" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="categoryForm.sortOrder" :min="0" :step="10" style="width:200px" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="categoryFormVisible = false">取消</el-button>
        <el-button type="primary" :loading="categorySubmitting" @click="submitCategory">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh, Plus, FolderOpened } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  pageTags, addTag, updateTag, deleteTag, reviewTag,
  listTagCategories, addTagCategory, updateTagCategory, deleteTagCategory
} from '@/api/tag'

const loading = ref(false)
const submitting = ref(false)
const rows = ref([])
const total = ref(0)
const categories = ref([])
const categoryLoading = ref(false)

const query = reactive({
  pageNum: 1,
  pageSize: 10,
  tagName: '',
  tagType: 1,
  categoryId: null,
  status: null,
  reviewStatus: null
})

const filterCategoryOptions = computed(() =>
  categories.value.filter((item) => item.tagType === query.tagType)
)

function loadCategories() {
  categoryLoading.value = true
  return listTagCategories()
    .then((data) => { categories.value = data || [] })
    .finally(() => { categoryLoading.value = false })
}

async function loadData() {
  loading.value = true
  try {
    const data = await pageTags(query)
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

function handleTypeChange() {
  const selected = categories.value.find((item) => item.id === query.categoryId)
  if (selected && selected.tagType !== query.tagType) {
    query.categoryId = null
  }
  handleSearch()
}

function handleReset() {
  query.tagName = ''
  query.tagType = 1
  query.categoryId = null
  query.status = null
  query.reviewStatus = null
  query.pageNum = 1
  loadData()
}

function hasRefs(row) {
  return (row.studentRefCount || 0) > 0
    || (row.activityRefCount || 0) > 0
    || (row.activityInterestRefCount || 0) > 0
}

// ---------- 标签新增/编辑 ----------
const dialogVisible = ref(false)
const isEdit = ref(false)
const editId = ref(null)
const typeLocked = ref(false)
const formRef = ref()
const form = reactive({ tagName: '', tagType: 1, categoryId: null, sortOrder: 0, status: 1 })
const rules = {
  tagName: [{ required: true, message: '请输入标签名称', trigger: 'blur' }],
  tagType: [{ required: true, message: '请选择标签类型', trigger: 'change' }],
  categoryId: [{ required: true, message: '请选择一级分类', trigger: 'change' }]
}

const formCategoryOptions = computed(() =>
  categories.value.filter((item) => item.tagType === form.tagType)
)

function onFormTypeChange() {
  if (!formCategoryOptions.value.some((item) => item.id === form.categoryId)) {
    form.categoryId = formCategoryOptions.value.length ? formCategoryOptions.value[0].id : null
  }
}

function openAdd() {
  isEdit.value = false
  editId.value = null
  typeLocked.value = false
  form.tagName = ''
  form.tagType = query.tagType
  form.categoryId = filterCategoryOptions.value.length ? filterCategoryOptions.value[0].id : null
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
}

function openEdit(row) {
  isEdit.value = true
  editId.value = row.id
  typeLocked.value = hasRefs(row)
  form.tagName = row.tagName
  form.tagType = row.tagType
  form.categoryId = row.categoryId
  form.sortOrder = row.sortOrder ?? 0
  form.status = row.status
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
    const payload = {
      tagName: form.tagName,
      tagType: form.tagType,
      categoryId: form.categoryId,
      sortOrder: form.sortOrder,
      status: form.status
    }
    if (isEdit.value) {
      await updateTag(editId.value, payload)
      ElMessage.success('修改成功')
    } else {
      await addTag(payload)
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    await Promise.all([loadCategories(), loadData()])
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    submitting.value = false
  }
}

// ---------- 学生自定义标签审核 ----------
async function handleReview(row, reviewStatus) {
  const action = reviewStatus === 1 ? '通过' : '驳回'
  try {
    await ElMessageBox.confirm(
      reviewStatus === 1
        ? `通过后「${row.tagName}」将对全体学生可见，确定通过吗？`
        : `驳回后「${row.tagName}」将保持停用；已关联该标签的学生记录不会被删除。确定驳回吗？`,
      '审核确认',
      { type: reviewStatus === 1 ? 'success' : 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await reviewTag(row.id, reviewStatus)
    ElMessage.success(`${action}成功`)
    await loadData()
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  }
}

// ---------- 启停/删除标签 ----------
async function handleToggleStatus(row) {
  const target = row.status === 1 ? 0 : 1
  const action = target === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(
      target === 0
        ? `停用后新活动条件与新学生选择将不能再选「${row.tagName}」，已关联的历史数据不受影响。确定停用吗？`
        : `确定启用标签「${row.tagName}」吗？`,
      '提示',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  try {
    await updateTag(row.id, {
      tagName: row.tagName,
      tagType: row.tagType,
      categoryId: row.categoryId,
      sortOrder: row.sortOrder ?? 0,
      status: target
    })
    ElMessage.success(`${action}成功`)
    await loadData()
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  }
}

async function handleDelete(row) {
  if (hasRefs(row)) return
  try {
    await ElMessageBox.confirm(`确定删除标签「${row.tagName}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteTag(row.id)
    ElMessage.success('删除成功')
    await Promise.all([loadCategories(), loadData()])
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  }
}

// ---------- 分类管理 ----------
const categoryVisible = ref(false)
const categoryFormVisible = ref(false)
const categorySubmitting = ref(false)
const categoryEditId = ref(null)
const categoryTypeLocked = ref(false)
const categoryFormRef = ref()
const categoryForm = reactive({ categoryName: '', tagType: 1, sortOrder: 0 })
const categoryRules = {
  categoryName: [{ required: true, message: '请输入分类名称', trigger: 'blur' }],
  tagType: [{ required: true, message: '请选择分类类型', trigger: 'change' }]
}

function openCategoryManager() {
  categoryVisible.value = true
  loadCategories()
}

function openCategoryAdd() {
  categoryEditId.value = null
  categoryTypeLocked.value = false
  categoryForm.categoryName = ''
  categoryForm.tagType = query.tagType
  categoryForm.sortOrder = 0
  categoryFormVisible.value = true
}

function openCategoryEdit(row) {
  categoryEditId.value = row.id
  categoryTypeLocked.value = Number(row.tagCount) > 0
  categoryForm.categoryName = row.categoryName
  categoryForm.tagType = row.tagType
  categoryForm.sortOrder = row.sortOrder ?? 0
  categoryFormVisible.value = true
}

async function submitCategory() {
  try {
    await categoryFormRef.value.validate()
  } catch (e) {
    return
  }
  categorySubmitting.value = true
  try {
    const payload = {
      categoryName: categoryForm.categoryName,
      tagType: categoryForm.tagType,
      sortOrder: categoryForm.sortOrder
    }
    if (categoryEditId.value) {
      await updateTagCategory(categoryEditId.value, payload)
      ElMessage.success('分类修改成功')
    } else {
      await addTagCategory(payload)
      ElMessage.success('分类新增成功')
    }
    categoryFormVisible.value = false
    await Promise.all([loadCategories(), loadData()])
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    categorySubmitting.value = false
  }
}

async function handleDeleteCategory(row) {
  if (Number(row.tagCount) > 0) return
  try {
    await ElMessageBox.confirm(`确定删除分类「${row.categoryName}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteTagCategory(row.id)
    ElMessage.success('删除成功')
    await loadCategories()
    if (query.categoryId === row.id) {
      query.categoryId = null
      await loadData()
    }
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  }
}

onMounted(async () => {
  try {
    await loadCategories()
  } catch (e) {
    // 分类加载失败时仍展示标签列表，错误提示由请求拦截器统一处理
  } finally {
    loadData()
  }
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
.form-tip {
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
}
.category-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.text-muted {
  color: #909399;
  font-size: 12px;
}
</style>
