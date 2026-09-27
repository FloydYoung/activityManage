<template>
  <div v-loading="loading">
    <template v-if="ready">
      <!-- 基本信息 -->
      <el-card class="section">
        <template #header>
          <div class="header">
            <span>活动详情</span>
            <el-tag :type="statusTagType(detail.status)" style="margin-left:12px">{{ statusName(detail.status) }}</el-tag>
          </div>
        </template>

        <el-descriptions :column="2" border>
          <el-descriptions-item label="活动名称">{{ detail.activityName }}</el-descriptions-item>
          <el-descriptions-item label="活动类型">{{ detail.typeName }}</el-descriptions-item>
          <el-descriptions-item label="负责人">{{ detail.creatorName }}</el-descriptions-item>
          <el-descriptions-item label="最大人数">{{ detail.maxParticipants === 0 ? '不限制' : detail.maxParticipants }}</el-descriptions-item>
          <el-descriptions-item label="活动时间">{{ detail.startTime }} 至 {{ detail.endTime }}</el-descriptions-item>
          <el-descriptions-item label="报名时间">{{ detail.signupStartTime }} 至 {{ detail.signupEndTime }}</el-descriptions-item>
          <el-descriptions-item label="活动地点">{{ detail.location || '—' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createTime }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.status === ACTIVITY_STATUS.CANCELLED" label="取消原因" :span="2">{{ detail.cancelReason }}</el-descriptions-item>
          <el-descriptions-item label="活动简介" :span="2">{{ detail.description || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div class="actions">
          <el-button @click="back">返回</el-button>
          <el-button v-if="canWrite && editable" type="primary" @click="openEdit">编辑</el-button>
          <el-button v-if="canWrite && isDraft" type="primary" @click="openConditions">条件配置</el-button>
          <el-button v-if="canWrite && isDraft" type="success" :loading="acting" @click="handleSubmit">提交审核</el-button>
          <el-button v-if="canWrite && isDraft" type="danger" @click="handleDelete">删除</el-button>
          <el-button v-if="isAdmin && isPending" type="warning" @click="openAudit">审核</el-button>
          <el-button v-if="canWrite && isPublishedOrInProgress" type="danger" @click="openCancel">取消活动</el-button>
        </div>
      </el-card>

      <!-- 报名条件 -->
      <el-card class="section" header="报名条件">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="专业">{{ conditionText.major.join('、') || '不限制' }}</el-descriptions-item>
          <el-descriptions-item label="年级">{{ conditionText.grade.join('、') || '不限制' }}</el-descriptions-item>
          <el-descriptions-item label="班级">{{ conditionText.cls.join('、') || '不限制' }}</el-descriptions-item>
          <el-descriptions-item label="技能">{{ conditionText.skill.join('、') || '不限制' }}</el-descriptions-item>
        </el-descriptions>
      </el-card>

      <!-- 报名（学生） -->
      <el-card v-if="isStudent" class="section" header="活动报名">
        <!-- 冲突预检：仅对未报名的学生提示（已报名时该提示无意义） -->
        <template v-if="myRegistration.status !== 1 && conflictCheck">
          <el-alert
            v-if="conflictCheck.conflicts && conflictCheck.conflicts.length"
            class="conflict-alert"
            type="warning"
            title="该活动与你的以下安排存在时间冲突，报名将被拒绝"
            show-icon
            :closable="false"
          >
            <div v-for="(c, idx) in conflictCheck.conflicts" :key="idx" class="conflict-item">
              <el-tag size="small" :type="c.type === 'COURSE' ? 'warning' : 'danger'">
                {{ c.type === 'COURSE' ? '课程' : '已报名活动' }}
              </el-tag>
              <span class="conflict-name">{{ c.name }}</span>
              <span class="conflict-detail">{{ c.detail }}</span>
            </div>
            <div v-if="!conflictCheck.hasSchedule" class="sub-text">注：你尚未导入课表，此处仅检测已报名活动冲突。</div>
          </el-alert>
          <el-alert
            v-else-if="conflictCheck.hasSchedule"
            class="conflict-alert"
            type="success"
            title="未检测到时间冲突"
            show-icon
            :closable="false"
          />
          <el-alert
            v-else
            class="conflict-alert"
            type="info"
            title="你尚未导入课表，无法检测课程冲突"
            description="可在「活动管理 → 我的课表」导入教务系统课表后再报名。"
            show-icon
            :closable="false"
          />
        </template>
        <template v-if="myRegistration.status === 1">
          <el-tag type="success">已报名</el-tag>
          <div v-if="myRegistration.registerTime" class="sub-text">报名时间：{{ myRegistration.registerTime }}</div>
          <div class="sub-text" style="margin-top:8px">
            <el-button type="danger" plain :loading="acting" @click="handleCancelRegistration">取消报名</el-button>
          </div>
        </template>
        <template v-else-if="myRegistration.status === 0">
          <el-tag type="info">已取消</el-tag>
          <div v-if="myRegistration.cancelTime" class="sub-text">取消时间：{{ myRegistration.cancelTime }}</div>
          <div class="sub-text" style="margin-top:8px">
            <el-button type="primary" :loading="acting" @click="handleRegister">重新报名</el-button>
          </div>
        </template>
        <template v-else>
          <el-button type="primary" :loading="acting" @click="handleRegister">立即报名</el-button>
        </template>
      </el-card>

      <!-- 签到状态（学生，只读）：签到由活动负责人现场代为办理 -->
      <el-card v-if="isStudent" class="section" header="签到状态">
        <template v-if="myAttendance.signed">
          <el-tag type="success">已签到</el-tag>
          <div v-if="myAttendance.checkTime" class="sub-text">签到时间：{{ myAttendance.checkTime }}</div>
        </template>
        <template v-else>
          <div class="sub-text">尚未签到。签到由活动负责人现场统一办理，无需本人操作。</div>
        </template>
      </el-card>

      <!-- 评价（学生） -->
      <el-card v-if="isStudent" class="section" header="活动评价">
        <template v-if="myEvaluation.evaluated">
          <el-rate :model-value="myEvaluation.rating" disabled />
          <div v-if="myEvaluation.content" class="sub-text">评价内容：{{ myEvaluation.content }}</div>
          <div v-if="myEvaluation.createTime" class="sub-text">评价时间：{{ myEvaluation.createTime }}</div>
        </template>
        <template v-else>
          <div class="rate-row">
            <span class="rate-label">评分：</span>
            <el-rate v-model="evaForm.rating" />
          </div>
          <el-input
            v-model="evaForm.content"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="评价内容（可选，最多500字）"
          />
          <div class="actions">
            <el-button type="primary" :loading="evaSubmitting" @click="handleSubmitEvaluation">提交评价</el-button>
          </div>
        </template>
      </el-card>

      <!-- 报名管理（管理员/活动负责人） -->
      <el-card v-if="canWrite" class="section">
        <template #header>
          <div class="header"><span>报名管理</span></div>
        </template>
        <el-table v-loading="regLoading" :data="regRows" border stripe>
          <el-table-column prop="studentName" label="姓名" width="100" align="center" />
          <el-table-column prop="studentNo" label="学号" width="130" align="center" />
          <el-table-column prop="className" label="班级" min-width="120" show-overflow-tooltip />
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '已报名' : '已取消' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="registerTime" label="报名时间" width="160" align="center" />
          <el-table-column prop="cancelTime" label="取消时间" width="160" align="center" />
        </el-table>
        <div class="pagination">
          <el-pagination
            v-model:current-page="regQuery.pageNum"
            v-model:page-size="regQuery.pageSize"
            :total="regTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next, jumper"
            @size-change="loadRegistrations"
            @current-change="loadRegistrations"
          />
        </div>
      </el-card>

      <!-- 签到管理（管理员/活动负责人）：搜索已报名学生 + 代签到 -->
      <el-card v-if="canWrite" class="section">
        <template #header>
          <div class="header"><span>签到管理</span></div>
        </template>
        <el-descriptions :column="4" border>
          <el-descriptions-item label="报名人数">{{ attStats.registered }}</el-descriptions-item>
          <el-descriptions-item label="已签到">{{ attStats.signed }}</el-descriptions-item>
          <el-descriptions-item label="未签到">{{ attStats.unsigned }}</el-descriptions-item>
          <el-descriptions-item label="签到率">{{ attendanceRate }}</el-descriptions-item>
        </el-descriptions>
        <div class="search-row">
          <el-input
            v-model="attKeyword"
            placeholder="按学号 / 姓名搜索已报名学生"
            clearable
            style="width: 260px"
            @keyup.enter="loadCandidates"
            @clear="loadCandidates"
          />
          <el-button type="primary" @click="loadCandidates">查询</el-button>
          <el-checkbox v-model="attOnlyUnsigned">只显示未签到</el-checkbox>
        </div>
        <el-table v-loading="attLoading" :data="attDisplayRows" border stripe>
          <el-table-column prop="studentName" label="姓名" width="100" align="center" />
          <el-table-column prop="studentNo" label="学号" width="130" align="center" />
          <el-table-column prop="className" label="班级" min-width="120" show-overflow-tooltip />
          <el-table-column label="签到状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.signed ? 'success' : 'info'">{{ row.signed ? '已签到' : '未签到' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="checkTime" label="签到时间" min-width="160" align="center" />
          <el-table-column label="操作" width="110" align="center">
            <template #default="{ row }">
              <el-button
                type="primary"
                link
                :disabled="row.signed"
                :loading="signingId === row.registrationId"
                @click="handleManualSignIn(row)"
              >
                代签到
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="sub-text">
          共 {{ attRows.length }} 名已报名学生（最多返回 50 条，请用学号/姓名缩小范围）。点击「代签到」为学生补记签到。
        </div>
      </el-card>

      <!-- 评价管理（管理员/活动负责人） -->
      <el-card v-if="canWrite" class="section">
        <template #header>
          <div class="header"><span>评价管理</span></div>
        </template>
        <el-descriptions :column="2" border>
          <el-descriptions-item label="评价人数">{{ evaTotal }}</el-descriptions-item>
          <el-descriptions-item label="当前页平均评分">{{ currentPageAvg }}</el-descriptions-item>
        </el-descriptions>
        <el-table v-loading="evaLoading" :data="evaRows" border stripe style="margin-top:12px">
          <el-table-column prop="studentName" label="姓名" width="100" align="center" />
          <el-table-column prop="studentNo" label="学号" width="130" align="center" />
          <el-table-column label="评分" width="160" align="center">
            <template #default="{ row }">
              <el-rate :model-value="row.rating" disabled />
            </template>
          </el-table-column>
          <el-table-column label="评价内容" min-width="200" show-overflow-tooltip>
            <template #default="{ row }">{{ row.content || '—' }}</template>
          </el-table-column>
          <el-table-column prop="createTime" label="评价时间" width="160" align="center" />
        </el-table>
        <div class="pagination">
          <el-pagination
            v-model:current-page="evaQuery.pageNum"
            v-model:page-size="evaQuery.pageSize"
            :total="evaTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next, jumper"
            @size-change="loadEvaluations"
            @current-change="loadEvaluations"
          />
        </div>
      </el-card>

      <!-- 成果照片（全角色可见，管理员/负责人可上传删除） -->
      <el-card class="section">
        <template #header>
          <div class="header"><span>活动成果</span></div>
        </template>
        <div v-if="canWrite" class="upload-row">
          <el-upload
            :show-file-list="false"
            :http-request="doUpload"
            :before-upload="beforeResultUpload"
            accept=".jpg,.jpeg,.png,.webp"
          >
            <el-button type="primary" :icon="Upload" :loading="resultUploading">上传照片</el-button>
          </el-upload>
        </div>
        <div v-if="results.length" class="result-grid">
          <div v-for="(item, idx) in results" :key="item.id" class="result-item">
            <el-image
              :src="item.url"
              :preview-src-list="results.map((r) => r.url)"
              :initial-index="idx"
              fit="cover"
              class="result-img"
            />
            <el-button
              v-if="canWrite"
              type="danger"
              size="small"
              circle
              :icon="Delete"
              class="result-del"
              @click="handleDeleteResult(item)"
            />
          </div>
        </div>
        <el-empty v-else description="暂无成果照片" :image-size="80" />
      </el-card>

      <!-- 审核记录 -->
      <el-card class="section" header="审核记录">
        <el-table v-if="audits.length" :data="audits" border stripe>
          <el-table-column prop="auditorName" label="审核人" width="120" align="center" />
          <el-table-column label="结果" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.auditResult === 1 ? 'success' : 'danger'">{{ row.auditResult === 1 ? '通过' : '驳回' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="rejectReason" label="驳回原因" min-width="160" show-overflow-tooltip />
          <el-table-column prop="auditTime" label="审核时间" width="170" align="center" />
        </el-table>
        <el-empty v-else description="暂无审核记录" :image-size="80" />
      </el-card>

      <!-- 审核对话框 -->
      <el-dialog v-model="auditVisible" title="活动审核" width="480px" destroy-on-close>
        <el-form ref="auditFormRef" :model="auditForm" :rules="auditRules" label-width="90px">
          <el-form-item label="审核结果" prop="approved">
            <el-radio-group v-model="auditForm.approved">
              <el-radio :value="true">通过</el-radio>
              <el-radio :value="false">驳回</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item v-if="!auditForm.approved" label="驳回原因" prop="remark">
            <el-input v-model="auditForm.remark" type="textarea" :rows="3" placeholder="驳回时必填" maxlength="500" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="auditVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitAudit">确定</el-button>
        </template>
      </el-dialog>

      <!-- 取消对话框 -->
      <el-dialog v-model="cancelVisible" title="取消活动" width="480px" destroy-on-close>
        <el-form ref="cancelFormRef" :model="cancelForm" :rules="cancelRules" label-width="90px">
          <el-form-item label="取消原因" prop="cancelReason">
            <el-input v-model="cancelForm.cancelReason" type="textarea" :rows="3" placeholder="请输入取消原因" maxlength="500" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="cancelVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitCancel">确定</el-button>
        </template>
      </el-dialog>
    </template>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Upload, Delete } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import {
  getActivityDetail,
  deleteActivity,
  submitActivity,
  auditActivity,
  cancelActivity,
  listTags
} from '@/api/activity'
import { listMajors } from '@/api/major'
import { listGrades } from '@/api/grade'
import { listClasses } from '@/api/class'
import { register, cancelRegistration, getMyRegistration, pageRegistrations, checkConflict } from '@/api/registration'
import { getMyAttendance, listCandidates, manualSignIn, getAttendanceStats } from '@/api/attendance'
import { createEvaluation, getMyEvaluation, pageEvaluations } from '@/api/evaluation'
import { uploadActivityResult, listActivityResults, deleteActivityResult } from '@/api/activityResult'
import { ACTIVITY_STATUS, statusName, statusTagType } from '@/constants/activity'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const isAdmin = computed(() => userStore.roles.includes('ADMIN'))
const isOwner = computed(() => userStore.roles.includes('ACTIVITY_OWNER'))
const isStudent = computed(() => userStore.roles.includes('STUDENT'))
// 管理员全局可管理；负责人仅可管理自己创建的活动（与后端 requireWritable 权限一致）
const canWrite = computed(
  () => isAdmin.value || (isOwner.value && detail.value.creatorId === userStore.userInfo?.userId)
)

const loading = ref(false)
const ready = ref(false)
const acting = ref(false)

const detail = ref({})
const majors = ref([])
const grades = ref([])
const classes = ref([])
const skillTags = ref([])

// 报名（学生本人状态）
const myRegistration = ref({ status: null })
// 报名冲突预检（学生）
const conflictCheck = ref(null)
// 报名管理（名单）
const regLoading = ref(false)
const regRows = ref([])
const regTotal = ref(0)
const regQuery = reactive({ pageNum: 1, pageSize: 10 })

// 签到（学生本人状态，只读）
const myAttendance = ref({})
// 签到管理（候选人列表 + 统计 + 代签到）
const attLoading = ref(false)
const attRows = ref([])
const attKeyword = ref('')
const attOnlyUnsigned = ref(false)
const signingId = ref(null)
const attDisplayRows = computed(() =>
  attOnlyUnsigned.value ? attRows.value.filter((r) => !r.signed) : attRows.value
)
const attStats = ref({ registered: 0, signed: 0, unsigned: 0 })
const attendanceRate = computed(() => {
  const { registered, signed } = attStats.value
  if (!registered) return '0%'
  return ((signed / registered) * 100).toFixed(1) + '%'
})

// 评价（学生本人状态 + 提交表单）
const myEvaluation = ref({})
const evaForm = reactive({ rating: 0, content: '' })
const evaSubmitting = ref(false)
// 评价管理（列表 + 统计）
const evaLoading = ref(false)
const evaRows = ref([])
const evaTotal = ref(0)
const evaQuery = reactive({ pageNum: 1, pageSize: 10 })
// 平均评分：后端无全量聚合接口，仅基于当前页数据计算，明确标注为「当前页」
const currentPageAvg = computed(() => {
  if (!evaRows.value.length) return '—'
  const sum = evaRows.value.reduce((s, r) => s + (r.rating || 0), 0)
  return (sum / evaRows.value.length).toFixed(1)
})

// 成果照片（全角色可见，管理员/负责人可上传删除）
const results = ref([])
const resultUploading = ref(false)

const status = computed(() => detail.value.status)
const isDraft = computed(() => status.value === ACTIVITY_STATUS.DRAFT)
const isPending = computed(() => status.value === ACTIVITY_STATUS.PENDING)
const isPublishedOrInProgress = computed(
  () => status.value === ACTIVITY_STATUS.PUBLISHED || status.value === ACTIVITY_STATUS.IN_PROGRESS
)
const editable = computed(() => isDraft.value || isPublishedOrInProgress.value)

const audits = computed(() => detail.value.audits || [])

const conditionText = computed(() => {
  const c = detail.value.conditions || {}
  const name = (list, id, key) => (list.find((x) => x.id === id) || {})[key]
  return {
    major: (c.majorIds || []).map((id) => name(majors.value, id, 'majorName')).filter(Boolean),
    grade: (c.gradeIds || []).map((id) => name(grades.value, id, 'gradeName')).filter(Boolean),
    cls: (c.classIds || []).map((id) => name(classes.value, id, 'className')).filter(Boolean),
    skill: (c.skillIds || []).map((id) => name(skillTags.value, id, 'tagName')).filter(Boolean)
  }
})

function back() {
  router.push('/activity')
}

function openEdit() {
  router.push(`/activity/edit/${route.params.id}`)
}

function openConditions() {
  router.push(`/activity/conditions/${route.params.id}`)
}

async function reloadDetail() {
  detail.value = await getActivityDetail(route.params.id)
}

async function loadData() {
  loading.value = true
  try {
    const [d, majorList, gradeList, classList, tagList] = await Promise.all([
      getActivityDetail(route.params.id),
      listMajors(),
      listGrades(),
      listClasses(),
      listTags(2)
    ])
    detail.value = d
    majors.value = majorList
    grades.value = gradeList
    classes.value = classList
    skillTags.value = tagList
    // 角色相关数据：成果照片全角色可见；学生查本人报名/签到/评价状态；管理员/负责人查名单与统计
    const tasks = [loadResults()]
    if (isStudent.value) tasks.push(loadMyRegistration(), loadMyAttendance(), loadMyEvaluation(), loadConflictCheck())
    if (canWrite.value) tasks.push(loadRegistrations(), loadAttendanceStats(), loadCandidates(), loadEvaluations())
    await Promise.all(tasks)
    if (route.query.action === 'audit') openAudit()
    else if (route.query.action === 'cancel') openCancel()
  } finally {
    loading.value = false
    ready.value = true
  }
}

// ---------- 报名（学生） ----------
async function loadMyRegistration() {
  try {
    myRegistration.value = await getMyRegistration(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

async function loadConflictCheck() {
  try {
    conflictCheck.value = await checkConflict(route.params.id)
  } catch (e) {
    conflictCheck.value = null
  }
}

async function handleRegister() {
  acting.value = true
  try {
    await register(route.params.id)
    ElMessage.success('报名成功')
    await loadMyRegistration()
    await loadConflictCheck()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

async function handleCancelRegistration() {
  try {
    await ElMessageBox.confirm('确定取消报名吗？', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await cancelRegistration(route.params.id)
    ElMessage.success('已取消报名')
    await loadMyRegistration()
    await loadConflictCheck()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 报名管理（管理员/负责人） ----------
async function loadRegistrations() {
  regLoading.value = true
  try {
    const data = await pageRegistrations(route.params.id, {
      pageNum: regQuery.pageNum,
      pageSize: regQuery.pageSize
    })
    regRows.value = data.rows
    regTotal.value = data.total
  } catch (e) {
    // 拦截器已提示
  } finally {
    regLoading.value = false
  }
}

// ---------- 签到（学生，只读） ----------
async function loadMyAttendance() {
  try {
    myAttendance.value = await getMyAttendance(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 签到管理（管理员/负责人：搜索 + 代签到） ----------
async function loadAttendanceStats() {
  try {
    attStats.value = await getAttendanceStats(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

async function loadCandidates() {
  attLoading.value = true
  try {
    attRows.value = await listCandidates(route.params.id, attKeyword.value || undefined)
  } catch (e) {
    // 拦截器已提示
  } finally {
    attLoading.value = false
  }
}

async function handleManualSignIn(row) {
  signingId.value = row.registrationId
  try {
    await manualSignIn(route.params.id, row.registrationId)
    ElMessage.success(`已为 ${row.studentName} 完成签到`)
    await Promise.all([loadCandidates(), loadAttendanceStats()])
  } catch (e) {
    // 拦截器已提示
  } finally {
    signingId.value = null
  }
}

// ---------- 评价（学生） ----------
async function loadMyEvaluation() {
  try {
    myEvaluation.value = await getMyEvaluation(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

async function handleSubmitEvaluation() {
  if (!evaForm.rating) {
    ElMessage.warning('请先选择评分')
    return
  }
  evaSubmitting.value = true
  try {
    await createEvaluation(route.params.id, { rating: evaForm.rating, content: evaForm.content || null })
    ElMessage.success('评价成功')
    evaForm.rating = 0
    evaForm.content = ''
    await loadMyEvaluation()
  } catch (e) {
    // 拦截器已提示
  } finally {
    evaSubmitting.value = false
  }
}

// ---------- 评价管理（管理员/负责人） ----------
async function loadEvaluations() {
  evaLoading.value = true
  try {
    const data = await pageEvaluations(route.params.id, {
      pageNum: evaQuery.pageNum,
      pageSize: evaQuery.pageSize
    })
    evaRows.value = data.rows
    evaTotal.value = data.total
  } catch (e) {
    // 拦截器已提示
  } finally {
    evaLoading.value = false
  }
}

// ---------- 成果照片 ----------
async function loadResults() {
  try {
    results.value = await listActivityResults(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

// 上传前轻量校验（收紧，后端仍会二次校验；不在此放宽限制）
function beforeResultUpload(file) {
  const ext = (file.name.split('.').pop() || '').toLowerCase()
  if (!['jpg', 'jpeg', 'png', 'webp'].includes(ext)) {
    ElMessage.error('仅支持 jpg/png/webp 格式图片')
    return false
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.error('文件大小不能超过10MB')
    return false
  }
  return true
}

async function doUpload(options) {
  resultUploading.value = true
  try {
    const formData = new FormData()
    formData.append('file', options.file)
    await uploadActivityResult(route.params.id, formData)
    ElMessage.success('上传成功')
    await loadResults()
  } catch (e) {
    // 拦截器已提示
  } finally {
    resultUploading.value = false
  }
}

async function handleDeleteResult(item) {
  try {
    await ElMessageBox.confirm('确定删除该成果照片吗？', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteActivityResult(item.id)
    ElMessage.success('删除成功')
    await loadResults()
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 提交审核 ----------
async function handleSubmit() {
  try {
    await ElMessageBox.confirm('提交后将进入审核流程，确定提交吗？', '提交审核', { type: 'warning' })
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await submitActivity(route.params.id)
    ElMessage.success('已提交审核')
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 删除 ----------
async function handleDelete() {
  try {
    await ElMessageBox.confirm('确定删除该活动吗？删除后不可恢复。', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await deleteActivity(route.params.id)
    ElMessage.success('删除成功')
    router.push('/activity')
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 审核 ----------
const auditVisible = ref(false)
const auditFormRef = ref()
const auditForm = reactive({ approved: true, remark: '' })
const auditRules = {
  remark: [
    {
      validator: (_rule, value, callback) => {
        if (!auditForm.approved && !value) callback(new Error('驳回原因不能为空'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

function openAudit() {
  if (!(isAdmin.value && isPending.value)) return
  auditForm.approved = true
  auditForm.remark = ''
  auditVisible.value = true
}

async function submitAudit() {
  try {
    await auditFormRef.value.validate()
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await auditActivity(route.params.id, {
      approved: auditForm.approved,
      remark: auditForm.approved ? null : auditForm.remark
    })
    ElMessage.success(auditForm.approved ? '审核通过' : '已驳回')
    auditVisible.value = false
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 取消 ----------
const cancelVisible = ref(false)
const cancelFormRef = ref()
const cancelForm = reactive({ cancelReason: '' })
const cancelRules = {
  cancelReason: [{ required: true, message: '请输入取消原因', trigger: 'blur' }]
}

function openCancel() {
  if (!(canWrite.value && isPublishedOrInProgress.value)) return
  cancelForm.cancelReason = ''
  cancelVisible.value = true
}

async function submitCancel() {
  try {
    await cancelFormRef.value.validate()
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await cancelActivity(route.params.id, { cancelReason: cancelForm.cancelReason })
    ElMessage.success('活动已取消')
    cancelVisible.value = false
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.section {
  margin-bottom: 12px;
}
.header {
  display: flex;
  align-items: center;
}
.search-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 12px 0;
}
.actions {
  margin-top: 16px;
}
.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
.sub-text {
  margin-top: 8px;
  color: #606266;
  font-size: 13px;
}
.rate-row {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
}
.conflict-alert {
  margin-bottom: 12px;
}
.conflict-item {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
  font-size: 13px;
}
.conflict-name {
  font-weight: 600;
}
.conflict-detail {
  color: #909399;
}
.rate-label {
  margin-right: 8px;
  color: #606266;
  font-size: 14px;
}
.upload-row {
  margin-bottom: 12px;
}
.result-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.result-item {
  position: relative;
  width: 120px;
  height: 120px;
}
.result-img {
  width: 120px;
  height: 120px;
  border-radius: 4px;
}
.result-del {
  position: absolute;
  top: 4px;
  right: 4px;
}
</style>
