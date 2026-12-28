<template>
  <div>
    <PageHeader
      title="推荐活动"
      description="根据你的标签、专业年级和过往参与情况挑选，已排除时间冲突与已报名活动。"
    />

    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="title" label="活动名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="typeName" label="活动类型" width="110" align="center" />
        <el-table-column label="活动时间" min-width="300">
          <template #default="{ row }">
            <div>{{ row.startTime || '—' }}</div>
            <div>至 {{ row.endTime || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="location" label="地点" width="140" show-overflow-tooltip />
        <el-table-column label="兴趣匹配" width="110" align="center">
          <template #default="{ row }">
            <el-tooltip
              v-if="row.interestMatchScore > 0"
              :content="(row.matchedInterestTags || []).join('、')"
              placement="top"
            >
              <span class="match-score">{{ row.interestMatchScore }}%</span>
            </el-tooltip>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="推荐分" width="90" align="center">
          <template #default="{ row }">
            <span class="score">{{ row.score }}</span>
          </template>
        </el-table-column>
        <el-table-column label="推荐原因" min-width="260">
          <template #default="{ row }">
            <el-tag v-for="(r, i) in row.reasons" :key="i" size="small" class="reason-tag">{{ r }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDetail(row.activityId)">查看</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-text">暂时没有适合推荐给你的活动，可以先去完善「我的标签」。</div>
        </template>
      </el-table>

      <el-pagination
        class="pager"
        background
        layout="total, prev, pager, next"
        :total="total"
        :current-page="query.pageNum"
        :page-size="query.pageSize"
        @current-change="handlePageChange"
      />
    </el-card>
  </div>
</template>

<script setup>
import PageHeader from '@/components/PageHeader.vue'
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { pageRecommendations } from '@/api/recommendation'

const router = useRouter()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10 })

async function loadData() {
  loading.value = true
  try {
    const page = await pageRecommendations(query)
    rows.value = page?.rows || []
    total.value = page?.total || 0
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

function handlePageChange(pageNum) {
  query.pageNum = pageNum
  loadData()
}

function goDetail(activityId) {
  router.push(`/activity/detail/${activityId}`)
}

onMounted(loadData)
</script>

<style scoped>
.tip-card {
  margin-bottom: 12px;
}
.tip-text {
  color: #606266;
  font-size: 13px;
  line-height: 1.7;
}
.score {
  font-weight: 600;
  color: var(--brand-700);
}
.match-score {
  color: #2e7d4f;
  font-weight: 600;
}
.reason-tag {
  margin: 2px 6px 2px 0;
}
.empty-text {
  color: #909399;
  font-size: 13px;
  padding: 12px 0;
}
.pager {
  margin-top: 12px;
  justify-content: flex-end;
}
</style>
