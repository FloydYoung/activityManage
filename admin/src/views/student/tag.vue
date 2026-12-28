<template>
  <div v-loading="loading">
    <PageHeader
      title="我的标签"
      description="兴趣标签用于活动推荐，技能标签用于匹配活动报名条件。标签按一级分类分组，可多选或按名称搜索。"
    />

    <el-card class="section">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          placeholder="搜索兴趣或技能标签"
          clearable
          :prefix-icon="Search"
          class="search"
        />
        <span class="selected-count">
          已选兴趣 {{ form.interestTagIds.length }} 个 · 技能 {{ form.skillTagIds.length }} 个
        </span>
      </div>
    </el-card>

    <el-card class="section" header="兴趣标签">
      <template v-if="groupedInterestOptions.length">
        <div v-for="group in groupedInterestOptions" :key="group.key" class="tag-group">
          <div class="group-title">{{ group.label }}</div>
          <el-checkbox-group v-model="form.interestTagIds">
            <el-checkbox-button
              v-for="t in group.options"
              :key="t.id"
              :value="t.id"
              :disabled="t.status === 0 && !form.interestTagIds.includes(t.id)"
            >
              {{ t.tagName }}
            </el-checkbox-button>
          </el-checkbox-group>
        </div>
      </template>
      <div v-else class="empty-text">
        {{ keyword ? '没有匹配的兴趣标签' : '暂无可选兴趣标签' }}
      </div>
    </el-card>

    <el-card class="section" header="技能标签">
      <template v-if="groupedSkillOptions.length">
        <div v-for="group in groupedSkillOptions" :key="group.key" class="tag-group">
          <div class="group-title">{{ group.label }}</div>
          <el-checkbox-group v-model="form.skillTagIds">
            <el-checkbox-button
              v-for="t in group.options"
              :key="t.id"
              :value="t.id"
              :disabled="t.status === 0 && !form.skillTagIds.includes(t.id)"
            >
              {{ t.tagName }}
            </el-checkbox-button>
          </el-checkbox-group>
        </div>
      </template>
      <div v-else class="empty-text">
        {{ keyword ? '没有匹配的技能标签' : '暂无可选技能标签' }}
      </div>
    </el-card>

    <el-card class="section">
      <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      <el-button :disabled="saving" @click="loadAll">重置</el-button>
      <span class="hint">保存后以本次选择为准，未勾选的标签将被取消。</span>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { listTags } from '@/api/activity'
import { getMyTags, updateMyTags } from '@/api/studentTag'
import { groupTags } from '@/constants/tagGroups'
import PageHeader from '@/components/PageHeader.vue'

// 标签类型：1=兴趣，2=技能
const TAG_TYPE_INTEREST = 1
const TAG_TYPE_SKILL = 2

const loading = ref(false)
const saving = ref(false)
const keyword = ref('')
const interestOptions = ref([])
const skillOptions = ref([])

const form = reactive({
  interestTagIds: [],
  skillTagIds: []
})

const groupedInterestOptions = computed(() => groupTags(interestOptions.value, keyword.value))
const groupedSkillOptions = computed(() => groupTags(skillOptions.value, keyword.value))

// 拉取可选字典与本人已选标签；已关联的停用标签需补进选项，保证能回显/取消
async function loadAll() {
  const [interests, skills, mine] = await Promise.all([
    listTags(TAG_TYPE_INTEREST),
    listTags(TAG_TYPE_SKILL),
    getMyTags()
  ])
  const interestMine = mine?.interestTags || []
  const skillMine = mine?.skillTags || []
  interestOptions.value = mergeOptions(interests || [], interestMine)
  skillOptions.value = mergeOptions(skills || [], skillMine)
  form.interestTagIds = interestMine.map((t) => t.id)
  form.skillTagIds = skillMine.map((t) => t.id)
}

/** 字典只含启用标签；把已选但已停用的标签追加到选项并标注 */
function mergeOptions(options, mine) {
  const ids = new Set(options.map((t) => t.id))
  const extras = mine
    .filter((t) => !ids.has(t.id))
    .map((t) => ({ ...t, tagName: t.status === 0 ? `${t.tagName}（已停用）` : t.tagName }))
  return options.concat(extras)
}

async function handleSave() {
  saving.value = true
  try {
    await updateMyTags({
      interestTagIds: form.interestTagIds,
      skillTagIds: form.skillTagIds
    })
    ElMessage.success('标签保存成功')
    await loadAll()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await loadAll()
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
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.search {
  max-width: 320px;
}
.selected-count {
  color: #909399;
  font-size: 12px;
}
.tag-group {
  margin-bottom: 14px;
}
.tag-group:last-child {
  margin-bottom: 0;
}
.group-title {
  margin-bottom: 8px;
  color: #606266;
  font-size: 13px;
  font-weight: 600;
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
