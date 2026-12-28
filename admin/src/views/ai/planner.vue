<template>
  <div>
    <PlanChapters ref="manager" :plan="plan" :chapters="chapters" @apply="chapters=$event"/>
    <PageHeader
      title="AI 活动策划"
      description="填写活动需求，由 AI 生成可编辑的策划建议；AI 内容不会自动创建、审核或发布活动。"
    >
      <template #actions>
        <el-button v-if="plan" :loading="generating" :disabled="editing || generating" @click="generate">重新生成</el-button>
        <el-button v-if="plan" :disabled="editing || generating" @click="copyPlan">复制方案</el-button>
        <el-button v-if="plan && userStore.roles.includes('ACTIVITY_OWNER')" :disabled="editing || generating" @click="applyToApplication">带入立项草稿</el-button>
        <el-button v-if="plan && !custom" type="primary" :disabled="editing || generating" @click="applyToActivity">带入活动创建</el-button>
      </template>
    </PageHeader>

    <div class="page-stack">
      <el-card>
        <template #header>
          <div class="toolbar">
            <span class="section-title">活动需求</span>
            <span class="text-muted">管理员与活动负责人可使用；AI 生成内容仅作为建议</span>
          </div>
        </template>

        <el-alert
          v-if="errorMessage"
          type="error"
          show-icon
          :closable="false"
          class="section"
          :title="errorMessage"
        >
          <el-button size="small" :disabled="editing || generating" @click="generate">重试</el-button>
        </el-alert>

        <el-form ref="formRef" :model="form" :rules="rules" label-width="110px" class="plan-form">
          <el-row :gutter="16">
            <el-col :xs="24" :md="12">
              <el-form-item label="活动主题" prop="topic">
                <el-input v-model="form.topic" placeholder="如：大学生网络安全知识宣传" maxlength="500" show-word-limit />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :md="12">
              <el-form-item label="活动类型" prop="activityTypeId">
                <el-select v-model="form.activityTypeId" placeholder="请选择活动类型" style="width:100%">
                  <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :md="12">
              <el-form-item label="预计人数" prop="expectedParticipants">
                <el-input-number v-model="form.expectedParticipants" :min="1" :max="100000" style="width:180px" />
              </el-form-item>
            </el-col>
            <el-col :xs="24" :md="12">
              <el-form-item label="时间/时长" prop="schedule">
                <el-input v-model="form.schedule" placeholder="如：11月28日下午，约2小时" maxlength="500" />
              </el-form-item>
            </el-col>
          </el-row>

          <el-form-item label="活动关键词">
            <el-input
              v-model="form.keywords"
              placeholder="如：编程、人工智能、团队协作、创新实践（用于生成活动兴趣标签）"
              maxlength="500"
              show-word-limit
            />
          </el-form-item>

          <el-form-item label="活动目标" prop="goal">
            <el-input v-model="form.goal" type="textarea" :rows="2" placeholder="希望达成什么效果" maxlength="1000" show-word-limit />
          </el-form-item>
          <el-form-item label="目标参与群体" prop="targetAudience">
            <el-input v-model="form.targetAudience" placeholder="如：大一大二学生、软件工程专业学生" maxlength="500" />
          </el-form-item>
          <el-form-item label="地点/场地" prop="location">
            <el-input v-model="form.location" placeholder="如：8号楼报告厅，需投影和麦克风" maxlength="500" />
          </el-form-item>
          <el-form-item label="活动预算">
            <el-input v-model="form.budget" placeholder="选填，如：不超过2000元" maxlength="500" />
          </el-form-item>
          <el-form-item label="补充要求">
            <el-input
              v-model="form.additionalRequirements"
              type="textarea"
              :rows="3"
              placeholder="选填，如：需要互动环节、希望包含线上宣传等"
              maxlength="2000"
              show-word-limit
            />
          </el-form-item>

          <el-form-item>
            <el-button type="primary" :loading="generating" :disabled="editing || generating" @click="generate">
              {{ generating ? '正在生成策划方案…' : '生成策划方案' }}
            </el-button>
            <el-button :disabled="editing || generating" @click="resetForm">清空</el-button>
          </el-form-item>
        </el-form>
      </el-card>

      <el-card v-if="generating" v-loading="true" class="loading-card">
        <div class="loading-hint">AI 正在组织活动流程、分工、物资与风险预案，请稍候…</div>
      </el-card>

      <template v-if="plan && !generating">
        <el-card>
          <template #header>
            <div class="toolbar">
              <div>
                <span class="section-title">策划方案</span>
                <span class="text-muted" style="margin-left:10px">
                  {{ model }} · {{ durationMs }}ms
                </span>
              </div>
              <div>
              <el-button size="small" :disabled="generating" @click="manager.open()">章节管理</el-button>
              <el-button v-if="editing" size="small" @click="cancelEdit">取消编辑</el-button>
              <el-button size="small" :disabled="generating" @click="toggleEdit">
                {{ editing ? '完成编辑' : '编辑内容' }}
              </el-button>
              </div>
            </div>
          </template>

          <el-alert
            type="info"
            show-icon
            :closable="false"
            v-if="!custom" class="apply-scope-tip"
            title="带入活动创建的范围：活动名称、活动简介/背景、活动地点、预计人数和已选活动类型；活动时间、报名时间需手动填写。人员分工、物资、预算、宣传、风险和评估仅保留在本页，不会写入活动基础字段。"
          />

          <section v-for="(chapter,index) in shown" :key="chapter.key" :data-section="chapter.key" class="plan-section">
            <div class="plan-section-title">{{ index+1 }}. {{ chapter.title }}</div>
            <el-descriptions v-if="chapter.required" :column="2" border>
              <el-descriptions-item v-if="editing || present(plan.activityName)" label="活动名称" :span="2">
                <el-input v-if="editing" v-model="plan.activityName" size="small" />
                <span v-else>{{ plan.activityName }}</span>
              </el-descriptions-item>
              <el-descriptions-item v-if="editing || present(plan.targetAudience)" label="活动对象">
                <el-input v-if="editing" v-model="plan.targetAudience" size="small" />
                <span v-else>{{ plan.targetAudience }}</span>
              </el-descriptions-item>
              <el-descriptions-item v-if="editing || present(plan.timeAndLocation.time) || present(plan.timeAndLocation.location)" label="时间与地点建议">
                <template v-if="editing">
                  <el-input v-model="plan.timeAndLocation.time" size="small" placeholder="时间建议" class="nested-input" />
                  <el-input v-model="plan.timeAndLocation.location" size="small" placeholder="地点建议" class="nested-input" />
                </template>
                <span v-else>{{ [plan.timeAndLocation.time, plan.timeAndLocation.location].filter(present).join(' · ') }}</span>
              </el-descriptions-item>
            </el-descriptions>
            <template v-else-if="chapter.type==='table'">
              <el-table v-if="plan[chapter.key].length" :data="plan[chapter.key]" :row-key="rowKey" border size="small">
                <el-table-column type="index" label="序号" width="54" />
                <el-table-column v-for="(label,field) in chapter.fields" :key="field" :label="label"
                  :min-width="['note','content','responsibility'].includes(field) ? 190 : 125">
                  <template #default="{ row }">
                    <el-input-number v-if="editing && field==='amount'" v-model="row.amount"
                      :min="0" :precision="2" :controls="false" :value-on-clear="null"
                      size="small" placeholder="待确认" style="width:100%" />
                    <el-input v-else-if="editing" v-model="row[field]" type="textarea"
                      :autosize="{ minRows:1, maxRows:6 }" size="small" :placeholder="label" />
                    <span v-else class="multiline">{{ field==='amount' ? budgetAmountText(row.amount) : row[field] }}</span>
                  </template>
                </el-table-column>
                <el-table-column v-if="editing" label="操作" width="70" fixed="right">
                  <template #default="{ $index }">
                    <el-button link type="danger" @click="plan[chapter.key].splice($index,1)">删除</el-button>
                  </template>
                </el-table-column>
              </el-table>
              <el-empty v-else description="暂无内容" :image-size="44" />
              <el-button v-if="editing" type="primary" link @click="plan[chapter.key].push({})">＋新增一行</el-button>
              <div v-if="chapter.key==='budgetSuggestions' && summary" class="budget-summary">{{ summary }}</div>
            </template>
            <template v-else-if="chapter.custom">
              <el-input v-if="editing" v-model="chapter.body" type="textarea" :autosize="{minRows:2,maxRows:12}"
                :placeholder="chapter.type==='list'?'每行一项':'填写正文'"/>
              <ul v-else-if="chapter.type==='list'">
                <li v-for="(item,i) in listItems(chapter.body)" :key="i" class="multiline">{{ item }}</li>
              </ul>
              <p v-else class="multiline">{{ chapter.body }}</p>
            </template>
            <el-input v-else-if="editing" v-model="plan[chapter.key]" type="textarea" :autosize="{minRows:2,maxRows:12}"/>
            <p v-else class="multiline">{{ plan[chapter.key] }}</p>
          </section>
        </el-card>

        <el-card class="interest-tag-card">
          <template #header>
            <div class="toolbar">
              <div>
                <span class="section-title">活动兴趣标签建议</span>
                <span class="text-muted" style="margin-left:10px">
                  仅推荐兴趣标签，不参与报名技能条件
                </span>
              </div>
              <el-button
                size="small"
                :loading="interestTagGenerating"
                :disabled="interestTagGenerating"
                @click="generateInterestTags"
              >重新生成标签</el-button>
            </div>
          </template>

          <el-alert
            v-if="interestTagError"
            type="warning"
            show-icon
            :closable="false"
            class="section"
            :title="interestTagError"
          />
          <el-alert
            v-else-if="!interestTagAiAvailable && interestTagMessage"
            type="warning"
            show-icon
            :closable="false"
            class="section"
            :title="interestTagMessage"
          />

          <div v-loading="interestTagGenerating" class="interest-tag-body">
            <div v-if="interestTagSuggestions.length" class="tag-group-block">
              <div class="tag-block-title">AI 推荐 · 系统已有标签</div>
              <div
                v-for="group in groupedInterestTagSuggestions"
                :key="group.categoryName"
                class="tag-suggest-group"
              >
                <div class="tag-suggest-category">{{ group.categoryName || '未分类' }}</div>
                <div class="tag-suggest-list">
                  <div
                    v-for="tag in group.tags"
                    :key="tag.id"
                    class="tag-suggest-item"
                    :class="{ 'tag-suggest-selected': selectedInterestTagIds.includes(tag.id) }"
                  >
                    <el-checkbox
                      :model-value="selectedInterestTagIds.includes(tag.id)"
                      @change="toggleInterestTag(tag.id)"
                    >
                      {{ tag.tagName }}
                    </el-checkbox>
                    <span class="tag-confidence">置信度 {{ confidenceText(tag.confidence) }}</span>
                    <div class="tag-reason">{{ tag.reason }}</div>
                  </div>
                </div>
              </div>
            </div>

            <div v-else-if="!interestTagGenerating" class="tag-empty">
              暂无 AI 推荐标签，可从下方手动补充现有兴趣标签。
            </div>

            <div v-if="customTagSuggestions.length" class="custom-tag-block">
              <div class="tag-block-title">自定义标签建议 · 不会自动创建或写入标签库</div>
              <div class="custom-tag-list">
                <div v-for="(tag, index) in customTagSuggestions" :key="'custom-' + index" class="custom-tag-item">
                  <div>
                    <el-tag type="warning" effect="plain">{{ tag.tagName }}</el-tag>
                    <span class="custom-category">{{ tag.categoryName }}</span>
                    <span class="tag-confidence">置信度 {{ confidenceText(tag.confidence) }}</span>
                  </div>
                  <div class="tag-reason">{{ tag.reason }}</div>
                </div>
              </div>
            </div>

            <div class="manual-tag-field">
              <div class="manual-tag-label">已选兴趣标签</div>
              <el-select
                v-model="selectedInterestTagIds"
                multiple
                filterable
                collapse-tags
                collapse-tags-tooltip
                placeholder="手动补充现有兴趣标签"
                style="width:100%"
              >
                <el-option
                  v-for="tag in interestTagOptions"
                  :key="tag.id"
                  :label="tag.categoryName ? tag.categoryName + ' · ' + tag.tagName : tag.tagName"
                  :value="tag.id"
                />
              </el-select>
              <div class="tag-field-tip">
                已选 {{ selectedInterestTagIds.length }} 个<span v-if="!custom">；会在「带入活动创建」时写入活动兴趣标签，后续仍可在活动表单中增删。</span>
              </div>
            </div>
          </div>
        </el-card>
      </template>
    </div>
  </div>
