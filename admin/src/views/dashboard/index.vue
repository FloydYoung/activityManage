<template>
  <div class="dashboard">
    <PageHeader :title="greeting" :description="dashboardDescription">
      <template #actions>
        <template v-if="canViewStats">
          <el-select
            v-model="year"
            class="year-select"
            aria-label="统计年份"
            @change="loadStats"
          >
            <el-option v-for="item in yearOptions" :key="item" :label="`${item} 年`" :value="item" />
          </el-select>
          <el-button :icon="Download" :loading="exporting" :disabled="loading" @click="handleExportStats">
            导出统计
          </el-button>
          <el-button :icon="Refresh" :loading="loading" @click="loadStats">刷新统计</el-button>
        </template>
      </template>
    </PageHeader>

    <!-- 管理员待办：第一版仅待审核活动；OWNER/STUDENT 不渲染 -->
    <el-card v-if="isAdmin" class="todo-card">
      <template #header>
        <div class="todo-header">
          <div>
            <span class="todo-title">待办事项</span>
            <span class="todo-subtitle">仅统计待审核活动</span>
          </div>
          <el-button link :icon="Refresh" :loading="todoLoading" @click="loadTodo">刷新</el-button>
        </div>
      </template>
      <div class="todo-body">
        <div
          class="todo-count"
          role="button"
          tabindex="0"
          @click="goPendingAuditList"
          @keyup.enter="goPendingAuditList"
        >
          <div class="todo-count-value">{{ todoPendingText }}</div>
          <div class="todo-count-label">待审核活动</div>
          <div class="todo-count-hint">等待管理员审核的活动</div>
          <div class="todo-count-link">
            查看全部待审核活动
            <el-icon><ArrowRight /></el-icon>
          </div>
        </div>
        <div class="todo-list">
          <el-alert
            v-if="todoError"
            type="error"
            show-icon
            :closable="false"
            :title="todoError"
            class="todo-error"
          >
            <el-button size="small" @click="loadTodo">重试</el-button>
          </el-alert>
          <div v-else class="todo-list-hint">
            按创建时间排序，最多展示 10 条；共 {{ todoTotal }} 条待审核活动
          </div>
          <el-table
            v-loading="todoLoading"
            :data="todoRows"
            size="small"
            empty-text="当前没有待审核活动"
            class="todo-table"
            @row-click="goAudit"
          >
            <el-table-column prop="activityName" label="活动名称" min-width="180" show-overflow-tooltip />
            <el-table-column label="活动类型" width="110" show-overflow-tooltip>
              <template #default="{ row }">{{ row.typeName || '—' }}</template>
            </el-table-column>
            <el-table-column label="负责人" width="100">
              <template #default="{ row }">{{ row.creatorName || '—' }}</template>
            </el-table-column>
            <el-table-column label="活动时间" min-width="210">
              <template #default="{ row }">
                <div>{{ formatTime(row.startTime) }}</div>
                <div class="todo-muted">至 {{ formatTime(row.endTime) }}</div>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" width="155">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" align="center" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click.stop="goAudit(row)">审核</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </div>
    </el-card>

    <template v-if="canViewStats">
      <el-alert
        v-if="loadError"
        type="error"
        show-icon
        :closable="false"
        class="load-error"
        :title="`统计加载失败：${loadError}`"
      >
        <el-button size="small" @click="loadStats">重试</el-button>
      </el-alert>

      <div v-loading="loading" class="stats-body">
        <!-- 关键指标 -->
        <el-row :gutter="12" class="kpi-row">
          <el-col v-for="item in kpis" :key="item.label" :xs="12" :sm="12" :md="6">
            <el-card shadow="hover" class="kpi-card">
              <div class="kpi-value">
                {{ item.value }}<span v-if="item.percent" class="kpi-suffix">%</span>
              </div>
              <div class="kpi-label">{{ item.label }}</div>
              <div class="kpi-hint">{{ item.hint }}</div>
            </el-card>
          </el-col>
        </el-row>

        <el-collapse class="scope-card">
          <el-collapse-item title="统计口径说明（所有数值均来自 MySQL 真实业务数据，点击展开）" name="scope">
          <ul class="scope-list">
            <li>
              <strong>统计范围：</strong>{{ isAdmin ? '全院全部活动' : '仅本人创建的活动' }}。
              <span v-if="generatedAt">统计时间：{{ generatedAt }}</span>
            </li>
            <li>
              <strong>已发布及之后：</strong>活动状态为「已发布 / 进行中 / 已结束 / 已归档」，
              不含草稿、待审核、已取消；类型分布与热门活动排行都使用这一口径。
            </li>
            <li>
              <strong>当前有效报名：</strong>报名状态为「已报名」且所属活动未被取消的记录数；
              历史报名记录仍包含全部状态、全部活动（含已取消活动下的原始报名）。
              一条报名记录不等于一名学生，去重参与学生数单独统计。
            </li>
            <li>
              <strong>已签到：</strong>有效报名中的实际签到记录数，不等于报名数；
              报名率 = 当前有效报名 ÷ 未取消活动的有限容量，是容量利用情况，不是报名转化率。
            </li>
            <li>
              <strong>签到率：</strong>已签到 ÷ 当前有效报名（分母不含已取消活动下的报名记录）；
              已取消活动的历史签到仍保留，不计入当前签到率。
            </li>
            <li>
              <strong>专业 / 年级 / 班级参与：</strong>按学生档案中真实专业、年级、班级统计已完成有效参与的
              <strong>去重学生人数</strong>（已取消活动不计入）；无档案归属的学生不会凭空归入某个专业。
            </li>
            <li>
              <strong>兴趣标签：</strong>统计学生主动选择的兴趣标签，不虚构「活动-标签」关联；
              报名人次只统计未取消活动的有效报名，一个学生参加多个活动会重复计入。
            </li>
            <li>
              <strong>已取消活动：</strong>活动被取消不会自动改报名状态，原始报名记录完整保留，
              但不再计入当前有效报名、去重参与学生、专业/年级/班级参与、兴趣标签参与和报名率；
              热门活动排行本来就排除已取消活动。
            </li>
            <li>
              <strong>报名转化率：</strong>数据库没有任何浏览 / 曝光 / 点击记录，无法计算，
              也不能用「报名数 ÷ 容量」代替。若要实现，需新增活动详情页曝光与报名按钮点击埋点
              （去重用户、次数、时间），本次未新增该流程。
            </li>
          </ul>
          </el-collapse-item>
        </el-collapse>

        <!-- 月度趋势：三个指标各自使用正确的时间字段，互不混用 -->
        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="8">
            <TrendChart
              title="月度新增活动"
              :subtitle="`${year} 年按 activity.create_time 月份统计，缺失月份补 0`"
              unit="个"
              :items="activityTrend"
            />
          </el-col>
          <el-col :xs="24" :md="8">
            <TrendChart
              title="月度新增报名"
              :subtitle="`${year} 年按 registration.create_time 月份统计，含全部报名状态，缺失月份补 0`"
              unit="条"
              :items="registrationTrend"
            />
          </el-col>
          <el-col :xs="24" :md="8">
            <TrendChart
              title="月度实际签到"
              :subtitle="`${year} 年按 attendance.check_time 月份统计，缺失月份补 0`"
              unit="人次"
              :items="checkInTrend"
            />
          </el-col>
        </el-row>

        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="12">
            <DonutChart
              title="已发布活动类型分布"
              subtitle="仅统计已发布及之后的活动，不含草稿、待审核、已取消"
              unit="个"
              :items="publishedTypeItems"
              empty-text="所选范围内暂无已发布活动"
            />
          </el-col>
          <el-col :xs="24" :md="12">
            <BarList
              title="活动状态分布"
              subtitle="按活动当前状态统计全部活动"
              unit="个"
              value-label="活动数"
              :items="statusItems"
            />
          </el-col>
        </el-row>

        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="12">
            <BarList
              title="活动类型报名热度"
              subtitle="柱长表示当前有效报名数（不含已取消活动）；数据表含活动数与签到数"
              unit="人"
              value-label="有效报名"
              :items="typeItems"
            />
          </el-col>
          <el-col :xs="24" :md="12">
            <BarList
              title="兴趣标签关联报名"
              subtitle="学生主动兴趣标签 × 当前有效报名（不含已取消活动）；人次可重复计入"
              unit="人次"
              value-label="关联报名"
              :items="interestItems"
              empty-text="暂无学生兴趣标签与报名关联"
            />
          </el-col>
        </el-row>

        <!-- 热门活动：两种口径分开排行，不互相替代 -->
        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="12">
            <el-card shadow="never" class="rank-card">
              <template #header>
                <div class="rank-header">
                  <span class="rank-title">热门活动排行 · 按有效报名</span>
                  <span class="rank-hint">已发布及之后，报名状态=已报名，并列按活动 ID 升序</span>
                </div>
              </template>
              <el-table :data="hotByRegistration" size="small" empty-text="暂无有效报名活动">
                <el-table-column type="index" label="#" width="46" />
                <el-table-column prop="activityName" label="活动名称" min-width="150" show-overflow-tooltip />
                <el-table-column prop="typeName" label="类型" width="100" show-overflow-tooltip />
                <el-table-column label="有效报名" width="92" align="right">
                  <template #default="{ row }">{{ formatNumber(row.registrationCount) }}</template>
                </el-table-column>
                <el-table-column label="签到" width="72" align="right">
                  <template #default="{ row }">{{ formatNumber(row.checkedInCount) }}</template>
                </el-table-column>
                <el-table-column label="状态" width="90">
                  <template #default="{ row }">
                    <el-tag size="small" :type="statusTagType(row.status)">{{ statusName(row.status) }}</el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </el-card>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-card shadow="never" class="rank-card">
              <template #header>
                <div class="rank-header">
                  <span class="rank-title">热门活动排行 · 按实际签到</span>
                  <span class="rank-hint">已发布及之后，attendance 签到记录，并列按有效报名降序</span>
                </div>
              </template>
              <el-table :data="hotByCheckIn" size="small" empty-text="暂无签到记录">
                <el-table-column type="index" label="#" width="46" />
                <el-table-column prop="activityName" label="活动名称" min-width="150" show-overflow-tooltip />
                <el-table-column prop="typeName" label="类型" width="100" show-overflow-tooltip />
                <el-table-column label="签到" width="72" align="right">
                  <template #default="{ row }">{{ formatNumber(row.checkedInCount) }}</template>
                </el-table-column>
                <el-table-column label="有效报名" width="92" align="right">
                  <template #default="{ row }">{{ formatNumber(row.registrationCount) }}</template>
                </el-table-column>
                <el-table-column label="状态" width="90">
                  <template #default="{ row }">
                    <el-tag size="small" :type="statusTagType(row.status)">{{ statusName(row.status) }}</el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </el-card>
          </el-col>
        </el-row>

        <!-- 兴趣标签分析 -->
        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="16">
            <el-card shadow="never" class="rank-card">
              <template #header>
                <div class="rank-header">
                  <span class="rank-title">兴趣标签参与分析</span>
                  <span class="rank-hint">
                    持有人数按去重学生统计；参与人数=其中至少完成一次有效参与的学生；报名人次只统计未取消活动，可重复计入
                  </span>
                </div>
              </template>
              <el-table :data="interestTagRows" size="small" empty-text="暂无学生兴趣标签数据">
                <el-table-column prop="name" label="兴趣标签" min-width="120" show-overflow-tooltip />
                <el-table-column label="持有学生" width="100" align="right">
                  <template #default="{ row }">{{ formatNumber(row.studentCount) }}</template>
                </el-table-column>
                <el-table-column label="其中参与" width="100" align="right">
                  <template #default="{ row }">{{ formatNumber(row.participatingStudentCount) }}</template>
                </el-table-column>
                <el-table-column label="参与率" width="90" align="right">
                  <template #default="{ row }">{{ row.participationRate }}%</template>
                </el-table-column>
                <el-table-column label="有效报名人次" width="120" align="right">
                  <template #default="{ row }">{{ formatNumber(row.registrationCount) }}</template>
                </el-table-column>
              </el-table>
            </el-card>
          </el-col>
          <el-col :xs="24" :md="8">
            <BarList
              title="学生兴趣标签数量分布"
              subtitle="每名学生选择的兴趣标签个数 → 学生人数"
              unit="人"
              value-label="学生人数"
              :items="interestTagCountItems"
              empty-text="暂无学生选择兴趣标签"
            />
          </el-col>
        </el-row>

        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="8">
            <BarList
              title="专业参与人数"
              subtitle="按学生档案专业统计完成有效参与的去重学生人数（不含已取消活动）"
              unit="人"
              value-label="参与人数"
              :items="majorItems"
              empty-text="暂无专业参与数据"
            />
          </el-col>
          <el-col :xs="24" :md="8">
            <BarList
              title="年级参与人数"
              subtitle="按学生档案年级统计完成有效参与的去重学生人数（不含已取消活动）"
              unit="人"
              value-label="参与人数"
              :items="gradeItems"
              empty-text="暂无年级参与数据"
            />
          </el-col>
          <el-col :xs="24" :md="8">
            <BarList
              title="班级参与人数"
              subtitle="按学生档案班级统计完成有效参与的去重学生人数（不含已取消活动），最多 10 个"
              unit="人"
              value-label="参与人数"
              :items="classItems"
              empty-text="暂无班级参与数据"
            />
          </el-col>
        </el-row>

        <el-row :gutter="12" class="chart-row">
          <el-col :xs="24" :md="8">
            <BarList
              title="技能标签活动数"
              subtitle="活动技能条件表按标签统计的活动数量"
              unit="个活动"
              value-label="活动数"
              :items="skillItems"
              empty-text="暂无活动配置技能条件"
            />
          </el-col>
          <el-col :xs="24" :md="8">
            <BarList
              title="学生有效参与排行"
              subtitle="按已结束活动有效参与次数排序，最多 10 人"
              unit="次"
              value-label="有效参与次数"
              :items="studentItems"
              empty-text="暂无有效报名"
            />
          </el-col>
          <el-col :xs="24" :md="8">
            <HeatmapChart
              title="报名时间分布"
              subtitle="最近 30 天新增报名记录的星期 × 时段分布"
              unit="条"
              :items="heatmapItems"
            />
          </el-col>
        </el-row>
      </div>
    </template>

    <template v-else>
      <el-card class="quick-card">
        <template #header>
          <div class="toolbar">
            <span class="section-title">快捷入口</span>
            <span class="text-muted">当前角色无统计查看权限，可从以下入口继续使用学生业务</span>
          </div>
        </template>
        <div class="quick-grid">
          <button type="button" class="quick-item" @click="router.push('/activity')">
            <span class="quick-name">浏览活动</span>
            <span class="quick-desc">查看已发布的活动并报名</span>
          </button>
          <button type="button" class="quick-item" @click="router.push('/student/recommend')">
            <span class="quick-name">推荐活动</span>
            <span class="quick-desc">按标签与专业年级匹配</span>
          </button>
          <button type="button" class="quick-item" @click="router.push('/student/activity')">
            <span class="quick-name">我的活动</span>
            <span class="quick-desc">查看报名状态与历史记录</span>
          </button>
          <button type="button" class="quick-item" @click="router.push('/student/schedule')">
            <span class="quick-name">我的课表</span>
            <span class="quick-desc">导入课表并检查时间冲突</span>
          </button>
          <button type="button" class="quick-item" @click="router.push('/student/tag')">
            <span class="quick-name">我的标签</span>
            <span class="quick-desc">维护兴趣与技能标签</span>
          </button>
        </div>
      </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh, Download, ArrowRight } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getDashboardStats, exportDashboardStats } from '@/api/dashboard'
