<template>
  <div>
    <PageHeader
      title="我的课表"
      description="导入教务系统课表后，系统会在报名活动时提示时间冲突；重新导入会整体覆盖原有课表。"
    />

    <el-card class="section">
      <el-upload
        drag
        :show-file-list="false"
        :http-request="doImport"
        :before-upload="beforeImport"
        accept=".xls,.xlsx,.html,.htm"
      >
        <el-icon class="upload-icon"><UploadFilled /></el-icon>
        <div class="upload-text">将教务系统的课表文件拖到此处，或<em>点击选择文件</em></div>
        <div class="upload-tip">支持 .xls / .xlsx / .html / .htm，大小不超过 10MB；重新导入会整体覆盖原有课表</div>
      </el-upload>

      <el-alert
        v-if="importResult"
        class="import-result"
        :type="importResultType"
        :title="importResultTitle"
        :description="importResultDesc"
        show-icon
        :closable="false"
      >
        <el-button
          v-if="importResult.failCount"
          type="warning"
          link
          :loading="errorsLoading"
          @click="openErrors"
        >
          查看失败明细（{{ importResult.failCount }} 条）
        </el-button>
      </el-alert>
    </el-card>

    <!-- 导入失败明细 -->
    <el-dialog v-model="errorsVisible" title="导入失败明细" width="720px">
      <el-table v-loading="errorsLoading" :data="importErrors" border stripe max-height="420">
        <el-table-column prop="errorMessage" label="失败位置与原因" min-width="240" show-overflow-tooltip />
        <el-table-column prop="errorType" label="错误类型" width="140" align="center" />
        <el-table-column prop="rawData" label="原始单元格内容" min-width="200" show-overflow-tooltip />
      </el-table>
      <template #footer>
        <el-button @click="errorsVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 我的课表 -->
    <el-card v-loading="loading" class="section">
      <template #header>
        <div class="header">
          <span>我的课表</span>
          <span v-if="courses.length" class="header-sub">共 {{ courses.length }} 门课程</span>
        </div>
      </template>

      <el-empty v-if="!courses.length && !loading" description="尚未导入课表，请先在上方导入教务系统导出的课表文件" />

      <div v-else class="grid">
        <!-- 背景网格 -->
        <div class="cell head" style="grid-column: 1; grid-row: 1">节次</div>
        <div
          v-for="(w, i) in WEEKDAYS"
          :key="w"
          class="cell head"
          :style="{ gridColumn: i + 2, gridRow: 1 }"
        >
          {{ w }}
        </div>
        <div
          v-for="s in SECTION_COUNT"
          :key="'sec' + s"
          class="cell section"
          :style="{ gridColumn: 1, gridRow: s + 1 }"
        >
          第{{ s }}节
        </div>
        <template v-for="s in SECTION_COUNT" :key="'blank' + s">
          <div
            v-for="w in WEEKDAYS.length"
            :key="'blank' + s + '-' + w"
            class="cell blank"
            :style="{ gridColumn: w + 1, gridRow: s + 1 }"
          />
        </template>

        <!-- 课程块（与背景网格重叠，按 DOM 顺序覆盖其上） -->
        <div v-for="c in courseBlocks" :key="c.key" class="cell course" :style="c.style">
          <div v-for="(course, idx) in c.list" :key="idx" class="course-item">
            <div class="course-name" :title="course.courseName">{{ course.courseName }}</div>
            <div class="course-meta">{{ course.teacherName || '—' }}</div>
            <div class="course-meta">{{ course.classroom || '—' }}</div>
            <div class="course-meta">{{ weekText(course) }}</div>
          </div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import { importSchedule, getMySchedule, listImportErrors } from '@/api/schedule'

const SECTION_COUNT = 12
const WEEKDAYS = ['星期一', '星期二', '星期三', '星期四', '星期五', '星期六', '星期日']
const ALLOWED_EXT = ['xls', 'xlsx', 'html', 'htm']
const MAX_SIZE = 10 * 1024 * 1024

const loading = ref(false)
const courses = ref([])
const importing = ref(false)
const importResult = ref(null)
// 导入失败明细
const errorsVisible = ref(false)
const errorsLoading = ref(false)
const importErrors = ref([])

// 导入状态：2=成功 3=部分成功 4=失败（与后端 ScheduleConstants 一致）
const importResultType = computed(() => {
  const s = importResult.value?.importStatus
  if (s === 2) return 'success'
  if (s === 3) return 'warning'
  return 'error'
})

const importResultTitle = computed(() => {
  const r = importResult.value
  if (!r) return ''
  if (r.importStatus === 2) return '导入成功'
  if (r.importStatus === 3) return '部分导入成功'
  return r.errorMessage || '导入失败'
})

