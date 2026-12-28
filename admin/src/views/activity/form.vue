<template>
  <div>
    <PageHeader
      :title="isEdit ? '编辑活动' : '创建活动'"
      description="填写活动基本信息与时间安排；保存后草稿可继续配置报名条件，再提交审核。"
      back
      @back="back"
    />

    <el-card v-loading="loading">

      <el-alert
        v-if="aiPrefill"
        type="info"
        show-icon
        :closable="false"
        class="ai-prefill-alert"
        :title="aiPrefillMessage"
      />

      <!-- 待审核/已结束/已取消：不可编辑 -->
      <el-result
        v-if="locked"
        icon="warning"
        title="当前状态不可编辑"
        :sub-title="`活动处于「${statusName(editingStatus)}」状态，仅草稿、已发布、进行中状态可编辑。`"
      >
        <template #extra>
          <el-button type="primary" @click="back">返回列表</el-button>
        </template>
      </el-result>

      <el-form v-else ref="formRef" :model="form" :rules="rules" label-width="110px" class="form">
        <el-alert
          v-if="partial"
          type="info"
          show-icon
          :closable="false"
          title="该活动已发布/进行中，仅可修改简介；地点、时间、人数与报名条件请返回详情使用「关键信息变更」"
          style="margin-bottom:16px"
        />

        <el-form-item label="活动标题" prop="activityName">
          <el-input v-model="form.activityName" placeholder="请输入活动标题" maxlength="100" :disabled="partial" />
        </el-form-item>

        <el-form-item v-if="!isEdit" label="签到模式">
            <el-radio-group v-model="form.attendanceMode">
              <el-radio value="CHECK_IN_ONLY">单次签到</el-radio>
              <el-radio value="CHECK_IN_OUT">签到及签退</el-radio>
            </el-radio-group>
          </el-form-item>
        <el-alert v-if="optionsLoaded && !isEdit && !hostOptions.length" type="warning" :closable="false"
          title="暂无可用主办组织，请检查组织是否已启用、当前工作组织及活动授权。" style="margin-bottom:16px" />
        <el-form-item label="主办组织" prop="hostOrganizationId">
          <el-select v-model="form.hostOrganizationId" filterable :disabled="organizationLocked"
            :placeholder="isEdit ? '历史活动待补录' : '选择有权主办活动的组织'" @change="organizationsChanged">
            <el-option v-for="o in hostOptions" :key="o.id" :value="o.id" :label="orgLabel(o)" :disabled="o.inactive" />
          </el-select>
        </el-form-item>
        <el-form-item label="承办组织">
          <el-select v-model="form.undertakingOrganizationIds" multiple filterable clearable
            :disabled="organizationLocked || !form.hostOrganizationId" placeholder="可选，支持多个组织" @change="organizationsChanged">
            <el-option v-for="o in undertakingOptions" :key="o.id" :label="orgLabel(o)" :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!isEdit && canAssign" label="活动负责人" prop="ownerId">
          <el-select v-model="form.ownerId" filterable remote clearable :remote-method="searchOwners"
            :disabled="!form.hostOrganizationId" :loading="ownerLoading" @visible-change="open => open && searchOwners('')"
            placeholder="搜索主办或承办组织的已授权负责人">
            <el-option v-for="o in owners" :key="o.id" :label="(o.realName || '未命名') + ' · ' + o.username" :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="活动负责人">
          {{ isEdit ? currentOwner : (userStore.realName || '本人') }}
          <span v-if="isEdit" style="margin-left:12px;color:var(--el-text-color-secondary)">变更组织会校验现任负责人，转交请在详情中操作</span>
        </el-form-item>

        <el-form-item label="活动类型" prop="typeId">
          <el-select v-model="form.typeId" placeholder="请选择活动类型" style="width:100%" :disabled="partial">
            <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="活动兴趣标签">
          <el-select
            v-model="form.interestTagIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            :disabled="partial"
            placeholder="选择适合该活动的兴趣标签"
            style="width:100%"
          >
            <el-option
              v-for="tag in interestTagOptions"
              :key="tag.id"
              :label="tagLabel(tag)"
              :value="tag.id"
            />
          </el-select>
          <div class="tip">
            仅用于活动兴趣展示与推荐，不参与报名技能条件；可在保存前后继续增删。
          </div>
        </el-form-item>

        <el-form-item label="活动简介" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入活动简介" maxlength="1000" />
        </el-form-item>

        <el-form-item label="活动地点" prop="location">
          <el-input v-model="form.location" placeholder="请输入活动地点" maxlength="200" :disabled="partial" />
        </el-form-item>

        <el-form-item label="活动海报">
          <div class="poster-field">
            <div v-if="posterUrl" class="poster-preview">
              <el-image
                :src="posterUrl"
                :preview-src-list="[posterUrl]"
                preview-teleported
                fit="cover"
                class="poster-img"
              >
                <template #error>
                  <div class="poster-img-error">海报加载失败，请更换</div>
                </template>
              </el-image>
              <div class="poster-actions">
                <el-upload
                  :show-file-list="false"
                  accept="image/jpeg,image/png,image/webp"
                  :before-upload="beforePosterUpload"
                  :http-request="uploadPoster"
                  :disabled="posterUploading"
                >
                  <el-button size="small" :loading="posterUploading">更换海报</el-button>
                </el-upload>
                <el-button size="small" type="danger" plain :disabled="posterUploading" @click="onRemovePoster">
                  移除
                </el-button>
              </div>
            </div>
            <el-upload
              v-else
              class="poster-empty"
              :show-file-list="false"
              accept="image/jpeg,image/png,image/webp"
              :before-upload="beforePosterUpload"
              :http-request="uploadPoster"
              :disabled="posterUploading"
            >
              <el-button type="primary" plain :icon="Plus" :loading="posterUploading">
                {{ posterUploading ? '上传中…' : '上传海报' }}
              </el-button>
            </el-upload>

            <div class="poster-tip">
              支持 jpg / png / webp，大小不超过 5MB，建议比例 16:9；不上传时小程序会显示默认插画。
              海报与「活动成果照片」相互独立。
            </div>
            <div v-if="posterError" class="poster-error">
              {{ posterError }}
              <el-button link type="primary" @click="posterError = ''">我知道了</el-button>
            </div>
          </div>
        </el-form-item>

        <el-divider content-position="left">时间安排</el-divider>
        <el-alert
          class="time-tip"
          type="info"
          show-icon
          :closable="false"
          title="时间顺序：报名开始 < 报名截止 ≤ 活动开始 < 活动结束"
          description="可直接输入，也可使用选择器中的常用时间快捷项；编辑时按原时间回显。"
        />

        <el-row :gutter="16">
          <el-col :xs="24" :md="12">
            <el-form-item label="报名开始时间" prop="signupStartTime">
              <el-date-picker
                v-model="form.signupStartTime"
                type="datetime"
                placeholder="选择报名开始时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm"
                :shortcuts="timeShortcuts"
                :disabled="partial"
                style="width:100%"
                @change="onTimeChange"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="报名截止时间" prop="signupEndTime">
              <el-date-picker
                v-model="form.signupEndTime"
                type="datetime"
                placeholder="选择报名截止时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm"
                :shortcuts="timeShortcuts"
                :disabled="partial"
                style="width:100%"
                @change="onTimeChange"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="活动开始时间" prop="startTime">
              <el-date-picker
                v-model="form.startTime"
                type="datetime"
                placeholder="选择活动开始时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm"
                :shortcuts="timeShortcuts"
                :disabled="partial"
                style="width:100%"
                @change="onTimeChange"
              />
            </el-form-item>
          </el-col>
          <el-col :xs="24" :md="12">
            <el-form-item label="活动结束时间" prop="endTime">
              <el-date-picker
                v-model="form.endTime"
                type="datetime"
                placeholder="选择活动结束时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm"
                :shortcuts="timeShortcuts"
                :disabled="partial"
                style="width:100%"
                @change="onTimeChange"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item label="最大参与人数" prop="maxParticipants">
          <el-input-number v-model="form.maxParticipants" :min="0" :step="1" style="width:200px" :disabled="partial" />
          <span class="tip">0 表示不限制</span>
        </el-form-item>

        <el-form-item>
          <el-button @click="back">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { Plus } from '@element-plus/icons-vue'