import { getActivityStats, pageActivities } from '@/api/activity'
import { downloadExcel } from '@/utils/exportExcel'
import { downloadTimestamp } from '@/utils/datetime'
import { statusName, statusTagType } from '@/constants/activity'
import TrendChart from '@/components/charts/TrendChart.vue'
import BarList from '@/components/charts/BarList.vue'
import DonutChart from '@/components/charts/DonutChart.vue'
import HeatmapChart from '@/components/charts/HeatmapChart.vue'
import PageHeader from '@/components/PageHeader.vue'

const router = useRouter()
const userStore = useUserStore()
const isAdmin = computed(() => userStore.roles.includes('ADMIN'))
const isOwner = computed(() => userStore.roles.includes('ACTIVITY_OWNER'))
const canViewStats = computed(() => isAdmin.value || isOwner.value)

const greeting = computed(() => {
  const hour = new Date().getHours()
  const part = hour < 6 ? '夜深了' : hour < 12 ? '上午好' : hour < 18 ? '下午好' : '晚上好'
  const name = userStore.realName || userStore.userInfo?.username || ''
  return name ? `${part}，${name}` : part
})

const dashboardDescription = computed(() => {
  if (isAdmin.value) return '全院活动数据、待审核事项与业务入口汇总。统计口径均来自 MySQL 真实业务数据。'
  if (isOwner.value) return '本人创建活动的数据概览与待办汇总，仅统计你有权查看的活动。'
  return '查看与你相关的活动、报名和个人入口。'
})

