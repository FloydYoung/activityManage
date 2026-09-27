<template>
  <div v-loading="loading">
    <el-card class="tip-card">
      <div class="tip-text">
        选择你的兴趣与技能标签，系统会据此为你推荐更合适的活动，也可以让活动负责人了解你的技能特长。
      </div>
    </el-card>

    <el-card class="section" header="兴趣标签">
      <el-checkbox-group v-model="form.interestTagIds">
        <el-checkbox-button v-for="t in interestOptions" :key="t.id" :value="t.id">
          {{ t.tagName }}
        </el-checkbox-button>
      </el-checkbox-group>
      <div v-if="!interestOptions.length" class="empty-text">暂无可选兴趣标签</div>
    </el-card>

    <el-card class="section" header="技能标签">
      <el-checkbox-group v-model="form.skillTagIds">
        <el-checkbox-button v-for="t in skillOptions" :key="t.id" :value="t.id">
          {{ t.tagName }}
        </el-checkbox-button>
      </el-checkbox-group>
      <div v-if="!skillOptions.length" class="empty-text">暂无可选技能标签</div>
    </el-card>

    <el-card class="section">
      <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      <el-button :disabled="saving" @click="loadMyTags">重置</el-button>
      <span class="hint">保存后以本次选择为准，未勾选的标签将被取消。</span>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listTags } from '@/api/activity'
import { getMyTags, updateMyTags } from '@/api/studentTag'

// 标签类型：1=兴趣，2=技能
const TAG_TYPE_INTEREST = 1
const TAG_TYPE_SKILL = 2

const loading = ref(false)
const saving = ref(false)
const interestOptions = ref([])
const skillOptions = ref([])

const form = reactive({
  interestTagIds: [],
  skillTagIds: []
})

async function loadOptions() {
  const [interests, skills] = await Promise.all([listTags(TAG_TYPE_INTEREST), listTags(TAG_TYPE_SKILL)])
  interestOptions.value = interests || []
  skillOptions.value = skills || []
}

// 回显本人已有标签
async function loadMyTags() {
  const data = await getMyTags()
  form.interestTagIds = (data?.interestTags || []).map((t) => t.id)
  form.skillTagIds = (data?.skillTags || []).map((t) => t.id)
}

async function handleSave() {
  saving.value = true
  try {
    await updateMyTags({
      interestTagIds: form.interestTagIds,
      skillTagIds: form.skillTagIds
    })
    ElMessage.success('标签保存成功')
    await loadMyTags()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await loadOptions()
    await loadMyTags()
  } catch (e) {
    // 拦截器已提示
  } finally {
    loading.value = false
  }
})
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
.section {
  margin-bottom: 12px;
}
.section :deep(.el-checkbox-button) {
  margin: 0 8px 8px 0;
}
.empty-text {
  color: #909399;
  font-size: 13px;
}
.hint {
  margin-left: 12px;
  color: #909399;
  font-size: 12px;
}
</style>