</template>

<script setup>
import PlanChapters from './PlanChapters.vue'
import { defaultChapters, visibleChapters, listItems, transferPlan, present, cleanPlan, budgetSummary, budgetAmountText, planToText } from './planContent'
import { computed, onMounted, reactive, ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listTags, pageActivityTypes } from '@/api/activity'
import { generateActivityInterestTags, generateActivityPlan } from '@/api/ai'
import PageHeader from '@/components/PageHeader.vue'

const router = useRouter()
const formRef = ref()
const types = ref([])
const generating = ref(false)
const errorMessage = ref('')
const editing = ref(false)
const plan = ref(null)
const model = ref('')
const durationMs = ref(0)

const form = reactive({
  topic: '',
  activityTypeId: null,
  keywords: '',
  goal: '',
  targetAudience: '',
  expectedParticipants: 30,
  schedule: '',
  location: '',
  budget: '',
  additionalRequirements: ''
})

// ---------- 活动兴趣标签 ----------
const interestTagGenerating = ref(false)
const interestTagError = ref('')
const interestTagAiAvailable = ref(true)
const interestTagMessage = ref('')
const interestTagSuggestions = ref([])
const customTagSuggestions = ref([])
const interestTagOptions = ref([])
const selectedInterestTagIds = ref([])
const interestTagDurationMs = ref(0)

