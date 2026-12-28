<template>
  <div v-loading="loading">
    <PageHeader
      title="我的画像"
      description="汇总本人基础信息、兴趣与技能标签、历史参与统计及成长画像。"
    />

    <!-- 基础信息 -->
    <el-card class="section" header="基础信息">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="学号">{{ profile.studentNo || '—' }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ profile.studentName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="专业">{{ profile.majorName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="年级">{{ profile.gradeName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="班级">{{ profile.className || '—' }}</el-descriptions-item>
        <el-descriptions-item label="课表">
          <el-tag :type="profile.hasSchedule ? 'success' : 'info'">
            {{ profile.hasSchedule ? '已导入' : '未导入' }}
          </el-tag>
        </el-descriptions-item>
      </el-descriptions>
    </el-card>

    <!-- 标签 -->
    <el-card class="section" header="我的标签">
      <div class="tag-row">
        <span class="tag-label">兴趣</span>
        <template v-if="profile.interestTags && profile.interestTags.length">
          <el-tag v-for="t in profile.interestTags" :key="'i' + t.id" class="tag-item">{{ t.categoryName ? t.categoryName + ' · ' : '' }}{{ t.tagName }}</el-tag>
        </template>
        <span v-else class="empty-text">暂未设置兴趣标签</span>
      </div>
      <div class="tag-row">
        <span class="tag-label">技能</span>
        <template v-if="profile.skillTags && profile.skillTags.length">
          <el-tag v-for="t in profile.skillTags" :key="'s' + t.id" type="success" class="tag-item">
            {{ t.categoryName ? t.categoryName + ' · ' : '' }}{{ t.tagName }}
          </el-tag>
        </template>
        <span v-else class="empty-text">暂未设置技能标签</span>
      </div>
      <el-button link type="primary" @click="router.push('/student/tag')">去维护我的标签</el-button>
    </el-card>

    <!-- 参与统计 -->
    <el-card class="section" header="历史参与统计">
      <el-row :gutter="12">
        <el-col :span="6">
          <div class="stat"><div class="stat-value">{{ profile.registeredCount }}</div><div class="stat-label">已报名活动</div></div>
        </el-col>
        <el-col :span="6">
          <div class="stat"><div class="stat-value">{{ profile.completedCount }}</div><div class="stat-label">已完成活动</div></div>
        </el-col>
        <el-col :span="6">
          <div class="stat"><div class="stat-value">{{ profile.checkedInCount }}</div><div class="stat-label">已签到活动</div></div>
        </el-col>
        <el-col :span="6">
          <div class="stat"><div class="stat-value">{{ profile.evaluationCount }}</div><div class="stat-label">已评价活动</div></div>
        </el-col>
      </el-row>

      <el-divider content-position="left">活动类型分布</el-divider>
      <template v-if="profile.typeDistribution && profile.typeDistribution.length">
        <div v-for="item in profile.typeDistribution" :key="item.typeId" class="dist-row">
          <span class="dist-name">{{ item.typeName || '未分类' }}</span>
          <el-progress
            :percentage="percent(item.count)"
            :stroke-width="14"
            :format="() => item.count + ' 次'"
            style="flex:1"
          />
        </div>
      </template>
      <span v-else class="empty-text">暂无已完成的活动记录</span>
    </el-card>

    <!-- 评价 -->
    <el-card class="section" header="我的评价">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="已评价数量">{{ profile.evaluationCount }} 次</el-descriptions-item>
        <el-descriptions-item label="平均评分">
          <el-rate :model-value="profile.averageRating" disabled show-score score-template="{value} 分" />
        </el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<script setup>
import PageHeader from '@/components/PageHeader.vue'
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getMyProfile } from '@/api/studentProfile'

const router = useRouter()
const loading = ref(false)
const profile = ref({
  studentNo: '',
  studentName: '',
  majorName: '',
  gradeName: '',
  className: '',
  interestTags: [],
  skillTags: [],
  registeredCount: 0,
  completedCount: 0,
  checkedInCount: 0,
  typeDistribution: [],
  evaluationCount: 0,
  averageRating: 0,
  hasSchedule: false
})

const maxCount = computed(() =>
  Math.max(1, ...(profile.value.typeDistribution || []).map((i) => i.count || 0))
)

function percent(count) {
  return Math.round(((count || 0) / maxCount.value) * 100)
}

async function loadData() {
  loading.value = true
  try {
    const data = await getMyProfile()
    if (data) profile.value = data
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.section {
  margin-bottom: 12px;
}
.tag-row {
  display: flex;
  align-items: center;
  margin-bottom: 10px;
  flex-wrap: wrap;
}
.tag-label {
  width: 48px;
  color: #606266;
  font-size: 13px;
}
.tag-item {
  margin: 0 8px 6px 0;
}
.stat {
  text-align: center;
  padding: 12px 0;
  background: var(--brand-50);
  border-radius: 6px;
}
.stat-value {
  font-size: 24px;
  font-weight: 600;
  color: var(--brand-700);
  line-height: 1.4;
}
.stat-label {
  color: #909399;
  font-size: 13px;
}
.dist-row {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
}
.dist-name {
  width: 110px;
  color: #606266;
  font-size: 13px;
}
.empty-text {
  color: #909399;
  font-size: 13px;
}
</style>