const currentYear = new Date().getFullYear()
const year = ref(currentYear)
const yearOptions = computed(() =>
  Array.from({ length: 6 }, (_, index) => currentYear - index)
)

const loading = ref(false)
const exporting = ref(false)
const loadError = ref('')
const stats = ref(null)

// ---------- 管理员待办：待审核活动 ----------
const todoLoading = ref(false)
const todoError = ref('')
const todoPending = ref(null)
const todoRows = ref([])
const todoTotal = ref(0)

const todoPendingText = computed(() =>
  todoPending.value === null ? '—' : formatNumber(todoPending.value)
)

const generatedAt = computed(() => {
  const value = stats.value?.generatedAt
  return value ? String(value).replace('T', ' ').slice(0, 19) : ''
})

const kpis = computed(() => {
  const data = stats.value || {}
  return [
    {
      label: '活动总数',
      value: formatNumber(data.totalActivities),
      hint: '当前统计范围内的全部活动，含草稿/待审核/已取消'
    },
    {
      label: '已发布及之后',
      value: formatNumber(data.publishedActivities),
      hint: '已发布 / 进行中 / 已结束 / 已归档'
    },
    {
      label: '当前有效报名',
      value: formatNumber(data.currentRegistrations),
      hint: '报名状态为「已报名」且活动未取消的记录数'
    },
    {
      label: '去重参与学生',
      value: formatNumber(data.distinctValidStudents),
      hint: '已结束活动中有效参与的去重学生人数（不含已取消活动）'
    },
    {
      label: '历史报名记录',
      value: formatNumber(data.historicalRegistrations),
      hint: `含已取消 ${formatNumber(data.cancelledRegistrations)} · 待确认 ${formatNumber(
        data.pendingRegistrations
      )}`
    },
    {
      label: '已签到',
      value: formatNumber(data.checkedIn),
      hint: 'attendance 签到记录数，不等于报名数'
    },
    {
      label: '报名率',
      value: formatNumber(data.registrationRate, 1),
      percent: true,
      hint: `容量利用：有效报名 ÷ 未取消活动有限容量 ${formatNumber(data.limitedCapacity)}，不是转化率`
    },
    {
      label: '签到率',
      value: formatNumber(data.attendanceRate, 1),
      percent: true,
      hint: '已签到 ÷ 当前有效报名（不含已取消活动）'
    }
  ]
})