const groupedInterestTagSuggestions = computed(() => {
  const groups = new Map()
  for (const tag of interestTagSuggestions.value) {
    const key = tag.categoryName || '未分类'
    if (!groups.has(key)) {
      groups.set(key, [])
    }
    groups.get(key).push(tag)
  }
  return Array.from(groups, ([categoryName, tags]) => ({ categoryName, tags }))
})

const rules = {
  topic: [{ required: true, message: '请输入活动主题', trigger: 'blur' }],
  activityTypeId: [{ required: true, message: '请选择活动类型', trigger: 'change' }],
  goal: [{ required: true, message: '请输入活动目标', trigger: 'blur' }],
  targetAudience: [{ required: true, message: '请输入目标参与群体', trigger: 'blur' }],
  expectedParticipants: [{ required: true, message: '请输入预计参与人数', trigger: 'change' }],
  schedule: [{ required: true, message: '请输入活动时间或时长', trigger: 'blur' }],
  location: [{ required: true, message: '请输入活动地点或场地要求', trigger: 'blur' }]
}

async function loadTypes() {
  const data = await pageActivityTypes({ pageNum: 1, pageSize: 100, status: 1 })
  types.value = data.rows || []
}

/** 手动补充标签使用公共有效兴趣标签字典 */
async function loadInterestTagOptions() {
  try {
    const data = await listTags(1)
    interestTagOptions.value = data || []
  } catch (e) {
    ElMessage.warning('兴趣标签字典加载失败，仍可使用 AI 推荐标签')
  }
}

