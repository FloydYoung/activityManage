<template>
  <div v-loading="loading" class="archive-page">
    <PageHeader
      title="学生账号与学籍"
      description="核对账号及学籍归属。"
      back
      @back="goBack"
    />

    <el-alert
      v-if="loadError"
      type="error"
      show-icon
      :closable="false"
      class="section"
      :title="loadError"
    >
      <el-button size="small" @click="loadProfile">重新加载</el-button>
    </el-alert>

    <template v-if="profile && !loadError">
      <!-- 顶部：身份摘要 -->
      <el-card class="section identity-card">
        <div class="identity">
          <div class="avatar">{{ avatarText }}</div>
          <div class="identity-main">
            <div class="identity-name">
              {{ basic.realName || '未填写姓名' }}
              <el-tag :type="basic.userStatus === 1 ? 'success' : 'info'" size="small">
                {{ basic.userStatusName || '状态未知' }}
              </el-tag>
              <el-tag v-if="account.mustChangePassword" type="warning" size="small">待首次改密</el-tag>
            </div>
            <div class="identity-meta">
              <span>学号：{{ basic.studentNo || '—' }}</span>
              <span>账号：{{ account.username || '—' }}</span>
              <span>{{ basic.majorName || '—' }} / {{ basic.gradeName || '—' }} / {{ basic.className || '—' }}</span>
            </div>
          </div>
        </div>
      </el-card>

      <!-- 基本信息 + 账号与学籍 -->
      <el-row :gutter="12" class="section">
        <el-col :xs="24" :md="12">
          <el-card class="fill-card">
            <template #header><span class="card-title">基本信息</span></template>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="学号">{{ basic.studentNo || '—' }}</el-descriptions-item>
              <el-descriptions-item label="姓名">{{ basic.realName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="手机号">{{ basic.phone || '未填写' }}</el-descriptions-item>
              <el-descriptions-item label="所属学院">{{ basic.collegeName || '未分配' }}</el-descriptions-item>
              <el-descriptions-item label="所属系">{{ basic.departmentName || (basic.collegeId ? '学院直属' : '—') }}</el-descriptions-item>
              <el-descriptions-item label="专业">{{ basic.majorName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="年级">{{ basic.gradeName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="班级">{{ basic.className || '—' }}</el-descriptions-item>
              <el-descriptions-item label="账号状态">
                <el-tag :type="basic.userStatus === 1 ? 'success' : 'info'" size="small">
                  {{ basic.userStatusName || '未知' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="账号创建时间">{{ formatTime(basic.userCreateTime) }}</el-descriptions-item>
            </el-descriptions>
          </el-card>
        </el-col>
        <el-col :xs="24" :md="12">
          <el-card class="fill-card">
            <template #header><span class="card-title">账号与学籍</span></template>
            <el-alert
              v-if="account.anomalies && account.anomalies.length"
              type="warning"
              show-icon
              :closable="false"
              class="anomaly-alert"
              :title="'发现关联异常：' + account.anomalies.join('；')"
            />
            <el-descriptions :column="1" border size="small">
              <el-descriptions-item label="登录账号">{{ account.username || '—' }}</el-descriptions-item>
              <el-descriptions-item label="账号角色">
                <el-tag
                  v-for="name in account.roleNames"
                  :key="name"
                  size="small"
                  class="tag-gap"
                >{{ name }}</el-tag>
                <span v-if="!account.roleNames || !account.roleNames.length">无角色</span>
              </el-descriptions-item>
              <el-descriptions-item label="学生角色">
                <el-tag :type="account.studentRole ? 'success' : 'danger'" size="small">
                  {{ account.studentRole ? '已关联 STUDENT 角色' : '缺少 STUDENT 角色' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="账号启用状态">
                <el-tag :type="account.userStatus === 1 ? 'success' : 'info'" size="small">
                  {{ account.userStatus === 1 ? '启用' : '停用' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="首次改密状态">
                <el-tag :type="account.mustChangePassword ? 'warning' : 'success'" size="small">
                  {{ account.mustChangePassword ? '需要修改初始密码' : '无需强制改密' }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="学号与账号一致性">
                <el-tag :type="account.usernameMatchesStudentNo ? 'success' : 'danger'" size="small">
                  {{ account.usernameMatchesStudentNo ? '一致' : '不一致' }}
                </el-tag>
              </el-descriptions-item>
            </el-descriptions>
          </el-card>
        </el-col>
      </el-row>

      <template v-if="profile.activities">
      <!-- 兴趣与技能 + 课程安排 -->
      <el-row :gutter="12" class="section">
        <el-col :xs="24" :md="10">
          <el-card class="fill-card">
            <template #header><span class="card-title">兴趣与技能</span></template>
            <div class="tag-block">
              <div class="tag-label">兴趣标签</div>
              <div v-if="tags.interestTags && tags.interestTags.length" class="tag-list">
                <el-tag v-for="tag in tags.interestTags" :key="tag.id" type="primary" effect="plain">{{ tag.categoryName ? tag.categoryName + ' · ' : '' }}{{ tag.tagName }}</el-tag>
              </div>
              <el-empty v-else description="暂无兴趣标签" :image-size="56" />
            </div>
            <el-divider />
            <div class="tag-block">
              <div class="tag-label">技能标签</div>
              <div v-if="tags.skillTags && tags.skillTags.length" class="tag-list">
                <el-tag v-for="tag in tags.skillTags" :key="tag.id" type="success" effect="plain">{{ tag.categoryName ? tag.categoryName + ' · ' : '' }}{{ tag.tagName }}</el-tag>
              </div>
              <el-empty v-else description="暂无技能标签" :image-size="56" />
            </div>
          </el-card>
        </el-col>
        <el-col :xs="24" :md="14">
          <el-card class="fill-card">
            <template #header>
              <div class="card-header">
                <span class="card-title">课程安排</span>
                <span v-if="schedule.imported" class="card-sub">
                  最近导入：{{ formatTime(schedule.importedAt) }}，共 {{ schedule.courseCount }} 门课程
                </span>
              </div>
            </template>
            <el-alert
              v-if="!schedule.imported"
              type="info"
              show-icon
              :closable="false"
              title="该学生尚未导入课表"
            />
            <el-alert
              v-else-if="!schedule.courses || !schedule.courses.length"
              type="warning"
              show-icon
              :closable="false"
              title="已导入课表，但未解析出有效课程"
            />
            <el-table v-else :data="schedule.courses" border size="small" max-height="320">
              <el-table-column label="星期" width="70" align="center">
                <template #default="{ row }">{{ weekdayText(row.weekday) }}</template>
              </el-table-column>
              <el-table-column label="节次" width="80" align="center">
                <template #default="{ row }">{{ row.startSection }}-{{ row.endSection }}</template>
              </el-table-column>
              <el-table-column prop="courseName" label="课程" min-width="130" show-overflow-tooltip />
              <el-table-column prop="teacherName" label="教师" width="90" show-overflow-tooltip />
              <el-table-column label="周次" width="110" align="center">
                <template #default="{ row }">{{ weekText(row) }}</template>
              </el-table-column>
              <el-table-column prop="classroom" label="地点" min-width="100" show-overflow-tooltip />
            </el-table>
          </el-card>
        </el-col>
      </el-row>

      <!-- 成长画像 -->
      <el-card class="section">
        <template #header>
          <div class="card-header">
            <span class="card-title">成长画像</span>
            <span class="card-sub">统计年度 {{ growth.year }}，口径与现有成长画像接口一致</span>
          </div>
        </template>
        <div class="growth-disclaimer">
          成长画像由真实活动报名、签到等参与数据计算，是参与情况的统计代理，不等同于学生真实能力测评；
          无有效数据的维度不按 0 分计算。
        </div>
        <el-alert
          v-if="growth.dataStatus === 'EMPTY'"
          type="info"
          show-icon
          :closable="false"
          title="暂无足够的活动参与数据，成长画像不生成任何维度得分（不按 0 分计算）"
        />
        <el-alert
          v-else-if="growth.dataStatus === 'PARTIAL'"
          type="warning"
          show-icon
          :closable="false"
          title="部分维度数据不足，未按 0 分计算；下方仅展示已有有效数据的维度"
          class="growth-alert"
        />
        <div class="growth-body">
          <div class="radar-wrap">
            <svg v-if="radar" :viewBox="`0 0 ${radar.size} ${radar.size}`" class="radar" role="img" aria-label="六维成长画像雷达图">
              <polygon
                v-for="(ring, idx) in radar.grid"
                :key="'ring' + idx"
                :points="ring"
                class="radar-grid"
              />
              <line
                v-for="(axis, idx) in radar.axes"
                :key="'axis' + idx"
                :x1="radar.center"
                :y1="radar.center"
                :x2="axis[0]"
                :y2="axis[1]"
                class="radar-axis"
              />
              <polygon v-if="radar.polygon" :points="radar.polygon" class="radar-area" />
              <polyline v-else-if="radar.line" :points="radar.line" class="radar-line" />
              <circle
                v-for="node in radar.nodes.filter((n) => n.point)"
                :key="node.code"
                :cx="node.point[0]"
                :cy="node.point[1]"
                r="3.5"
                class="radar-dot"
              />
              <text
                v-for="label in radar.labels"
                :key="label.name"
                :x="label.x"
                :y="label.y"
                :text-anchor="label.anchor"
                class="radar-label"
              >{{ label.name }}</text>
            </svg>
            <div v-else class="radar-empty">暂无可绘制的维度</div>
            <div class="radar-note">
              仅绘制有有效得分的维度；数据不足的维度不会按 0 分补点。
            </div>
          </div>
          <div class="dimension-list">
            <div v-for="dim in growth.dimensions" :key="dim.code" class="dimension-item">
              <div class="dimension-head">
                <span class="dimension-name">{{ dim.name }}</span>
                <span v-if="dim.available && dim.score !== null" class="dimension-score">{{ dim.score }} 分</span>
                <span v-else class="dimension-empty">暂无足够数据</span>
              </div>
              <div v-if="gradeScoreOf(dim.code) !== null" class="grade-score">
                年级平均 {{ gradeScoreOf(dim.code) }} 分
              </div>
              <div v-if="dim.available && dim.indicators && dim.indicators.length" class="indicators">
                <span v-for="indicator in dim.indicators" :key="indicator.name" class="indicator">
                  {{ indicator.name }}：{{ indicator.value }}（目标 {{ indicator.target }}）
                </span>
              </div>
              <div v-if="dim.note" class="dimension-note">{{ dim.note }}</div>
            </div>
          </div>
        </div>
      </el-card>

      <!-- 活动参与记录 -->
      <el-card class="section">
        <template #header>
          <div class="card-header">
            <span class="card-title">活动参与记录</span>
            <span class="card-sub">报名状态与签到状态分开展示；仅报名未签到不计为实际参与</span>
          </div>
        </template>
        <div class="filter-bar">
          <el-select v-model="activityQuery.activityTypeId" placeholder="全部活动类型" clearable style="width:170px" @change="handleActivityFilter">
            <el-option v-for="type in activityTypes" :key="type.id" :label="type.typeName" :value="type.id" />
          </el-select>
          <el-select v-model="activityQuery.activityStatus" placeholder="全部活动状态" clearable style="width:150px" @change="handleActivityFilter">
            <el-option v-for="item in activityStatusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="activityQuery.status" placeholder="全部报名状态" clearable style="width:150px" @change="handleActivityFilter">
            <el-option label="已报名" :value="1" />
            <el-option label="待确认" :value="2" />
            <el-option label="已取消" :value="0" />
          </el-select>
          <el-button :icon="Refresh" @click="resetActivityFilter">重置</el-button>
        </div>
        <el-alert
          v-if="activityError"
          type="error"
          show-icon
          :closable="false"
          :title="activityError"
          class="inline-error"
        />
        <el-table v-loading="activityLoading" :data="activities.rows" border size="small">
          <el-table-column prop="activityName" label="活动名称" min-width="180" show-overflow-tooltip />
          <el-table-column prop="activityTypeName" label="活动类型" width="120" show-overflow-tooltip />
          <el-table-column label="活动时间" width="190">
            <template #default="{ row }">
              <div>{{ formatTime(row.startTime) }}</div>
              <div class="muted">至 {{ formatTime(row.endTime) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="活动状态" width="100" align="center">
            <template #default="{ row }">{{ row.activityStatusName || '—' }}</template>
          </el-table-column>
          <el-table-column label="报名状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="registrationTagType(row.registrationStatus)" size="small">
                {{ row.registrationStatusName || '—' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="签到状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.attendanceStatus" type="success" size="small">已签到</el-tag>
              <el-tag v-else type="info" size="small">未签到</el-tag>
              <div v-if="row.checkTime" class="muted">{{ formatTime(row.checkTime) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="评价状态" width="120" align="center">
            <template #default="{ row }">
              <el-tag v-if="row.evaluationStatus" type="success" size="small">已评价 {{ row.rating }} 分</el-tag>
              <span v-else class="muted">未评价</span>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!activityLoading && !activities.rows.length" description="暂无活动参与记录" :image-size="64" />
        <div class="pagination">
          <el-pagination
            v-model:current-page="activityQuery.pageNum"
            v-model:page-size="activityQuery.pageSize"
            :total="activities.total"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @size-change="loadActivities"
            @current-change="loadActivities"
          />
        </div>
      </el-card>

      <!-- 评价记录 -->
      <el-card class="section">
        <template #header>
          <div class="card-header">
            <span class="card-title">评价记录</span>
            <span class="card-sub">只展示该学生真实提交的评价</span>
          </div>
        </template>
        <el-alert
          v-if="evaluationError"
          type="error"
          show-icon
          :closable="false"
          :title="evaluationError"
          class="inline-error"
        />
        <el-table v-loading="evaluationLoading" :data="evaluations.rows" border size="small">
          <el-table-column prop="activityName" label="活动名称" min-width="200" show-overflow-tooltip />
          <el-table-column label="评价时间" width="170">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="评分" width="110" align="center">
            <template #default="{ row }">{{ row.rating }} 分</template>
          </el-table-column>
          <el-table-column prop="content" label="评价内容" min-width="240" show-overflow-tooltip>
            <template #default="{ row }">{{ row.content || '未填写文字评价' }}</template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!evaluationLoading && !evaluations.rows.length" description="暂无评价记录" :image-size="64" />
        <div class="pagination">
          <el-pagination
            v-model:current-page="evaluationQuery.pageNum"
            v-model:page-size="evaluationQuery.pageSize"
            :total="evaluations.total"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @size-change="loadEvaluations"
            @current-change="loadEvaluations"
          />
        </div>
      </el-card>
      </template>
    </template>
  </div>
</template>

<script setup>
import PageHeader from '@/components/PageHeader.vue'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import {
  getStudentArchive,
  pageStudentArchiveActivities,
  pageStudentArchiveEvaluations
} from '@/api/studentArchive'
import { pageActivityTypes } from '@/api/activity'

const route = useRoute()
const router = useRouter()
const studentId = route.params.id

const loading = ref(false)
const loadError = ref('')
const profile = ref(null)

const basic = computed(() => profile.value?.basic || {})
const account = computed(() => profile.value?.account || {})
const tags = computed(() => profile.value?.tags || { interestTags: [], skillTags: [] })
const schedule = computed(() => profile.value?.schedule || { imported: false, courses: [] })
const growth = computed(() => profile.value?.growth || { dimensions: [], gradeAverage: null })
const activities = reactive({ total: 0, rows: [] })
const evaluations = reactive({ total: 0, rows: [] })

const activityTypes = ref([])
const activityLoading = ref(false)
const activityError = ref('')
const evaluationLoading = ref(false)
const evaluationError = ref('')
const activityQuery = reactive({ pageNum: 1, pageSize: 10, activityTypeId: null, activityStatus: null, status: null })
const evaluationQuery = reactive({ pageNum: 1, pageSize: 10 })

const activityStatusOptions = [
  { value: 0, label: '草稿' },
  { value: 1, label: '待审核' },
  { value: 2, label: '已发布' },
  { value: 3, label: '进行中' },
  { value: 4, label: '已结束' },
  { value: 5, label: '已取消' },
  { value: 6, label: '已归档' }
]

const avatarText = computed(() => {
  const name = basic.value.realName || basic.value.studentNo || ''
  return name ? name.slice(-2) : '?'
})

async function loadProfile() {
  loading.value = true
  loadError.value = ''
  try {
    const data = await getStudentArchive(studentId)
    profile.value = data
    activities.total = data.activities?.total || 0
    activities.rows = data.activities?.rows || []
    evaluations.total = data.evaluations?.total || 0
    evaluations.rows = data.evaluations?.rows || []
  } catch (e) {
    loadError.value = e?.message || '学生档案加载失败'
    profile.value = null
  } finally {
    loading.value = false
  }
}

async function loadActivityTypes() {
  try {
    const data = await pageActivityTypes({ pageNum: 1, pageSize: 100 })
    activityTypes.value = data.rows || []
  } catch (e) {
    activityTypes.value = []
  }
}

async function loadActivities() {
  activityLoading.value = true
  activityError.value = ''
  try {
    const data = await pageStudentArchiveActivities(studentId, activityQuery)
    activities.total = data.total
    activities.rows = data.rows
  } catch (e) {
    activityError.value = e?.message || '活动记录加载失败'
  } finally {
    activityLoading.value = false
  }
}

async function loadEvaluations() {
  evaluationLoading.value = true
  evaluationError.value = ''
  try {
    const data = await pageStudentArchiveEvaluations(studentId, evaluationQuery)
    evaluations.total = data.total
    evaluations.rows = data.rows
  } catch (e) {
    evaluationError.value = e?.message || '评价记录加载失败'
  } finally {
    evaluationLoading.value = false
  }
}

function handleActivityFilter() {
  activityQuery.pageNum = 1
  loadActivities()
}

function resetActivityFilter() {
  activityQuery.activityTypeId = null
  activityQuery.activityStatus = null
  activityQuery.status = null
  activityQuery.pageNum = 1
  loadActivities()
}

function goBack() {
  router.push('/system/student')
}

// ---------- 展示辅助 ----------

function formatTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 19)
}

function weekdayText(day) {
  return ['', '周一', '周二', '周三', '周四', '周五', '周六', '周日'][day] || '—'
}

function weekText(row) {
  const range = row.startWeek && row.endWeek ? `${row.startWeek}-${row.endWeek} 周` : '—'
  if (row.weekType === 1) return range + '（单周）'
  if (row.weekType === 2) return range + '（双周）'
  return range
}

function registrationTagType(status) {
  if (status === 1) return 'success'
  if (status === 2) return 'warning'
  return 'info'
}

function gradeScoreOf(code) {
  const avg = growth.value?.gradeAverage
  if (!avg || !avg.available || !avg.dimensions) return null
  const item = avg.dimensions.find((d) => d.code === code)
  return item && item.score !== null && item.score !== undefined ? item.score : null
}

// ---------- 雷达图（纯 SVG，仅绘制有效得分） ----------

const radar = computed(() => {
  const dims = growth.value?.dimensions || []
  const n = dims.length
  if (!n) return null
  const size = 320
  const center = 160
  const radius = 100
  const angle = (i) => ((-90 + (i * 360) / n) * Math.PI) / 180
  const point = (i, ratio) => [
    center + Math.cos(angle(i)) * radius * ratio,
    center + Math.sin(angle(i)) * radius * ratio
  ]

  const levels = [0.2, 0.4, 0.6, 0.8, 1]
  const grid = levels.map((level) =>
    dims.map((_, i) => point(i, level).map((v) => v.toFixed(1)).join(',')).join(' ')
  )
  const axes = dims.map((_, i) => point(i, 1).map((v) => v.toFixed(1)))

  const nodes = dims.map((dim, i) => {
    const hasScore = dim.available && dim.score !== null && dim.score !== undefined
    const ratio = hasScore ? Math.max(0, Math.min(100, Number(dim.score))) / 100 : 0
    return {
      ...dim,
      point: hasScore ? point(i, ratio) : null
    }
  })
  const scored = nodes.filter((node) => node.point)
  const allScored = scored.length === n && n >= 3
  const toPoints = (list) => list.map((node) => node.point.map((v) => v.toFixed(1)).join(',')).join(' ')

  const labels = dims.map((dim, i) => {
    const [x, y] = point(i, 1.28)
    const anchor = x < center - 8 ? 'end' : x > center + 8 ? 'start' : 'middle'
    return { name: dim.name, x: x.toFixed(1), y: y.toFixed(1), anchor }
  })

  return {
    size,
    center,
    grid,
    axes,
    nodes,
    labels,
    polygon: allScored ? toPoints(scored) : '',
    line: !allScored && scored.length >= 2 ? toPoints(scored) : ''
  }
})

onMounted(() => {
  loadProfile()
  loadActivityTypes()
})
</script>

<style scoped>
.archive-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.section {
  margin-top: 0;
}
.identity-card {
  padding: 4px 0;
}
.identity {
  display: flex;
  align-items: center;
  gap: 16px;
}
.avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: var(--brand-600);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: 600;
  flex-shrink: 0;
}
.identity-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
  flex-wrap: wrap;
}
.identity-meta {
  margin-top: 8px;
  display: flex;
  gap: 18px;
  flex-wrap: wrap;
  color: #606266;
  font-size: 13px;
}
.card-title {
  font-weight: 600;
  color: #303133;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}
.card-sub {
  color: #909399;
  font-size: 12px;
}
.fill-card {
  height: 100%;
}
.anomaly-alert {
  margin-bottom: 12px;
}
.tag-block {
  min-height: 70px;
}
.tag-label {
  font-weight: 600;
  color: #606266;
  margin-bottom: 10px;
}
.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.tag-gap {
  margin-right: 6px;
}
.pagination {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}
.filter-bar {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}
.inline-error {
  margin-bottom: 10px;
}
.muted {
  color: #909399;
  font-size: 12px;
}
.growth-alert {
  margin-bottom: 12px;
}
.growth-disclaimer {
  margin-bottom: 12px;
  padding: 8px 12px;
  border-radius: 4px;
  background: #f4f6fa;
  color: #606266;
  font-size: 12px;
  line-height: 1.7;
}
.growth-body {
  display: flex;
  gap: 24px;
  flex-wrap: wrap;
}
.radar-wrap {
  width: 340px;
  flex-shrink: 0;
}
.radar {
  width: 100%;
  height: auto;
}
.radar-grid {
  fill: none;
  stroke: #dcdfe6;
  stroke-width: 1;
}
.radar-axis {
  stroke: #e4e7ed;
  stroke-width: 1;
}
.radar-area {
  fill: rgba(31, 111, 235, 0.18);
  stroke: var(--brand-500);
  stroke-width: 2;
}
.radar-line {
  fill: none;
  stroke: var(--brand-500);
  stroke-width: 2;
  stroke-dasharray: 4 3;
}
.radar-dot {
  fill: var(--brand-500);
  stroke: #fff;
  stroke-width: 1.5;
}
.radar-label {
  font-size: 12px;
  fill: #606266;
}
.radar-empty {
  height: 260px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #909399;
}
.radar-note {
  color: #909399;
  font-size: 12px;
  line-height: 1.6;
  margin-top: 4px;
}
.dimension-list {
  flex: 1;
  min-width: 260px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.dimension-item {
  border-bottom: 1px dashed #ebeef5;
  padding-bottom: 10px;
}
.dimension-item:last-child {
  border-bottom: none;
}
.dimension-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.dimension-name {
  font-weight: 600;
  color: #303133;
}
.dimension-score {
  color: var(--brand-700);
  font-weight: 600;
}
.dimension-empty {
  color: #c0c4cc;
  font-size: 13px;
}
.grade-score {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
}
.indicators {
  margin-top: 6px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
}
.indicator {
  color: #606266;
  font-size: 12px;
}
.dimension-note {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
  line-height: 1.6;
}
</style>