import {
  activityOrganizationOptions,
  qualifiedOwners,
  getActivityDetail,
  getActivityType,
  createActivity,
  updateActivity,
  pageActivityTypes,
  listTags,
  uploadActivityPoster,
  attachActivityPoster,
  removeActivityPoster,
  deleteUnattachedPoster
} from '@/api/activity'
import { ACTIVITY_STATUS, statusName } from '@/constants/activity'
import PageHeader from '@/components/PageHeader.vue'
import { datetimeShortcuts, firstTimeError, timeFieldError } from '@/utils/datetime'

const route = useRoute()
const router = useRouter()

const isEdit = computed(() => !!route.params.id)

const loading = ref(false)
const submitting = ref(false)
const types = ref([])
const editingStatus = ref(null)
const aiPrefill = ref(false)
const aiPrefillMessage = ref('')

// ---------- 活动海报 ----------
const posterFileId = ref(null)
const posterUrl = ref('')
/** 编辑页回显的原始海报；用于判断保存时是「替换」「移除」还是未变化 */
const initialPosterFileId = ref(null)
const posterUploading = ref(false)
const posterError = ref('')
/** 本次会话新上传、尚未绑定活动的海报文件，离开页面时清理 */
let pendingPosterFileId = null
let saved = false

const formRef = ref()
const form = reactive({
  hostOrganizationId: null,
  undertakingOrganizationIds: [],
  ownerId: null,
  attendanceMode: 'CHECK_IN_ONLY', activityName: '',
  typeId: null,
  description: '',
  location: '',
  startTime: '',
  endTime: '',
  signupStartTime: '',
  signupEndTime: '',
  maxParticipants: 0,
  interestTagIds: []
})