function confidenceText(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) return '—'
  return `${Math.round(number * 100)}%`
}

function toggleInterestTag(id) {
  const current = selectedInterestTagIds.value
  selectedInterestTagIds.value = current.includes(id)
    ? current.filter((item) => item !== id)
    : current.concat(id)
}

function clearInterestTags() {
  interestTagError.value = ''
  interestTagMessage.value = ''
  interestTagAiAvailable.value = true
  interestTagSuggestions.value = []
  customTagSuggestions.value = []
  selectedInterestTagIds.value = []
  interestTagDurationMs.value = 0
}

/**
 * 独立生成兴趣标签，不重新调用整份活动策划，避免重复消耗策划 Token。
 * 失败时只影响标签区域，不清空或阻断已生成的策划方案。
 */
async function generateInterestTags() {
  if (interestTagGenerating.value || !plan.value) return
  const selectedType = types.value.find((item) => item.id === form.activityTypeId)
  interestTagGenerating.value = true
  interestTagError.value = ''
  interestTagMessage.value = ''
  try {
    const data = await generateActivityInterestTags({
      activityName: plan.value.activityName || form.topic,
      keywords: form.keywords || null,
      goal: plan.value.backgroundAndPurpose || form.goal,
      description: plan.value.activityDescription || null,
      activityType: selectedType?.typeName || null
    })
    interestTagAiAvailable.value = data?.aiAvailable !== false
    interestTagMessage.value = data?.message || ''
    interestTagSuggestions.value = data?.interestTags || []
    customTagSuggestions.value = data?.customTagSuggestions || []
    interestTagDurationMs.value = data?.durationMs || 0
    // 默认选中 AI 推荐；用户可逐个取消或手动补充
    selectedInterestTagIds.value = interestTagSuggestions.value.map((tag) => tag.id)
  } catch (e) {
    clearInterestTags()
    interestTagAiAvailable.value = false
    interestTagError.value = e?.message || '兴趣标签生成失败，可手动选择标签'
  } finally {
    interestTagGenerating.value = false
  }
}