const activityTrend = computed(() =>
  (stats.value?.trend || []).map((item) => ({
    label: item.month,
    value: Number(item.activityCount) || 0
  }))
)

const registrationTrend = computed(() =>
  (stats.value?.trend || []).map((item) => ({
    label: item.month,
    value: Number(item.registrationCount) || 0
  }))
)

const checkInTrend = computed(() =>
  (stats.value?.trend || []).map((item) => ({
    label: item.month,
    value: Number(item.checkedInCount) || 0
  }))
)

const statusItems = computed(() =>
  (stats.value?.statusDistribution || []).map((item) => ({
    name: item.name,
    value: Number(item.value) || 0
  }))
)

const publishedTypeItems = computed(() =>
  (stats.value?.publishedTypeDistribution || []).map((item) => ({
    name: item.name,
    value: Number(item.value) || 0
  }))
)

const typeItems = computed(() =>
  (stats.value?.typeDistribution || []).map((item) => ({
    name: item.name,
    value: Number(item.registrationCount) || 0,
    extra: `活动 ${item.activityCount || 0} 个 · 签到 ${item.checkedInCount || 0} 人`
  }))
)

const skillItems = computed(() =>
  (stats.value?.skillTagDistribution || []).map((item) => ({
    name: item.name,
    value: Number(item.value) || 0
  }))
)

