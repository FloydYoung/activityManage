<template>
  <div>
    <!-- 筛选栏 -->
    <el-card class="filter-card">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="活动名称" clearable style="width:160px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="活动类型">
          <el-select v-model="query.typeId" placeholder="全部" clearable style="width:140px">
            <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width:120px">
            <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="开始时间">
          <el-date-picker
            v-model="query.timeRange"
            type="datetimerange"
            format="YYYY-MM-DD HH:mm:ss"
            value-format="YYYY-MM-DDTHH:mm:ss"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            style="width:340px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
        <el-form-item v-if="canWrite" style="float:right">
          <el-button type="primary" :icon="Plus" @click="openCreate">新建活动</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 表格 -->
    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="activityName" label="活动名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="typeName" label="活动类型" width="110" align="center" />
        <el-table-column prop="creatorName" label="负责人" width="100" align="center" />
        <el-table-column label="活动时间" min-width="300">
          <template #default="{ row }">
            <div>{{ row.startTime || '—' }}</div>
            <div>至 {{ row.endTime || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="报名时间" min-width="300">
          <template #default="{ row }">
            <div>{{ row.signupStartTime || '—' }}</div>
            <div>至 {{ row.signupEndTime || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="人数限制" width="90" align="center">
          <template #default="{ row }">
            <span>{{ row.maxParticipants === 0 ? '不限制' : row.maxParticipants }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">{{ statusName(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="160" align="center" />
        <el-table-column label="操作" width="340" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">查看</el-button>
            <el-button v-if="canWrite && editable(row)" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canWrite && row.status === ACTIVITY_STATUS.DRAFT" link type="primary" size="small" @click="openConditions(row)">条件配置</el-button>
            <el-button v-if="canWrite && row.status === ACTIVITY_STATUS.DRAFT" link type="success" size="small" @click="handleSubmit(row)">提交审核</el-button>
            <el-button v-if="canWrite && row.status === ACTIVITY_STATUS.DRAFT" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
            <el-button v-if="isAdmin && row.status === ACTIVITY_STATUS.PENDING" link type="warning" size="small" @click="openAudit(row)">审核</el-button>
            <el-button v-if="canWrite && (row.status === ACTIVITY_STATUS.PUBLISHED || row.status === ACTIVITY_STATUS.IN_PROGRESS)" link type="danger" size="small" @click="openCancel(row)">取消</el-button>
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
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { pageActivities, pageActivityTypes, submitActivity, deleteActivity } from '@/api/activity'
import { ACTIVITY_STATUS, ACTIVITY_STATUS_OPTIONS, statusName, statusTagType } from '@/constants/activity'

const router = useRouter()
const userStore = useUserStore()
const isAdmin = computed(() => userStore.roles.includes('ADMIN'))
const isOwner = computed(() => userStore.roles.includes('ACTIVITY_OWNER'))
const isStudent = computed(() => userStore.roles.includes('STUDENT'))
const canWrite = computed(() => isAdmin.value || isOwner.value)

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const types = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', typeId: null, status: null, timeRange: null })

// 学生角色不可见草稿/待审核，故状态筛选只给已发布及以上
const statusOptions = computed(() => {
  if (!isStudent.value) return ACTIVITY_STATUS_OPTIONS
  return ACTIVITY_STATUS_OPTIONS.filter((o) => o.value >= ACTIVITY_STATUS.PUBLISHED)
})

// 草稿/已发布/进行中可编辑（负责人列表已被后端裁剪为本人活动）
function editable(row) {
  return (
    row.status === ACTIVITY_STATUS.DRAFT ||
    row.status === ACTIVITY_STATUS.PUBLISHED ||
    row.status === ACTIVITY_STATUS.IN_PROGRESS
  )
}

async function loadData() {
  loading.value = true
  try {
    const params = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      typeId: query.typeId || undefined,
      status: query.status === null ? undefined : query.status
    }
    // 后端 GET 查询参数按 ISO 格式解析 LocalDateTime（body 才走 yyyy-MM-dd HH:mm:ss）
    if (query.timeRange && query.timeRange.length === 2) {
      params.startTime = query.timeRange[0]
      params.endTime = query.timeRange[1]
    }
    const data = await pageActivities(params)
    rows.value = data.rows
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadTypes() {
  const data = await pageActivityTypes({ pageNum: 1, pageSize: 100 })
  types.value = data.rows
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.keyword = ''
  query.typeId = null
  query.status = null
  query.timeRange = null
  query.pageNum = 1
  loadData()
}

function openCreate() {
  router.push('/activity/create')
}

function openEdit(row) {
  router.push(`/activity/edit/${row.id}`)
}

function openConditions(row) {
  router.push(`/activity/conditions/${row.id}`)
}

function openDetail(row) {
  router.push(`/activity/detail/${row.id}`)
}

function openAudit(row) {
  router.push(`/activity/detail/${row.id}?action=audit`)
}

function openCancel(row) {
  router.push(`/activity/detail/${row.id}?action=cancel`)
}

async function handleSubmit(row) {
  try {
    await ElMessageBox.confirm(`确定提交活动「${row.activityName}」审核吗？`, '提交审核', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await submitActivity(row.id)
    ElMessage.success('已提交审核')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除活动「${row.activityName}」吗？删除后不可恢复。`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteActivity(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(() => {
  loadData()
  loadTypes()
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
