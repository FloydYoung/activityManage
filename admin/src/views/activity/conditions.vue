<template>
  <div>
    <PageHeader
      title="活动条件配置"
      description="按专业、年级、班级与技能限制报名范围；不选择任何条件表示不限制，仅草稿状态可配置。"
      back
      @back="back"
    >
      <el-tag v-if="ready" :type="statusTagType(status)">{{ statusName(status) }}</el-tag>
    </PageHeader>

    <el-card v-loading="loading">

      <el-alert
        v-if="ready"
        type="info"
        show-icon
        :closable="false"
        title="报名条件说明"
        :description="`活动：${activityName}。不选择任何专业/年级/班级/技能表示不限制；仅草稿状态可配置。`"
        style="margin-bottom:16px"
      />

      <!-- 学生只读：条件编辑仅管理员与活动负责人可用 -->
      <template v-if="ready && !canEdit">
        <el-descriptions :column="1" border class="form">
          <el-descriptions-item label="专业">{{ joinOr(conditionNames.major) }}</el-descriptions-item>
          <el-descriptions-item label="年级">{{ joinOr(conditionNames.grade) }}</el-descriptions-item>
          <el-descriptions-item label="班级">{{ joinOr(conditionNames.cls) }}</el-descriptions-item>
          <el-descriptions-item label="技能标签">{{ joinOr(conditionNames.skill) }}</el-descriptions-item>
        </el-descriptions>
        <el-form-item style="margin-top:16px">
          <el-button @click="back">返回</el-button>
        </el-form-item>
      </template>

      <el-result
        v-else-if="ready && locked"
        icon="warning"
        title="当前状态不可配置条件"
        :sub-title="`活动处于「${statusName(status)}」状态，仅草稿状态可配置报名条件。`"
      >
        <template #extra>
          <el-button type="primary" @click="back">返回列表</el-button>
        </template>
      </el-result>

      <el-form v-else-if="ready" ref="formRef" :model="form" label-width="90px" class="form">
        <el-form-item label="专业">
          <el-select
            v-model="form.majorIds"
            multiple
            collapse-tags
            clearable
            placeholder="不选择表示不限制专业"
            style="width:100%"
            @change="onMajorChange"
          >
            <el-option v-for="m in majors" :key="m.id" :label="m.majorName" :value="m.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="年级">
          <el-select
            v-model="form.gradeIds"
            multiple
            collapse-tags
            clearable
            placeholder="不选择表示不限制年级；选择专业后仅显示该专业年级"
            style="width:100%"
            @change="onGradeChange"
          >
            <el-option v-for="g in filteredGrades" :key="g.id" :label="g.gradeName" :value="g.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="班级">
          <el-select
            v-model="form.classIds"
            multiple
            collapse-tags
            clearable
            placeholder="不选择表示不限制班级；选择年级后仅显示该年级班级"
            style="width:100%"
          >
            <el-option v-for="c in filteredClasses" :key="c.id" :label="c.className" :value="c.id" />
          </el-select>
        </el-form-item>

        <el-form-item label="技能标签">
          <el-select
            v-model="form.skillIds"
            multiple
            collapse-tags
            filterable
            clearable
            placeholder="不选择表示不限制技能，可输入名称搜索"
            style="width:100%"
          >
            <el-option-group
              v-for="group in groupedSkillTags"
              :key="group.key"
              :label="group.label"
            >
              <el-option
                v-for="t in group.options"
                :key="t.id"
                :label="t.tagName"
                :value="t.id"
                :disabled="t.status === 0 && !form.skillIds.includes(t.id)"
              />
            </el-option-group>
          </el-select>
          <div class="field-hint">技能标签按方向分组，可多选；留空表示不限制。</div>
        </el-form-item>

        <el-form-item>
          <el-button @click="back">返回</el-button>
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
import { getActivityDetail, saveActivityConditions, getConditionOptions } from '@/api/activity'
import { ACTIVITY_STATUS, statusName, statusTagType } from '@/constants/activity'
import PageHeader from '@/components/PageHeader.vue'
import { groupTags } from '@/constants/tagGroups'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const submitting = ref(false)
const ready = ref(false)

const activityName = ref('')
const status = ref(null)

const majors = ref([])
const grades = ref([])
const classes = ref([])
const skillTags = ref([])
// 已有技能条件标签明细（用于保留已停用标签；停用标签不允许新增）
const conditionSkillDetails = ref([])
// 条件名称（只读展示用，由后端随详情一并返回）
const conditionNames = ref({ major: [], grade: [], cls: [], skill: [] })