async function generate() {
  // 防止用户快速重复点击在前端产生并行 AI 请求
  if (generating.value) return
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  const type = types.value.find((item) => item.id === form.activityTypeId)
  if (!type) {
    ElMessage.warning('请选择有效的活动类型')
    return
  }
  generating.value = true
  errorMessage.value = ''
  try {
    const data = await generateActivityPlan({
      topic: form.topic,
      activityType: type.typeName,
      goal: form.goal,
      targetAudience: form.targetAudience,
      expectedParticipants: form.expectedParticipants,
      schedule: form.schedule,
      location: form.location,
      budget: form.budget || null,
      additionalRequirements: form.additionalRequirements || null
    })
    chapters.value = defaultChapters()
    plan.value = cleanPlan(data.content)
    model.value = data.model
    durationMs.value = data.durationMs
    editing.value = false
    ElMessage.success('策划方案已生成')
    // 标签建议独立生成，失败不影响已生成的策划方案
    generateInterestTags()
  } catch (e) {
    errorMessage.value = e?.message || 'AI 策划失败，请稍后重试'
  } finally {
    generating.value = false
  }
}

function resetForm() {
  formRef.value?.resetFields()
  editing.value = false
  chapters.value = defaultChapters()
  plan.value = null
  errorMessage.value = ''
  clearInterestTags()
}

function copyPlan() {
  if (!plan.value) return
  const text = planToText(plan.value, chapters.value)
  if (navigator.clipboard?.writeText) {
    navigator.clipboard.writeText(text).then(
      () => ElMessage.success('策划方案已复制'),
      () => copyByTextarea(text)
    )
  } else {
    copyByTextarea(text)
  }
}

function copyByTextarea(text) {
  const textarea = document.createElement('textarea')
  textarea.value = text
  textarea.style.position = 'fixed'
  textarea.style.opacity = '0'
  document.body.appendChild(textarea)
  textarea.select()
  try {
    document.execCommand('copy')
    ElMessage.success('策划方案已复制')
  } catch (e) {
    ElMessage.error('复制失败，请手动选择内容')
  } finally {
    document.body.removeChild(textarea)
  }
}

const manager = ref()
const chapters = ref(defaultChapters())
const shown = computed(() => plan.value ? visibleChapters(plan.value, chapters.value, editing.value) : [])
const summary = computed(() => budgetSummary(plan.value?.budgetSuggestions))
const ids = new WeakMap()
let nextId = 0
function rowKey(row) {
  if (!ids.has(row)) ids.set(row, ++nextId)
  return ids.get(row)
}
let confirmed
function toggleEdit() {
  if (!editing.value) {
    confirmed = { plan:plan.value, chapters:chapters.value }
    chapters.value = chapters.value.map(c => ({...c}))
  }
  plan.value = cleanPlan(plan.value)
  editing.value = !editing.value
  if (!editing.value) confirmed = null
}
function cancelEdit() {
  plan.value = confirmed.plan
  chapters.value = confirmed.chapters
  confirmed = null
  editing.value = false
}