const interestItems = computed(() =>
  (stats.value?.interestRegistration || []).map((item) => ({
    name: item.name,
    value: Number(item.value) || 0
  }))
)

const interestTagRows = computed(() =>
  (stats.value?.interestTagAnalysis || []).map((item) => {
    const holders = Number(item.studentCount) || 0
    const participants = Number(item.participatingStudentCount) || 0
    return {
      name: item.name,
      studentCount: holders,
      participatingStudentCount: participants,
      registrationCount: Number(item.registrationCount) || 0,
      participationRate: holders > 0 ? Math.round((participants * 1000) / holders) / 10 : 0
    }
  })
)

const interestTagCountItems = computed(() =>
  (stats.value?.interestTagCountDistribution || []).map((item) => ({
    name: `${item.name} 个标签`,
    value: Number(item.value) || 0
  }))
)

const hotByRegistration = computed(() => stats.value?.hotByRegistration || [])
const hotByCheckIn = computed(() => stats.value?.hotByCheckIn || [])

const studentItems = computed(() =>
  (stats.value?.studentRanking || []).map((item) => ({
    name: item.name,
    value: Number(item.value) || 0,
    extra: [item.studentNo, item.majorName].filter(Boolean).join(' · ')
  }))
)

function withShare(items) {
  const list = (items || []).map((item) => ({
    name: item.name,
    value: Number(item.value) || 0
  }))
  const total = list.reduce((sum, item) => sum + item.value, 0)
  return list.map((item) => ({
    ...item,
    extra: total > 0 ? `占比 ${Math.round((item.value * 1000) / total) / 10}%` : ''
  }))
}