const form = reactive({ majorIds: [], gradeIds: [], classIds: [], skillIds: [] })

const locked = computed(() => status.value !== null && status.value !== ACTIVITY_STATUS.DRAFT)

// 联合承办组织可查看条件，编辑资格由后端结合主办范围及负责人授权判断。
const canEdit = ref(false)

// 专业 → 年级 → 班级 级联：已选专业/年级为空时展示全部，否则只展示从属的年级/班级
const filteredGrades = computed(() => {
  if (form.majorIds.length === 0) return grades.value
  return grades.value.filter((g) => form.majorIds.includes(g.majorId))
})
const filteredClasses = computed(() => {
  if (form.gradeIds.length === 0) return classes.value
  return classes.value.filter((c) => form.gradeIds.includes(c.gradeId))
})

// 展示分组只影响下拉结构，提交的仍是原始 tag_id
const groupedSkillTags = computed(() => groupTags(skillTags.value))

// 清除不再属于已选专业的年级，并级联清除对应班级
function onMajorChange() {
  form.gradeIds = form.gradeIds.filter((gid) => {
    const g = grades.value.find((x) => x.id === gid)
    return g && form.majorIds.includes(g.majorId)
  })
  form.classIds = form.classIds.filter((cid) => {
    const c = classes.value.find((x) => x.id === cid)
    return c && form.gradeIds.includes(c.gradeId)
  })
}

// 清除不再属于已选年级的班级
function onGradeChange() {
  form.classIds = form.classIds.filter((cid) => {
    const c = classes.value.find((x) => x.id === cid)
    return c && form.gradeIds.includes(c.gradeId)
  })
}

async function loadDetail() {
  loading.value = true
  try {
    const d = await getActivityDetail(route.params.id)
    activityName.value = d.activityName
    canEdit.value = d.managementAllowed === true
    status.value = d.status
    const c = d.conditions || {}
    // ID 用于编辑回填
    form.majorIds = c.majorIds || []
    form.gradeIds = c.gradeIds || []
    form.classIds = c.classIds || []
    form.skillIds = c.skillIds || []
    conditionSkillDetails.value = c.skillTagDetails || []
    // 名称用于只读展示
    conditionNames.value = {
      major: c.majorNames || [],
      grade: c.gradeNames || [],
      cls: c.classNames || [],
      skill: c.skillNames || []
    }
  } finally {
    loading.value = false
    ready.value = true
  }
}

// 字典来源改为 /activity/condition/options（ADMIN + 负责人可用），
// 不再调用仅 ADMIN 可用的 /system/major|grade|class，避免负责人打开本页 403
async function loadOptions() {
  const options = await getConditionOptions()
  majors.value = options?.majors || []
  grades.value = options?.grades || []
  classes.value = options?.classes || []
  skillTags.value = options?.skillTags || []
  mergeExistingDisabledSkillTags()
}

/**
 * 已关联的停用技能标签需要继续回显，且允许取消；
 * 新的停用标签不会出现在可选列表中（后端同样校验）。
 */
function mergeExistingDisabledSkillTags() {
  const optionIds = new Set(skillTags.value.map((t) => t.id))
  const extras = conditionSkillDetails.value
    .filter((t) => form.skillIds.includes(t.id) && !optionIds.has(t.id))
    .map((t) => ({ ...t, tagName: t.status === 0 ? `${t.tagName}（已停用）` : t.tagName }))
  if (extras.length) {
    skillTags.value = skillTags.value.concat(extras)
  }
}

function joinOr(names) {
  return names && names.length ? names.join('、') : '不限制'
}

function back() {
  router.push('/activity')
}

async function submit() {
  submitting.value = true
  try {
    await saveActivityConditions(route.params.id, {
      majorIds: form.majorIds,
      gradeIds: form.gradeIds,
      classIds: form.classIds,
      skillIds: form.skillIds
    })
    ElMessage.success('保存成功')
    router.push('/activity')
  } catch (e) {
    // 错误提示已由响应拦截器统一处理
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  try {
    await loadDetail()
    if (canEdit.value) {
      await loadOptions()
    }
  } catch (e) {
    // 错误提示已由响应拦截器统一处理，此处仅避免整页加载中断
  }
})
</script>

<style scoped>
.header {
  display: flex;
  align-items: center;
}
.form {
  max-width: 720px;
}
.field-hint {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
}
</style>