const importResultDesc = computed(() => {
  const r = importResult.value
  if (!r) return ''
  const base = `共解析 ${r.totalCount ?? 0} 个课程单元格：成功 ${r.successCount ?? 0} 个，失败 ${r.failCount ?? 0} 个。`
  return r.failCount ? `${base}失败单元格未导入，详见下方明细。` : base
})

/** 按「星期-开始节-结束节」聚合，同一格内的多条课程（单双周拆分）合并展示 */
const courseBlocks = computed(() => {
  const map = new Map()
  for (const c of courses.value) {
    const key = `${c.weekday}-${c.startSection}-${c.endSection}`
    if (!map.has(key)) map.set(key, [])
    map.get(key).push(c)
  }
  return [...map.entries()].map(([key, list]) => {
    const [weekday, startSection, endSection] = key.split('-').map(Number)
    return {
      key,
      list,
      style: {
        gridColumn: weekday + 1,
        gridRow: `${startSection + 1} / span ${endSection - startSection + 1}`
      }
    }
  })
})

function weekText(course) {
  const { startWeek, endWeek, weekType } = course
  if (!startWeek || !endWeek) return ''
  const range = startWeek === endWeek ? `第${startWeek}周` : `${startWeek}-${endWeek}周`
  if (weekType === 1) return `${range}(单)`
  if (weekType === 2) return `${range}(双)`
  return range
}

function extOf(name) {
  return (name.split('.').pop() || '').toLowerCase()
}

async function beforeImport(file) {
  if (!ALLOWED_EXT.includes(extOf(file.name))) {
    ElMessage.error('仅支持教务系统导出的课表文件（.xls/.xlsx/.html/.htm）')
    return false
  }
  if (file.size > MAX_SIZE) {
    ElMessage.error('文件大小不能超过10MB')
    return false
  }
  if (courses.value.length) {
    try {
      await ElMessageBox.confirm('重新导入将整体覆盖现有课表，确定继续吗？', '提示', { type: 'warning' })
    } catch (e) {
      return false
    }
  }
  return true
}

async function doImport(options) {
  importing.value = true
  try {
    const formData = new FormData()
    formData.append('file', options.file)
    const data = await importSchedule(formData)
    importResult.value = data
    if (data.importStatus === 2) {
      ElMessage.success('课表导入成功')
    } else if (data.importStatus === 3) {
      ElMessage.warning('课表部分导入成功，请核对源文件')
    }
    await loadSchedule()
  } catch (e) {
    importResult.value = null
  } finally {
    importing.value = false
  }
}

async function openErrors() {
  const importId = importResult.value?.importId
  if (!importId) return
  errorsVisible.value = true
  errorsLoading.value = true
  try {
    importErrors.value = await listImportErrors(importId)
  } catch (e) {
    importErrors.value = []
  } finally {
    errorsLoading.value = false
  }
}

async function loadSchedule() {
  loading.value = true
  try {
    courses.value = await getMySchedule()
  } catch (e) {
    courses.value = []
  } finally {
    loading.value = false
  }
}

onMounted(loadSchedule)
</script>

<style scoped>
.section {
  margin-bottom: 12px;
}
.header {
  display: flex;
  align-items: center;
  gap: 12px;
}
.header-sub {
  color: #909399;
  font-size: 13px;
}
.upload-icon {
  font-size: 48px;
  color: #c0c4cc;
}
.upload-text {
  color: #606266;
  font-size: 14px;
}
.upload-text em {
  color: var(--brand-700);
  font-style: normal;
}
.upload-tip {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
}
.import-result {
  margin-top: 12px;
}
.grid {
  display: grid;
  grid-template-columns: 64px repeat(7, minmax(0, 1fr));
  grid-template-rows: 36px repeat(12, 72px);
  gap: 1px;
  background-color: #dcdfe6;
  border: 1px solid #dcdfe6;
}
.cell {
  background-color: #fff;
  overflow: hidden;
}
.cell.head {
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  font-size: 13px;
  background-color: #f5f7fa;
}
.cell.section {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #909399;
  background-color: #f5f7fa;
}
.cell.blank {
  background-color: #fff;
}
.cell.course {
  padding: 4px;
  background-color: var(--brand-50);
  border-left: 3px solid var(--brand-700);
  overflow-y: auto;
}
.course-item + .course-item {
  margin-top: 4px;
  padding-top: 4px;
  border-top: 1px dashed var(--brand-100);
}
.course-name {
  font-size: 12px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.course-meta {
  font-size: 11px;
  color: #606266;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