/** 公共有效兴趣标签；编辑时补入历史已关联的停用标签用于回显 */
const interestTagOptions = ref([])

const timeShortcuts = datetimeShortcuts()

/** 时间字段规则：必填 + 与其它时间字段的先后关系（与后端校验一致） */
function timeRule(field, requiredMessage) {
  return [
    { required: true, message: requiredMessage, trigger: 'change' },
    {
      validator: (_rule, _value, callback) => {
        const message = timeFieldError(field, form)
        if (message) callback(new Error(message))
        else callback()
      },
      trigger: 'change'
    }
  ]
}

const userStore = useUserStore()
const canAssign = computed(() => userStore.organizationContext?.currentRoles?.includes('ADMIN'))
const optionsLoaded = ref(false)
const options = ref({ organizations: [], hostIds: [] })
const original = ref(null)
const currentOwner = ref('')
const owners = ref([])
const ownerLoading = ref(false)
let searchVersion = 0
const orgLabel = o => o.orgCode ? o.orgName + ' · ' + o.orgCode : o.orgName
const hostOptions = computed(() => {
  const hosts = options.value.organizations.filter(o => options.value.hostIds.includes(o.id))
  const old = original.value
  if (old?.hostOrganizationId && !options.value.hostIds.includes(old.hostOrganizationId)) {
    hosts.push({ id: old.hostOrganizationId, orgName: old.hostOrganizationName, inactive: true })
  }
  return hosts
})
const undertakingOptions = computed(() => {
  const active = options.value.organizations.filter(o => o.orgType !== 'SCHOOL' && o.id !== form.hostOrganizationId)
  for (const org of original.value?.undertakingOrganizations || []) {
    if (form.undertakingOrganizationIds.includes(org.id) && !active.some(o => o.id === org.id)) active.push(org)
  }
  return active
})
const organizationLocked = computed(() => partial.value || !optionsLoaded.value ||
  (!!original.value?.hostOrganizationId && !options.value.hostIds.includes(original.value.hostOrganizationId)))
function organizationsChanged() {
  form.undertakingOrganizationIds = form.undertakingOrganizationIds.filter(id => id !== form.hostOrganizationId)
  searchVersion++
  owners.value = []
  ownerLoading.value = false
  form.ownerId = null
}
async function searchOwners(keyword) {
  if (!form.hostOrganizationId) return
  const version = ++searchVersion
  ownerLoading.value = true
  try {
    const rows = await qualifiedOwners(form.hostOrganizationId, form.undertakingOrganizationIds, keyword)
    if (version === searchVersion) owners.value = rows
  } finally {
    if (version === searchVersion) ownerLoading.value = false
  }
}