import {isCustomWorkspace} from '@/permissions/custom'
import request from '@/utils/request'
const userStore = useUserStore()
const custom=isCustomWorkspace(userStore)
function applyToApplication() {
  if (!userStore.organizationContext?.currentRoles?.includes('ACTIVITY_OWNER')) {
    ElMessage.warning('请先切换到具有活动负责人授权的工作组织')
    return
  }
  sessionStorage.setItem('applicationPlan', JSON.stringify({
    user: userStore.userInfo.userId, plan: transferPlan(plan.value, chapters.value), goal: chapters.value.find(c => c.key === 'backgroundAndPurpose').visible ? form.goal : '', type: form.activityTypeId,
    count: form.expectedParticipants, location: form.location
  }))
  router.push('/applications?fromAi=1')
}

async function applyToActivity() {
  if (!plan.value) return
  try {
    await ElMessageBox.confirm(
      '将把活动名称、简介/背景、地点、预计人数和已选活动类型带入活动创建表单；时间与报名时间需手动填写。人员分工、物资、预算、宣传、风险和评估不会带入。',
      '带入活动创建',
      { type: 'info' }
    )
  } catch (e) {
    return
  }
  const selectedType = types.value.find((item) => item.id === form.activityTypeId)
  sessionStorage.setItem('aiActivityPlanDraft', JSON.stringify({
    plan: transferPlan(plan.value, chapters.value),
    typeId: form.activityTypeId || null,
    typeCode: selectedType?.typeCode || null,
    typeName: selectedType?.typeName || null,
    expectedParticipants: form.expectedParticipants,
    interestTagIds: selectedInterestTagIds.value.slice()
  }))
  router.push({ path: '/activity/create', query: { fromAi: '1' } })
}

onMounted(async () => {
  try {
    if(custom){
      const data=await request.get('/scoped/planner-options')
      types.value=data.types
      interestTagOptions.value=data.tags
      return
    }
    await loadTypes()
  } catch (e) {
    ElMessage.error('活动类型加载失败，请刷新页面后重试')
  }
  if(!custom)loadInterestTagOptions()
})
</script>

<style scoped>
.plan-form {
  max-width: 980px;
}
.loading-card {
  text-align: center;
}
.loading-hint {
  color: var(--app-text-secondary);
  padding: 12px 0;
}
.apply-scope-tip {
  margin-bottom: 18px;
}
.plan-section {
  margin-bottom: 22px;
}
.plan-section:last-child {
  margin-bottom: 0;
}
.plan-section-title {
  overflow-wrap:anywhere;
  margin-bottom: 10px;
  color: var(--app-text);
  font-size: 15px;
  font-weight: 600;
}
.budget-summary { text-align:right; margin-top:8px; color:#285884; font-weight:600 }
.plan-section > .el-button { margin-top:10px }
.multiline {
  overflow-wrap:anywhere;
  white-space: pre-wrap;
  line-height: 1.7;
}
.nested-input {
  margin-bottom: 6px;
}
.interest-tag-card {
  margin-top: 16px;
}
.interest-tag-body {
  min-height: 40px;
}
.tag-block-title {
  margin-bottom: 10px;
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
}
.tag-suggest-group {
  margin-bottom: 14px;
}
.tag-suggest-category {
  margin-bottom: 8px;
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 600;
}
.tag-suggest-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.tag-suggest-item {
  box-sizing: border-box;
  min-width: 210px;
  max-width: 320px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
}
.tag-suggest-selected {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.tag-confidence {
  margin-left: 8px;
  color: var(--app-text-secondary);
  font-size: 12px;
}
.tag-reason {
  margin-top: 6px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
.tag-empty {
  padding: 12px 0;
  color: var(--app-text-secondary);
  font-size: 13px;
}
.custom-tag-block {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--el-border-color);
}
.custom-tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.custom-tag-item {
  min-width: 240px;
  max-width: 340px;
  padding: 10px 12px;
  border: 1px dashed var(--el-color-warning);
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
}
.custom-category {
  margin-left: 8px;
  color: var(--app-text-secondary);
  font-size: 12px;
}
.manual-tag-field {
  margin-top: 18px;
}
.manual-tag-label {
  margin-bottom: 8px;
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 600;
}
.tag-field-tip {
  margin-top: 4px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
</style>