const majorItems = computed(() => withShare(stats.value?.majorParticipation))
const gradeItems = computed(() => withShare(stats.value?.gradeParticipation))
const classItems = computed(() => withShare(stats.value?.classParticipation))

const heatmapItems = computed(() =>
  (stats.value?.heatmap || []).map((item) => ({
    weekday: Number(item.weekday),
    slot: Number(item.slot),
    value: Number(item.value) || 0
  }))
)

function formatNumber(value, digits = 0) {
  const number = Number(value ?? 0)
  if (!Number.isFinite(number)) return '0'
  if (digits > 0) return number.toFixed(digits)
  return number.toLocaleString('zh-CN')
}

function formatTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 19)
}

/** 审核通过/驳回后返回首页会重新挂载本组件，onMounted 会重新请求待办 */
async function loadTodo() {
  if (!isAdmin.value) return
  todoLoading.value = true
  todoError.value = ''
  const [statsResult, listResult] = await Promise.allSettled([
    getActivityStats(),
    pageActivities({ pageNum: 1, pageSize: 10, status: 1 })
  ])

  if (statsResult.status === 'fulfilled') {
    todoPending.value = Number(statsResult.value?.pending ?? 0)
  } else {
    todoPending.value = null
    todoError.value = statsResult.reason?.message || '待审核数量加载失败'
  }

  if (listResult.status === 'fulfilled') {
    const page = listResult.value || {}
    const rows = Array.isArray(page.rows) ? page.rows : []
    todoTotal.value = Number(page.total ?? rows.length)
    // 现有列表接口只支持最新优先/热度排序；在返回的最近 10 条内
    // 按创建时间从早到晚展示，优先呈现较早进入待审核队列的活动。
    todoRows.value = [...rows].sort((a, b) => {
      const timeCompare = String(a.createTime || '').localeCompare(String(b.createTime || ''))
      if (timeCompare !== 0) return timeCompare
      return Number(a.id || 0) - Number(b.id || 0)
    })
  } else {
    todoRows.value = []
    todoTotal.value = 0
    if (!todoError.value) {
      todoError.value = listResult.reason?.message || '待审核列表加载失败'
    }
  }
  todoLoading.value = false
}

function goPendingAuditList() {
  router.push({ path: '/activity', query: { status: 1 } })
}

