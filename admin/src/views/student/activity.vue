<template>
  <div>
    <PageHeader
      title="我的活动"
      description="查看本人报名过的活动及当前报名状态；待确认报名需要在截止前确认是否继续参加。"
    />

    <div class="page-stack">
    <!-- 筛选栏 -->
    <el-card class="filter-card">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="活动名称" clearable style="width:160px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="活动类型">
          <el-select v-model="query.activityTypeId" placeholder="全部" clearable style="width:140px">
            <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="报名状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width:120px">
            <el-option
              v-for="item in registrationStatusOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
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
        <el-table-column prop="activityName" label="活动名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="activityTypeName" label="活动类型" width="110" align="center" />
        <el-table-column label="活动时间" min-width="300">
          <template #default="{ row }">
            <div>{{ row.startTime || '—' }}</div>
            <div>至 {{ row.endTime || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="报名状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="registrationStatusTag(row.registrationStatus)">
              {{ registrationStatusName(row.registrationStatus) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="签到状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.attendanceStatus ? 'success' : 'info'">
              {{ row.attendanceStatus ? '已签到' : '未签到' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="评价状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.evaluationStatus ? 'success' : 'info'">
              {{ row.evaluationStatus ? '已评价' : '未评价' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="活动状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.activityStatus)">{{ row.activityStatusName }}</el-tag>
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
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { Search, Refresh } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { pageStudentActivities } from '@/api/studentActivity'
import { pageActivityTypes } from '@/api/activity'
import { statusTagType } from '@/constants/activity'
import {
  REGISTRATION_STATUS_OPTIONS,
  registrationStatusName,
  registrationStatusTag
} from '@/constants/registration'

const registrationStatusOptions = REGISTRATION_STATUS_OPTIONS

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const types = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', activityTypeId: null, status: null })

async function loadData() {
  loading.value = true
  try {
    const params = {
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      activityTypeId: query.activityTypeId || undefined,
      status: query.status === null ? undefined : query.status
    }
    const data = await pageStudentActivities(params)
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
  query.activityTypeId = null
  query.status = null
  query.pageNum = 1
  loadData()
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
