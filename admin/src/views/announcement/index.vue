<template>
  <div>
    <PageHeader
      title="公告管理"
      description="创建全院公告并定向发送到指定角色或学生，发送后可查看接收与阅读情况。"
    >
      <template #actions>
        <el-button type="primary" :icon="Plus" @click="openCreate">新建公告</el-button>
      </template>
    </PageHeader>

    <div class="page-stack">
    <el-card class="filter-card">
      <el-form :inline="true" @submit.prevent>
        <el-form-item label="标题">
          <el-input v-model="query.keyword" placeholder="公告标题" clearable style="width:200px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部" clearable style="width:120px" @change="handleSearch">
            <el-option label="草稿" :value="0" />
            <el-option label="已发送" :value="1" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="id" label="ID" width="70" align="center" />
        <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
        <el-table-column prop="targetDesc" label="发送范围" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '已发送' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="senderName" label="创建人" width="100" align="center" />
        <el-table-column prop="createTime" label="创建时间" width="160" align="center" />
        <el-table-column prop="sentAt" label="发送时间" width="160" align="center" />
        <el-table-column prop="recipientCount" label="接收" width="70" align="right" />
        <el-table-column prop="readCount" label="已读" width="70" align="right" />
        <el-table-column prop="unreadCount" label="未读" width="70" align="right" />
        <el-table-column label="已读率" width="80" align="right">
          <template #default="{ row }">{{ row.recipientCount ? row.readRate + '%' : '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button v-if="row.status === 0" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 0" link type="success" size="small" @click="handleSend(row)">发送</el-button>
            <el-button v-if="row.status === 0" link type="danger" size="small" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pagination">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="loadData"
          @current-change="loadData"
        />
      </div>
    </el-card>
    </div>

    <!-- 新建/编辑公告 -->
    <el-dialog
      v-model="formVisible"
      :title="editingId ? '编辑公告草稿' : '新建公告'"
      width="760px"
      destroy-on-close
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="90px">
        <el-form-item label="公告标题" prop="title">
          <el-input v-model="form.title" maxlength="200" show-word-limit placeholder="请输入公告标题" />
        </el-form-item>
        <el-form-item label="公告正文" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="6"
            maxlength="990"
            show-word-limit
            placeholder="请输入公告正文（最多 990 字）"
          />
        </el-form-item>
        <el-form-item label="发送范围" prop="targetScope">
          <el-select v-model="form.targetScope" style="width:220px" @change="onScopeChange">
            <el-option label="全院学生" value="ALL" />
            <el-option label="指定专业" value="MAJOR" />
            <el-option label="指定年级" value="GRADE" />
            <el-option label="指定班级" value="CLASS" />
            <el-option label="指定学生" value="STUDENT" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.targetScope !== 'ALL'" label="发送目标" prop="targetIds">
          <el-select
            v-if="form.targetScope === 'MAJOR'"
            v-model="form.targetIds"
            multiple
            filterable
            placeholder="选择专业"
            style="width:100%"
            @change="clearPreview"
          >
            <el-option v-for="m in majors" :key="m.id" :label="m.majorName" :value="m.id" />
          </el-select>
          <el-select
            v-else-if="form.targetScope === 'GRADE'"
            v-model="form.targetIds"
            multiple
            filterable
            placeholder="选择年级"
            style="width:100%"
            @change="clearPreview"
          >
            <el-option v-for="g in grades" :key="g.id" :label="`${g.gradeName}（${g.majorName}）`" :value="g.id" />
          </el-select>
          <el-select
            v-else-if="form.targetScope === 'CLASS'"
            v-model="form.targetIds"
            multiple
            filterable
            placeholder="选择班级"
            style="width:100%"
            @change="clearPreview"
          >
            <el-option v-for="c in classes" :key="c.id" :label="`${c.className}（${c.gradeName}）`" :value="c.id" />
          </el-select>
          <el-select
            v-else
            v-model="form.targetIds"
            multiple
            filterable
            remote
            :remote-method="searchStudents"
            :loading="studentLoading"
            placeholder="输入姓名或学号搜索学生"
            style="width:100%"
            @change="clearPreview"
          >
            <el-option v-for="s in studentOptions" :key="s.id" :label="s.label" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="发送目标">
          <span class="muted">全院启用且具有学生角色的学生账号</span>
        </el-form-item>
        <el-form-item>
          <el-button :loading="previewing" @click="handlePreview">预览接收人数</el-button>
        </el-form-item>
      </el-form>

      <el-alert
        v-if="previewError"
        type="error"
        show-icon
        :closable="false"
        :title="previewError"
        class="preview-alert"
      />
      <el-alert
        v-if="preview && preview.invalidTargetIds && preview.invalidTargetIds.length"
        type="warning"
        show-icon
        :closable="false"
        :title="`存在无效目标ID：${preview.invalidTargetIds.join('、')}`"
        class="preview-alert"
      />
      <div v-if="preview" class="preview-box">
        <div class="preview-summary">
          <strong>预计接收：{{ preview.recipientCount }} 人</strong>
          <span class="muted">{{ preview.targetDesc }}</span>
        </div>
        <el-table v-if="preview.samples && preview.samples.length" :data="preview.samples" size="small" border max-height="220">
          <el-table-column prop="studentNo" label="学号" width="120" />
          <el-table-column prop="realName" label="姓名" width="90" />
          <el-table-column prop="majorName" label="专业" min-width="120" show-overflow-tooltip />
          <el-table-column prop="gradeName" label="年级" width="90" />
          <el-table-column prop="className" label="班级" min-width="110" show-overflow-tooltip />
        </el-table>
        <div v-else class="muted preview-empty">当前范围暂无接收学生</div>
        <div class="muted">预览仅用于核对，发送时会重新计算接收人。</div>
      </div>

      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveDraft">保存草稿</el-button>
      </template>
    </el-dialog>

    <!-- 公告详情 -->
    <el-dialog v-model="detailVisible" title="公告详情" width="760px" destroy-on-close>
      <template v-if="detail">
        <el-alert
          v-if="detail.recipientCountMismatch"
          type="warning"
          show-icon
          :closable="false"
          title="接收人数与通知明细不一致，请核查数据"
          class="preview-alert"
        />
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="标题" :span="2">{{ detail.title }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="detail.status === 1 ? 'success' : 'info'">
              {{ detail.status === 1 ? '已发送' : '草稿' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="创建人">{{ detail.senderName }}</el-descriptions-item>
          <el-descriptions-item label="发送范围" :span="2">{{ detail.targetDesc }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createTime }}</el-descriptions-item>
          <el-descriptions-item label="发送时间">{{ detail.sentAt || '—' }}</el-descriptions-item>
          <el-descriptions-item label="接收人数">{{ detail.recipientCount }}</el-descriptions-item>
          <el-descriptions-item label="已读人数">{{ detail.readCount }}</el-descriptions-item>
          <el-descriptions-item label="未读人数">{{ detail.unreadCount }}</el-descriptions-item>
          <el-descriptions-item label="已读率">{{ detail.recipientCount ? detail.readRate + '%' : '—' }}</el-descriptions-item>
          <el-descriptions-item label="正文" :span="2">
            <div class="content-view">{{ detail.content }}</div>
          </el-descriptions-item>
        </el-descriptions>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  pageAnnouncements,
  getAnnouncement,
  createAnnouncement,
  updateAnnouncement,
  deleteAnnouncement,
  previewAnnouncement,
  sendAnnouncement
} from '@/api/announcement'
import { listMajors } from '@/api/major'
import { listGrades } from '@/api/grade'
import { listClasses } from '@/api/class'
import { pageStudent, getStudent } from '@/api/student'

const loading = ref(false)
const saving = ref(false)
const previewing = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', status: null })

const formVisible = ref(false)
const formRef = ref()
const editingId = ref(null)
const form = reactive({ title: '', content: '', targetScope: 'ALL', targetIds: [] })
const formRules = {
  title: [{ required: true, message: '请输入公告标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入公告正文', trigger: 'blur' }],
  targetScope: [{ required: true, message: '请选择发送范围', trigger: 'change' }],
  targetIds: [
    {
      validator: (_rule, value, callback) => {
        if (form.targetScope !== 'ALL' && (!value || !value.length)) {
          callback(new Error('请选择发送目标'))
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ]
}

const majors = ref([])
const grades = ref([])
const classes = ref([])
const studentOptions = ref([])
const studentLoading = ref(false)

const preview = ref(null)
const previewError = ref('')
const detailVisible = ref(false)
const detail = ref(null)

async function loadData() {
  loading.value = true
  try {
    const data = await pageAnnouncements({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      status: query.status === null ? undefined : query.status
    })
    rows.value = data.rows
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadOptions() {
  const [majorList, gradeList, classList] = await Promise.all([
    listMajors(),
    listGrades(),
    listClasses()
  ])
  majors.value = majorList
  grades.value = gradeList
  classes.value = classList
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.keyword = ''
  query.status = null
  query.pageNum = 1
  loadData()
}

function clearPreview() {
  preview.value = null
  previewError.value = ''
}

function openCreate() {
  editingId.value = null
  Object.assign(form, { title: '', content: '', targetScope: 'ALL', targetIds: [] })
  studentOptions.value = []
  clearPreview()
  formVisible.value = true
}

function onScopeChange() {
  form.targetIds = []
  studentOptions.value = []
  clearPreview()
}

async function searchStudents(keyword) {
  studentLoading.value = true
  try {
    const data = await pageStudent({ pageNum: 1, pageSize: 20, keyword: keyword || undefined })
    const selected = studentOptions.value.filter((item) => form.targetIds.includes(item.id))
    const fetched = (data.rows || []).map((item) => ({
      id: item.id,
      label: `${item.realName || item.username}（${item.studentNo}）`
    }))
    const merged = [...selected]
    fetched.forEach((item) => {
      if (!merged.some((x) => x.id === item.id)) merged.push(item)
    })
    studentOptions.value = merged
  } catch (e) {
    // 拦截器已提示
  } finally {
    studentLoading.value = false
  }
}

async function loadSelectedStudentLabels(ids) {
  const options = []
  for (const id of ids || []) {
    try {
      const student = await getStudent(id)
      options.push({
        id,
        label: `${student.realName || student.username}（${student.studentNo}）`
      })
    } catch (e) {
      options.push({ id, label: `学生 #${id}` })
    }
  }
  studentOptions.value = options
}

async function openEdit(row) {
  try {
    const data = await getAnnouncement(row.id)
    editingId.value = row.id
    Object.assign(form, {
      title: data.title,
      content: data.content,
      targetScope: data.targetScope,
      targetIds: data.targetIds || []
    })
    if (data.targetScope === 'STUDENT') {
      await loadSelectedStudentLabels(form.targetIds)
    } else {
      studentOptions.value = []
    }
    clearPreview()
    formVisible.value = true
  } catch (e) {
    // 拦截器已提示
  }
}

async function handlePreview() {
  previewError.value = ''
  preview.value = null
  if (form.targetScope !== 'ALL' && (!form.targetIds || !form.targetIds.length)) {
    previewError.value = '请选择发送目标'
    return
  }
  previewing.value = true
  try {
    preview.value = await previewAnnouncement({
      targetScope: form.targetScope,
      targetIds: form.targetScope === 'ALL' ? [] : form.targetIds
    })
  } catch (e) {
    previewError.value = e?.message || '预览失败'
  } finally {
    previewing.value = false
  }
}

async function saveDraft() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  if (form.targetScope !== 'ALL' && (!form.targetIds || !form.targetIds.length)) {
    ElMessage.warning('请选择发送目标')
    return
  }
  saving.value = true
  try {
    const payload = {
      title: form.title,
      content: form.content,
      targetScope: form.targetScope,
      targetIds: form.targetScope === 'ALL' ? [] : form.targetIds
    }
    if (editingId.value) {
      await updateAnnouncement(editingId.value, payload)
      ElMessage.success('公告草稿已更新')
    } else {
      await createAnnouncement(payload)
      ElMessage.success('公告草稿已保存')
    }
    formVisible.value = false
    await loadData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function handleSend(row) {
  try {
    const previewResult = await previewAnnouncement({
      targetScope: row.targetScope,
      targetIds: row.targetIds || []
    })
    await ElMessageBox.confirm(
      `公告「${row.title}」将发送给 ${previewResult.recipientCount} 人（${previewResult.targetDesc}）。发送后不能修改或撤回，确认发送吗？`,
      '确认发送公告',
      { type: 'warning' }
    )
  } catch (e) {
    if (e?.message) ElMessage.warning(e.message)
    return
  }
  try {
    await sendAnnouncement(row.id)
    ElMessage.success('公告已发送')
    await loadData()
    if (detailVisible.value && detail.value?.id === row.id) {
      await openDetail({ id: row.id })
    }
  } catch (e) {
    // 拦截器已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除公告草稿「${row.title}」吗？`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteAnnouncement(row.id)
    ElMessage.success('公告草稿已删除')
    await loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

async function openDetail(row) {
  try {
    detail.value = await getAnnouncement(row.id)
    detailVisible.value = true
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(() => {
  loadData()
  loadOptions()
})
</script>

<style scoped>
.filter-card {
  margin-bottom: 12px;
}
.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
.preview-alert {
  margin-bottom: 10px;
}
.preview-box {
  padding: 12px;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  background: #fafbfc;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.preview-summary {
  display: flex;
  gap: 12px;
  align-items: baseline;
}
.preview-empty {
  padding: 10px 0;
}
.muted {
  color: #909399;
  font-size: 12px;
}
.content-view {
  white-space: pre-wrap;
  line-height: 1.7;
}
</style>