function goAudit(row) {
  if (!row || row.id == null) return
  router.push(`/activity/detail/${row.id}?action=audit`)
}

async function loadStats() {
  if (!canViewStats.value) return
  loading.value = true
  loadError.value = ''
  try {
    stats.value = await getDashboardStats({ year: year.value })
  } catch (e) {
    loadError.value = e?.message || '请稍后重试'
  } finally {
    loading.value = false
  }
}

async function handleExportStats() {
  if (!canViewStats.value) return
  exporting.value = true
  try {
    const result = await exportDashboardStats({ year: year.value })
    if (await downloadExcel(result, `活动统计_${year.value}_${downloadTimestamp()}.xlsx`)) {
      ElMessage.success('统计导出成功')
    }
  } catch (e) {
    // 网络错误已由请求拦截器提示
  } finally {
    exporting.value = false
  }
}

onMounted(() => {
  loadStats()
  loadTodo()
})
</script>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.welcome-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.welcome-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.year-select {
  width: 110px;
}
.welcome p {
  margin: 4px 0;
}
.load-error {
  margin-bottom: 0;
}
.todo-card {
  border-left: 3px solid var(--el-color-primary);
}
.todo-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.todo-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.todo-subtitle {
  margin-left: 10px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.todo-body {
  display: flex;
  align-items: stretch;
  gap: 16px;
  flex-wrap: wrap;
}
.todo-count {
  width: 220px;
  flex-shrink: 0;
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  background: var(--el-color-primary-light-9);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: border-color 0.2s, box-shadow 0.2s;
}
.todo-count:hover,
.todo-count:focus {
  border-color: var(--el-color-primary);
  box-shadow: 0 2px 8px rgba(31, 111, 235, 0.12);
  outline: none;
}
.todo-count-value {
  color: var(--el-color-primary);
  font-size: 32px;
  font-weight: 600;
  line-height: 1.1;
}
.todo-count-label {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
}
.todo-count-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.todo-count-link {
  margin-top: 8px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--el-color-primary);
  font-size: 12px;
}
.todo-list {
  flex: 1;
  min-width: 320px;
}
.todo-list-hint {
  margin-bottom: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.todo-error {
  margin-bottom: 8px;
}
.todo-table :deep(.el-table__row) {
  cursor: pointer;
}
.todo-muted {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.stats-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.kpi-row {
  margin-bottom: 0;
}
.kpi-card {
  margin-bottom: 10px;
  text-align: center;
}
.kpi-value {
  color: var(--el-color-primary);
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
}
.kpi-suffix {
  margin-left: 2px;
  font-size: 14px;
  font-weight: 500;
}
.kpi-label {
  margin-top: 4px;
  color: var(--el-text-color-primary);
  font-size: 13px;
}
.kpi-hint {
  margin-top: 2px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.4;
}
.scope-card {
  border: 1px solid var(--app-border);
  border-radius: 12px;
  background: #fafbfc;
  padding: 0 14px;
}
.scope-card :deep(.el-collapse-item__header) {
  background: transparent;
  border-bottom: none;
  color: var(--app-text);
  font-size: 13px;
  font-weight: 600;
  height: 46px;
}
.scope-card :deep(.el-collapse-item__wrap) {
  background: transparent;
  border-bottom: none;
}
.scope-card :deep(.el-collapse-item__content) {
  padding-bottom: 14px;
}
.quick-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
}
.quick-item {
  text-align: left;
  padding: 16px;
  border: 1px solid var(--app-border);
  border-radius: 10px;
  background: #fff;
  cursor: pointer;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}
.quick-item:hover {
  border-color: var(--brand-500);
  box-shadow: 0 4px 14px rgba(24, 52, 39, 0.06);
}
.quick-name {
  display: block;
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
}
.quick-desc {
  display: block;
  margin-top: 4px;
  color: var(--app-text-muted);
  font-size: 12px;
}
.scope-title {
  margin-bottom: 6px;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
}
.scope-list {
  margin: 0;
  padding-left: 18px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 1.8;
}
.chart-row {
  margin-bottom: 0;
}
.rank-card {
  height: 100%;
}
.rank-header {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.rank-title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.rank-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.no-permission {
  padding: 24px 0;
}
</style>
