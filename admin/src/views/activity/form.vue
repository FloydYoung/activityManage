<template>
  <div>
    <el-card v-loading="loading">
      <template #header>
        <span>{{ isEdit ? '编辑活动' : '创建活动' }}</span>
      </template>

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
          title="该活动已发布/进行中，仅可修改简介与地点"
          style="margin-bottom:16px"
        />

        <el-form-item label="活动标题" prop="activityName">
          <el-input v-model="form.activityName" placeholder="请输入活动标题" maxlength="100" :disabled="partial" />
        </el-form-item>

        <el-form-item label="活动类型" prop="typeId">
          <el-select v-model="form.typeId" placeholder="请选择活动类型" style="width:100%" :disabled="partial">
            <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="活动简介" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入活动简介" maxlength="1000" />
        </el-form-item>

        <el-form-item label="活动地点" prop="location">
          <el-input v-model="form.location" placeholder="请输入活动地点" maxlength="200" />
        </el-form-item>

        <el-form-item label="活动开始时间" prop="startTime">
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            placeholder="选择开始时间"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width:100%"
            :disabled="partial"
          />
        </el-form-item>

        <el-form-item label="活动结束时间" prop="endTime">
          <el-date-picker
            v-model="form.endTime"
            type="datetime"
            placeholder="选择结束时间"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width:100%"
            :disabled="partial"
          />
        </el-form-item>

        <el-form-item label="报名开始时间" prop="signupStartTime">
          <el-date-picker
            v-model="form.signupStartTime"
            type="datetime"
            placeholder="选择报名开始时间"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width:100%"
            :disabled="partial"
          />
        </el-form-item>

        <el-form-item label="报名截止时间" prop="signupEndTime">
          <el-date-picker
            v-model="form.signupEndTime"
            type="datetime"
            placeholder="选择报名截止时间"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width:100%"
            :disabled="partial"
          />
        </el-form-item>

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
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getActivityDetail, createActivity, updateActivity, pageActivityTypes } from '@/api/activity'
import { ACTIVITY_STATUS, statusName } from '@/constants/activity'

const route = useRoute()
const router = useRouter()

const isEdit = computed(() => !!route.params.id)

const loading = ref(false)
const submitting = ref(false)
const types = ref([])
const editingStatus = ref(null)

const formRef = ref()
const form = reactive({
  activityName: '',
  typeId: null,
  description: '',
  location: '',
  startTime: '',
  endTime: '',
  signupStartTime: '',
  signupEndTime: '',
  maxParticipants: 0
})

const rules = {
  activityName: [{ required: true, message: '请输入活动标题', trigger: 'blur' }],
  typeId: [{ required: true, message: '请选择活动类型', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [{ required: true, message: '请选择结束时间', trigger: 'change' }],
  signupStartTime: [{ required: true, message: '请选择报名开始时间', trigger: 'change' }],
  signupEndTime: [{ required: true, message: '请选择报名截止时间', trigger: 'change' }],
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

// 已发布/进行中：仅可改简介与地点
const partial = computed(
  () => editingStatus.value === ACTIVITY_STATUS.PUBLISHED || editingStatus.value === ACTIVITY_STATUS.IN_PROGRESS
)
// 待审核/已结束/已取消：不可编辑
const locked = computed(
  () => isEdit.value && editingStatus.value !== null && !partial.value && editingStatus.value !== ACTIVITY_STATUS.DRAFT
)

async function loadTypes() {
  const data = await pageActivityTypes({ pageNum: 1, pageSize: 100 })
  types.value = data.rows
}

async function loadDetail() {
  loading.value = true
  try {
    const d = await getActivityDetail(route.params.id)
    form.activityName = d.activityName
    form.typeId = d.typeId
    form.description = d.description || ''
    form.location = d.location || ''
    form.startTime = d.startTime || ''
    form.endTime = d.endTime || ''
    form.signupStartTime = d.signupStartTime || ''
    form.signupEndTime = d.signupEndTime || ''
    form.maxParticipants = d.maxParticipants ?? 0
    editingStatus.value = d.status
  } finally {
    loading.value = false
  }
}

function back() {
  router.push('/activity')
}

function checkTimes() {
  const { startTime, endTime, signupStartTime, signupEndTime } = form
  if (signupStartTime && signupEndTime && signupStartTime >= signupEndTime) {
    ElMessage.error('报名开始时间必须早于报名截止时间')
    return false
  }
  if (signupEndTime && startTime && signupEndTime > startTime) {
    ElMessage.error('报名截止时间不能晚于活动开始时间')
    return false
  }
  if (startTime && endTime && startTime >= endTime) {
    ElMessage.error('活动开始时间必须早于结束时间')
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
      const payload = partial.value
        ? { description: form.description, location: form.location }
        : {
            activityName: form.activityName,
            typeId: form.typeId,
            description: form.description,
            location: form.location,
            startTime: form.startTime,
            endTime: form.endTime,
            signupStartTime: form.signupStartTime,
            signupEndTime: form.signupEndTime,
            maxParticipants: form.maxParticipants
          }
      await updateActivity(route.params.id, payload)
      ElMessage.success('修改成功')
    } else {
      await createActivity({
        activityName: form.activityName,
        typeId: form.typeId,
        description: form.description,
        location: form.location,
        startTime: form.startTime,
        endTime: form.endTime,
        signupStartTime: form.signupStartTime,
        signupEndTime: form.signupEndTime,
        maxParticipants: form.maxParticipants
      })
      ElMessage.success('创建成功')
    }
    router.push('/activity')
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadTypes()
  if (isEdit.value) {
    loadDetail()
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
</style>
