<template>
  <div class="import-page">
    <PageHeader
      title="学生名单批量导入"
      description="按模板批量创建学生账号与学籍，导入前可预览校验结果，完成后下载初始凭据与失败数据。"
      back
      @back="goBack"
    />

    <el-steps :active="step" align-center finish-status="success" class="steps">
      <el-step title="上传名单" description="下载模板并上传 xlsx" />
      <el-step title="校验预览" description="确认可导入与异常数据" />
      <el-step title="导入结果" description="下载凭据与失败数据" />
    </el-steps>

    <el-alert
      v-if="errorMessage"
      type="error"
      show-icon
      :closable="false"
      :title="errorMessage"
      class="section"
    />

    <!-- 第一步：上传 -->
    <el-card v-if="step === 0" class="section">
      <div class="toolbar">
        <div>
          <div class="card-title">1. 下载模板</div>
          <div class="hint">学号、姓名、年级、班级必填，手机号选填。专业与专业编码至少填写一项。旧模板仍可使用。</div>
          <div class="hint">重名或重码时请填写组织编码。学院直属专业填学院编码，系下专业填系编码。第二行填写说明会自动忽略。</div>
        </div>
        <el-button :icon="Download" :loading="downloading" @click="handleTemplate">下载 Excel 模板</el-button>
      </div>
      <el-divider />
      <div class="card-title">2. 上传填写后的名单</div>
      <el-upload
        class="uploader"
        drag
        accept=".xlsx"
        :auto-upload="false"
        :show-file-list="true"
        :limit="1"
        :file-list="fileList"
        :on-change="onFileChange"
        :on-remove="onFileRemove"
        :on-exceed="onExceed"
      >
        <el-icon class="upload-icon"><UploadFilled /></el-icon>
        <div class="el-upload__text">将 .xlsx 文件拖到此处，或<em>点击选择</em></div>
        <template #tip>
          <div class="el-upload__tip">仅支持 .xlsx，文件不超过 10MB，数据行不超过 1000 行；所有组织关系由后端重新校验。</div>
        </template>
      </el-upload>
      <div class="actions">
        <el-button type="primary" :loading="previewLoading" :disabled="!selectedFile" @click="handlePreview">
          上传并校验预览
        </el-button>
      </div>
    </el-card>

    <!-- 第二步：预览 -->
    <el-card v-if="step === 1 && preview" class="section">
      <div class="summary">
        <el-tag type="info">共 {{ preview.total }} 行</el-tag>
        <el-tag type="success">可导入 {{ preview.importable }}</el-tag>
        <el-tag type="warning">已存在跳过 {{ preview.skipped }}</el-tag>
        <el-tag type="danger">冲突 {{ preview.conflict }}</el-tag>
        <el-tag type="danger" effect="plain">数据异常 {{ preview.invalid }}</el-tag>
        <span class="hint">批次有效期至 {{ preview.expiresAt }}</span>
      </div>
      <el-alert
        type="info"
        show-icon
        :closable="false"
        title="确认导入只会处理“可导入”的行；已存在、冲突、数据异常的行不会自动处理，也不会覆盖现有学生。"
        class="preview-alert"
      />
      <el-table :data="preview.rows" border stripe max-height="520" class="preview-table">
        <el-table-column prop="rowNum" label="行号" width="70" align="center" />
        <el-table-column prop="studentNo" label="学号" min-width="130" show-overflow-tooltip />
        <el-table-column prop="realName" label="姓名" width="100" show-overflow-tooltip />
        <el-table-column prop="majorName" label="专业" min-width="130" show-overflow-tooltip />
        <el-table-column prop="gradeName" label="年级" width="100" />
        <el-table-column prop="className" label="班级" min-width="120" show-overflow-tooltip />
        <el-table-column label="校验结果" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="previewTagType(row.status)">{{ previewStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="message" label="说明" min-width="220" show-overflow-tooltip />
      </el-table>
      <div class="actions">
        <el-button @click="reset">重新选择文件</el-button>
        <el-button
          type="primary"
          :loading="confirming"
          :disabled="preview.importable === 0"
          @click="handleConfirm"
        >确认导入 {{ preview.importable }} 行</el-button>
      </div>
    </el-card>

    <!-- 第三步：结果 -->
    <el-card v-if="step === 2 && result" class="section">
      <div class="summary">
        <el-tag type="info">共 {{ result.total }} 行</el-tag>
        <el-tag type="success">成功 {{ result.success }}</el-tag>
        <el-tag type="warning">跳过 {{ result.skipped }}</el-tag>
        <el-tag type="danger">失败 {{ result.failed }}</el-tag>
      </div>
      <el-alert
        type="warning"
        show-icon
        :closable="false"
        title="临时密码仅在本次导入成功后可下载，请及时、安全地交付给学生；学生首次登录必须修改密码。"
        class="preview-alert"
      />
      <div class="result-actions">
        <el-button
          v-if="result.credentialsAvailable"
          type="primary"
          :icon="Download"
          :loading="downloading"
          @click="handleCredentials"
        >下载临时密码</el-button>
        <el-button
          v-if="result.failuresAvailable"
          :icon="Download"
          :loading="downloading"
          @click="handleFailures"
        >下载失败数据</el-button>
        <el-button @click="goBack">返回学生管理</el-button>
      </div>
      <el-table :data="result.rows" border stripe max-height="520">
        <el-table-column prop="rowNum" label="行号" width="70" align="center" />
        <el-table-column prop="studentNo" label="学号" min-width="130" show-overflow-tooltip />
        <el-table-column prop="realName" label="姓名" width="100" />
        <el-table-column label="结果" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="resultTagType(row.status)">{{ resultStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="message" label="说明" min-width="260" show-overflow-tooltip />
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import PageHeader from '@/components/PageHeader.vue'
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Download, UploadFilled } from '@element-plus/icons-vue'
import {
  downloadStudentImportTemplate,
  previewStudentImport,
  confirmStudentImport,
  getStudentImportResult,
  downloadStudentImportCredentials,
  downloadStudentImportFailures
} from '@/api/student'
import { downloadExcel } from '@/utils/exportExcel'

const route = useRoute()
const router = useRouter()
const step = ref(0)
const fileList = ref([])
const selectedFile = ref(null)
const preview = ref(null)
const result = ref(null)
const errorMessage = ref('')
const previewLoading = ref(false)
const confirming = ref(false)
const downloading = ref(false)

function onFileChange(file) {
  selectedFile.value = file.raw || null
  fileList.value = [file]
  errorMessage.value = ''
}

function onFileRemove() {
  selectedFile.value = null
  fileList.value = []
}

function onExceed(files) {
  if (!files.length) return
  fileList.value = []
  const file = files[0]
  fileList.value = [{ name: file.name, raw: file }]
  selectedFile.value = file
  errorMessage.value = ''
  ElMessage.info('已替换为本次选择的文件')
}

async function handleTemplate() {
  downloading.value = true
  try {
    const blob = await downloadStudentImportTemplate()
    await downloadExcel(blob, '学生名单导入模板.xlsx')
  } catch (e) {
    // 错误提示由 downloadExcel/拦截器处理
  } finally {
    downloading.value = false
  }
}

async function handlePreview() {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择 .xlsx 文件')
    return
  }
  previewLoading.value = true
  errorMessage.value = ''
  try {
    const formData = new FormData()
    formData.append('file', selectedFile.value)
    preview.value = await previewStudentImport(formData)
    step.value = 1
  } catch (e) {
    errorMessage.value = e?.message || '文件校验失败，请检查模板和数据'
  } finally {
    previewLoading.value = false
  }
}

async function handleConfirm() {
  if (!preview.value || preview.value.importable === 0) return
  try {
    await ElMessageBox.confirm(
      `将创建 ${preview.value.importable} 个新学生账号和档案，确认执行吗？`,
      '确认导入',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  confirming.value = true
  errorMessage.value = ''
  try {
    result.value = await confirmStudentImport(preview.value.sessionId)
    step.value = 2
    // 批次号写入地址栏：刷新后自动按批次重新查询结果
    router.replace({ path: route.path, query: { batch: result.value.sessionId } })
    ElMessage.success('导入处理完成')
  } catch (e) {
    errorMessage.value = e?.message || '导入失败'
  } finally {
    confirming.value = false
  }
}

async function handleCredentials() {
  downloading.value = true
  try {
    const blob = await downloadStudentImportCredentials(result.value.sessionId)
    await downloadExcel(blob, '学生账号临时密码.xlsx')
  } catch (e) {
    // 错误提示由 downloadExcel/拦截器处理
  } finally {
    downloading.value = false
  }
}

async function handleFailures() {
  downloading.value = true
  try {
    const blob = await downloadStudentImportFailures(result.value.sessionId)
    await downloadExcel(blob, '学生导入失败数据.xlsx')
  } catch (e) {
    // 错误提示由 downloadExcel/拦截器处理
  } finally {
    downloading.value = false
  }
}

function reset() {
  step.value = 0
  preview.value = null
  result.value = null
  fileList.value = []
  selectedFile.value = null
  errorMessage.value = ''
  if (route.query.batch) {
    router.replace({ path: route.path })
  }
}

onMounted(async () => {
  const batch = route.query.batch
  if (!batch) return
  try {
    result.value = await getStudentImportResult(batch)
    step.value = 2
  } catch (e) {
    errorMessage.value = e?.message || '导入批次查询失败'
  }
})

function goBack() {
  router.push('/system/student')
}

function previewStatusText(status) {
  return {
    IMPORTABLE: '可导入',
    SKIP: '已存在跳过',
    CONFLICT: '冲突',
    INVALID: '数据异常'
  }[status] || status
}

function previewTagType(status) {
  return {
    IMPORTABLE: 'success',
    SKIP: 'warning',
    CONFLICT: 'danger',
    INVALID: 'danger'
  }[status] || 'info'
}

function resultStatusText(status) {
  return {
    SUCCESS: '成功',
    SKIPPED: '跳过',
    FAILED: '失败'
  }[status] || status
}

function resultTagType(status) {
  return {
    SUCCESS: 'success',
    SKIPPED: 'warning',
    FAILED: 'danger'
  }[status] || 'info'
}
</script>

<style scoped>
.import-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.steps {
  background: #fff;
  padding: 18px 10px;
  border-radius: 6px;
}
.section {
  margin-top: 0;
}
.card-title {
  font-weight: 600;
  color: #303133;
}
.hint {
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
  line-height: 1.6;
}
.toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.uploader {
  margin-top: 12px;
}
.upload-icon {
  font-size: 42px;
  color: #c0c4cc;
}
.actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 16px;
}
.summary {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.preview-alert {
  margin-top: 12px;
  margin-bottom: 12px;
}
.preview-table {
  margin-bottom: 12px;
}
.result-actions {
  display: flex;
  gap: 10px;
  margin: 12px 0;
  flex-wrap: wrap;
}
</style>