const rules = {
  hostOrganizationId: [{ required: !isEdit.value, message: '请选择主办组织', trigger: 'change' }],
  ownerId: [{ required: true, message: '请选择活动负责人', trigger: 'change' }],
  activityName: [{ required: true, message: '请输入活动标题', trigger: 'blur' }],
  typeId: [{ required: true, message: '请选择活动类型', trigger: 'change' }],
  startTime: timeRule('startTime', '请选择活动开始时间'),
  endTime: timeRule('endTime', '请选择活动结束时间'),
  signupStartTime: timeRule('signupStartTime', '请选择报名开始时间'),
  signupEndTime: timeRule('signupEndTime', '请选择报名截止时间'),
  maxParticipants: [
    { required: true, message: '请输入最大参与人数', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== null && value !== undefined && value < 0) {
          callback(new Error('最大参与人数不能为负数'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

// 已发布/进行中：仅可改简介（关键信息变更在详情页独立操作）
const partial = computed(
  () => editingStatus.value === ACTIVITY_STATUS.PUBLISHED || editingStatus.value === ACTIVITY_STATUS.IN_PROGRESS
)
// 待审核/已结束/已取消：不可编辑
const locked = computed(
  () => isEdit.value && editingStatus.value !== null && !partial.value && editingStatus.value !== ACTIVITY_STATUS.DRAFT
)

async function loadTypes() {
  // 新活动/切换类型只能选择启用类型
  const data = await pageActivityTypes({ pageNum: 1, pageSize: 100, status: 1 })
  types.value = data.rows
}

async function loadInterestTags() {
  try {
    const data = await listTags(1)
    interestTagOptions.value = data || []
  } catch (e) {
    ElMessage.warning('活动兴趣标签字典加载失败，可稍后重试')
  }
}

function tagLabel(tag) {
  const name = tag.categoryName ? `${tag.categoryName} · ${tag.tagName}` : tag.tagName
  if (tag.reviewStatus === 2) return `${name}（审核未通过）`
  if (tag.status === 0) return `${name}（已停用）`
  return name
}

function mergeInterestTagOptions(tags) {
  const ids = new Set(interestTagOptions.value.map((item) => item.id))
  const extras = (tags || []).filter((item) => !ids.has(item.id))
  if (extras.length) {
    interestTagOptions.value = interestTagOptions.value.concat(extras)
  }
}

/** 编辑时若当前类型已停用，补充该选项，保证历史值可回显且不丢失 */
async function appendCurrentTypeIfMissing() {
  if (!form.typeId || types.value.some((t) => t.id === form.typeId)) {
    return
  }
  try {
    const current = await getActivityType(form.typeId)
    if (current) {
      types.value = types.value.concat({
        ...current,
        typeName: current.status === 0 ? `${current.typeName}（已停用）` : current.typeName
      })
    }
  } catch (e) {
    // 字典接口失败不阻断编辑，下拉暂缺当前项
  }
}

async function loadDetail() {
  loading.value = true
  try {
    const d = await getActivityDetail(route.params.id)
    if (!d.managementAllowed) {
      ElMessage.warning('当前工作组织无权编辑该活动')
      return router.replace('/activity/detail/' + route.params.id)
    }
    original.value = d
    currentOwner.value = d.creatorName || '未设置'
    form.hostOrganizationId = d.hostOrganizationId || null
    form.undertakingOrganizationIds = (d.undertakingOrganizations || []).map(o => o.id)
    form.activityName = d.activityName
    form.typeId = d.typeId
    form.description = d.description || ''
    form.location = d.location || ''
    form.startTime = d.startTime || ''
    form.endTime = d.endTime || ''
    form.signupStartTime = d.signupStartTime || ''
    form.signupEndTime = d.signupEndTime || ''
    form.maxParticipants = d.maxParticipants ?? 0
    const interestTags = d.interestTags || []
    form.interestTagIds = interestTags.map((tag) => tag.id)
    mergeInterestTagOptions(interestTags)
    editingStatus.value = d.status
    posterFileId.value = d.posterFileId || null
    posterUrl.value = d.posterUrl || ''
    initialPosterFileId.value = d.posterFileId || null
  } finally {
    loading.value = false
  }
}

// ---------- 海报上传 / 移除 ----------

const POSTER_MAX_SIZE = 5 * 1024 * 1024
const POSTER_EXTS = ['jpg', 'jpeg', 'png', 'webp']

/** 前端先做一次格式与大小校验，后端仍会再次校验 */
function beforePosterUpload(file) {
  const ext = (file.name.split('.').pop() || '').toLowerCase()
  if (!POSTER_EXTS.includes(ext)) {
    ElMessage.error('仅支持 jpg / png / webp 格式图片')
    return false
  }
  if (file.size > POSTER_MAX_SIZE) {
    ElMessage.error('海报图片不能超过 5MB')
    return false
  }
  return true
}

async function uploadPoster(options) {
  posterUploading.value = true
  posterError.value = ''
  const formData = new FormData()
  formData.append('file', options.file)
  try {
    const res = await uploadActivityPoster(formData)
    // 换图时清理上一张「本次会话上传但尚未绑定」的临时文件
    if (pendingPosterFileId && pendingPosterFileId !== initialPosterFileId.value) {
      deleteUnattachedPoster(pendingPosterFileId).catch(() => {})
    }
    posterFileId.value = res.fileId
    posterUrl.value = res.url
    pendingPosterFileId = res.fileId
    ElMessage.success('海报上传成功，保存后生效')
    if (options.onSuccess) options.onSuccess(res)
  } catch (e) {
    // 拦截器已提示具体错误；这里保留页面内提示，上传按钮可直接重试
    posterError.value = (e && e.message) || '海报上传失败，请重试'
    if (options.onError) options.onError(e)
  } finally {
    posterUploading.value = false
  }
}

function onRemovePoster() {
  const fileId = posterFileId.value
  // 只删除尚未绑定的临时上传；已绑定海报在保存时调用 removeActivityPoster
  if (fileId && fileId !== initialPosterFileId.value) {
    deleteUnattachedPoster(fileId).catch(() => {})
  }
  posterFileId.value = null
  posterUrl.value = ''
  posterError.value = ''
  if (pendingPosterFileId === fileId) {
    pendingPosterFileId = null
  }
}

/** 离开页面且未保存时，清理本次上传但未绑定的临时海报，避免孤儿文件 */
function cleanupPendingPoster() {
  if (!saved && pendingPosterFileId && pendingPosterFileId !== initialPosterFileId.value) {
    deleteUnattachedPoster(pendingPosterFileId).catch(() => {})
  }
}

onBeforeUnmount(cleanupPendingPoster)

function back() {
  cleanupPendingPoster()
  pendingPosterFileId = null
  router.push('/activity')
}

/** 任一时间变化后重跑四个字段的关联校验，及时清除/更新错误提示 */
function onTimeChange() {
  if (!formRef.value) return
  formRef.value
    .validateField(['signupStartTime', 'signupEndTime', 'startTime', 'endTime'])
    .catch(() => {})
}

function checkTimes() {
  const message = firstTimeError(form)
  if (message) {
    ElMessage.error(message)
    return false
  }
  return true
}

async function submit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  if (!partial.value && !checkTimes()) return

  submitting.value = true
  try {
    if (isEdit.value) {
      // 已发布/进行中：基础编辑只允许改简介；其余关键信息必须走「关键信息变更」
      const payload = partial.value
        ? { description: form.description }
        : {
            activityName: form.activityName,
            typeId: form.typeId,
            description: form.description,
            location: form.location,
            startTime: form.startTime,
            endTime: form.endTime,
            signupStartTime: form.signupStartTime,
            signupEndTime: form.signupEndTime,
            maxParticipants: form.maxParticipants,
            interestTagIds: form.interestTagIds
          }
      const before = original.value.undertakingOrganizations || []
      if (!partial.value && (form.hostOrganizationId !== (original.value.hostOrganizationId || null)
        || before.length !== form.undertakingOrganizationIds.length
        || before.some(o => !form.undertakingOrganizationIds.includes(o.id)))) {
        payload.hostOrganizationId = form.hostOrganizationId
        payload.undertakingOrganizationIds = form.undertakingOrganizationIds
      }
      await updateActivity(route.params.id, payload)

      // 海报变更独立于基础信息：未变化不请求；替换走 attach，移除走 remove
      const changed = (posterFileId.value || null) !== (initialPosterFileId.value || null)
      if (changed) {
        if (posterFileId.value) {
          await attachActivityPoster(route.params.id, posterFileId.value)
        } else {
          await removeActivityPoster(route.params.id)
        }
      }
      saved = true
      pendingPosterFileId = null
      ElMessage.success('修改成功')
    } else {
      await createActivity({
        attendanceMode: form.attendanceMode,
        hostOrganizationId: form.hostOrganizationId,
        undertakingOrganizationIds: form.undertakingOrganizationIds,
        ownerId: canAssign.value ? form.ownerId : userStore.userInfo.userId,
        activityName: form.activityName,
        typeId: form.typeId,
        description: form.description,
        location: form.location,
        startTime: form.startTime,
        endTime: form.endTime,
        signupStartTime: form.signupStartTime,
        signupEndTime: form.signupEndTime,
        maxParticipants: form.maxParticipants,
        interestTagIds: form.interestTagIds,
        posterFileId: posterFileId.value || null
      })
      saved = true
      pendingPosterFileId = null
      ElMessage.success('创建成功')
    }
    router.push('/activity')
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    submitting.value = false
  }
}

function buildActivityDescription(plan) {
  const description = String(plan.activityDescription || '').trim()
  const background = String(plan.backgroundAndPurpose || '').trim()
  if (!description) return background
  if (!background) return description
  const compactDescription = description.replace(/\s/g, '')
  const compactBackground = background.replace(/\s/g, '')
  // 避免模型在简介和背景目的中重复表达同一段内容
  if (compactDescription.includes(compactBackground) || compactBackground.includes(compactDescription)) {
    return description
  }
  return `${description}

背景与目的：${background}`
}

function applyAiDraft() {
  if (isEdit.value || route.query.fromAi !== '1') return
  const raw = sessionStorage.getItem('aiActivityPlanDraft')
  if (!raw) return
  try {
    const draft = JSON.parse(raw)
    const plan = draft.plan || {}
    const warnings = []

    form.activityName = plan.activityName || ''
    form.description = buildActivityDescription(plan)
    form.location = plan.timeAndLocation?.location || ''
    form.interestTagIds = Array.isArray(draft.interestTagIds)
      ? draft.interestTagIds.filter((id) => Number.isFinite(Number(id))).map(Number)
      : []
    mergeInterestTagOptions(draft.interestTags || [])
    if (draft.expectedParticipants && draft.expectedParticipants > 0) {
      form.maxParticipants = draft.expectedParticipants
    }

    // 只按显式类型编码匹配当前启用类型；不使用名称模糊匹配或猜测。
    const matchedType = draft.typeCode
      ? types.value.find((item) => item.typeCode === draft.typeCode)
      : null
    if (matchedType) {
      form.typeId = matchedType.id
    } else {
      form.typeId = null
      warnings.push('活动类型未能匹配当前启用类型，请手动选择')
    }

    aiPrefill.value = true
    aiPrefillMessage.value = (
      '已带入活动名称、简介/背景、地点、预计人数、可匹配的活动类型'
      + (form.interestTagIds.length ? `和 ${form.interestTagIds.length} 个兴趣标签` : '')
      + '；活动时间与报名时间未自动填写，人员分工、物资、预算、宣传、风险和评估未带入活动基础字段。'
      + (warnings.length ? ' ' + warnings.join('；') : '')
    )
    sessionStorage.removeItem('aiActivityPlanDraft')
    if (warnings.length) {
      ElMessage.warning(warnings.join('；'))
    } else {
      ElMessage.info('已带入 AI 策划内容，请补充活动时间和报名时间')
    }
  } catch (e) {
    sessionStorage.removeItem('aiActivityPlanDraft')
  }
}

onMounted(async () => {
  options.value = await activityOrganizationOptions()
  optionsLoaded.value = true
  if (!isEdit.value) form.hostOrganizationId = options.value.recommendedHostId || null
  await loadTypes()
  await loadInterestTags()
  if (isEdit.value) {
    await loadDetail()
    if (original.value) await appendCurrentTypeIfMissing()
  } else {
    applyAiDraft()
  }
})
</script>

<style scoped>
.form {
  max-width: 720px;
}
.tip {
  margin-left: 8px;
  color: #909399;
  font-size: 13px;
}
.time-tip {
  margin-bottom: 12px;
}
.ai-prefill-alert {
  margin-bottom: 16px;
}
.poster-field {
  width: 100%;
}
.poster-preview {
  display: flex;
  align-items: flex-end;
  gap: 12px;
  flex-wrap: wrap;
}
.poster-img {
  width: 240px;
  height: 135px;
  border-radius: 8px;
  border: 1px solid #ebeef5;
  background: #f5f7fa;
}
.poster-img-error {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: #909399;
  font-size: 13px;
  background: #f5f7fa;
}
.poster-actions {
  display: flex;
  gap: 8px;
  align-items: center;
}
.poster-tip {
  margin-top: 8px;
  color: #909399;
  font-size: 13px;
  line-height: 1.6;
}
.poster-error {
  margin-top: 6px;
  color: #f56c6c;
  font-size: 13px;
}
</style>
