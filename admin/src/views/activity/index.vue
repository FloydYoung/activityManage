<template>
  <div>
    <PageHeader
      :title="stageView?.title || (isOwner ? '我的活动' : '活动列表')"
      description="按主办、承办组织查找活动。可操作的活动由当前工作组织和负责人授权决定。"
    >
      <template #actions>
        <template v-if="canWrite">
          <el-button v-if="isOwner" @click="router.push('/ai/planner')">AI 活动策划</el-button>
          <el-button :icon="Download" :loading="exporting" @click="handleExport">导出 Excel</el-button>
          <el-button type="primary" :icon="Plus" @click="openCreate">新建活动</el-button>
        </template>
      </template>
    </PageHeader>

    <div class="page-stack">
    <!-- 筛选栏 -->
    <el-card class="filter-card">
      <el-form :inline="true" :model="query" @submit.prevent>
        <el-form-item label="关键词">
          <el-input v-model="query.keyword" placeholder="活动名称" clearable style="width:160px" @keyup.enter="handleSearch" />
        </el-form-item>
        <el-form-item label="活动类型">
          <el-select v-model="query.typeId" placeholder="全部" clearable style="width:140px">
            <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!stageView || route.query.view==='attendance'" label="状态" >
          <el-select v-model="query.status" placeholder="全部" clearable style="width:120px">
            <el-option v-for="s in statusOptions" :key="s.value" :label="s.label" :value="s.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="组织名称">
          <el-input v-model="query.organizationName" clearable placeholder="主办或承办组织" style="width:160px" @keyup.enter="handleSearch" />
        </el-form-item>
        <template v-if="canWrite">
          <el-form-item label="主办组织">
            <el-select v-model="query.hostOrganizationId" clearable filterable placeholder="全部" style="width:200px">
              <el-option v-for="o in organizations" :key="o.id" :label="o.orgName + ' · ' + o.orgCode" :value="o.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="承办组织">
            <el-select v-model="query.undertakingOrganizationId" clearable filterable placeholder="全部" style="width:200px">
              <el-option v-for="o in organizations.filter(o => o.orgType !== 'SCHOOL')" :key="o.id" :label="o.orgName + ' · ' + o.orgCode" :value="o.id" />
            </el-select>
          </el-form-item>
        </template>
        <el-form-item label="开始时间">
          <el-date-picker
            v-model="query.timeRange"
            type="datetimerange"
            format="YYYY-MM-DD HH:mm"
            value-format="YYYY-MM-DDTHH:mm"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            style="width:340px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 表格 -->
    <el-card>
      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="activityName" label="活动名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="typeName" label="活动类型" width="100" align="center" />
        <el-table-column label="主办组织" min-width="145" show-overflow-tooltip>
          <template #default="{ row }">{{ row.hostOrganizationName || '待补录' }}</template>
        </el-table-column>
        <el-table-column label="负责人" width="100" align="center">
          <template #default="{ row }">
            <el-tooltip v-if="isAdmin && row.hostOrganizationId" content="点击指派/更换负责人" placement="top">
              <el-button link type="primary" size="small" @click="openOwner(row)">
                {{ row.creatorName || '未设置' }}
              </el-button>
            </el-tooltip>
            <span v-else>{{ row.creatorName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="活动时间" width="180">
          <template #default="{ row }">
            <div>{{ shortTime(row.startTime) }}</div>
            <div>至 {{ shortTime(row.endTime) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="报名时间" width="180">
          <template #default="{ row }">
            <div>{{ shortTime(row.signupStartTime) }}</div>
            <div>至 {{ shortTime(row.signupEndTime) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="人数限制" width="84" align="center">
          <template #default="{ row }">
            <span>{{ row.maxParticipants === 0 ? '不限制' : row.maxParticipants }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="130" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)">{{ row.awaitingPublication ? '待发布' : statusName(row.status) }}</el-tag>
            <el-tooltip
              v-if="isAuditRejected(row)"
              :content="row.latestRejectReason || '审核已驳回，请修改后重新提交'"
              placement="top"
            >
              <el-tag type="danger" effect="plain" class="audit-rejected-tag">审核未通过</el-tag>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="150" align="center">
          <template #default="{ row }">{{ shortTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="260" align="center" fixed="right">
          <template #default="{ row }">
            <template v-if="nextStep(row)">
              <el-button v-if="nextStep(row)[1]" type="primary" size="small" @click="router.push(nextStep(row)[1])">{{nextStep(row)[0]}}</el-button>
              <Preparation v-else :activity="row"/>
            </template>
            <el-button v-if="!isOwner || !row.awaitingPublication || !row.managementAllowed" link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button v-if="!isStudent && !isOwner" link type="primary" size="small" @click="router.push({name:'ActivityLifecycle',params:{id:row.id}})">全生命周期档案</el-button>
            <el-button v-if="row.managementAllowed && editable(row) && !isLive(row)" link size="small" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="isAdmin && row.creatorId !== userStore.userInfo.userId && row.status === ACTIVITY_STATUS.PENDING" link type="warning" size="small" @click="openAudit(row)">审核</el-button>
            <el-dropdown
              v-if="hasMoreActions(row)"
              trigger="click"
              @command="handleMoreCommand($event, row)"
            >
              <el-button link type="primary" size="small" class="more-action">
                更多<el-icon class="more-icon"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item
                    v-if="canWrite && !row.awaitingPublication && row.status === ACTIVITY_STATUS.DRAFT"
                    command="conditions"
                  >条件配置</el-dropdown-item>
                  <el-dropdown-item
                    v-if="canWrite && !row.awaitingPublication && row.status === ACTIVITY_STATUS.DRAFT"
                    command="submit"
                  >提交审核</el-dropdown-item>
                  
                  <el-dropdown-item v-if="isOwner && isLive(row)" command="change">变更申请</el-dropdown-item>
                  <el-dropdown-item v-if="canWrite && isLive(row)" command="cancel">取消活动</el-dropdown-item>
                  <el-dropdown-item v-if="canWrite && isArchivable(row)" command="archive">归档</el-dropdown-item>
                  <el-dropdown-item
                    v-if="canWrite && !row.awaitingPublication && row.status === ACTIVITY_STATUS.DRAFT"
                    divided
                    command="delete"
                  >删除草稿</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="loadData"
          @current-change="loadData"
        />
      </div>
    </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import Preparation from './Preparation.vue'
import { useRoute, useRouter } from 'vue-router'
import { Search, Refresh, Plus, Download, ArrowDown } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { activityOrganizationOptions, pageActivities, pageActivityTypes, submitActivity, deleteActivity, exportActivities } from '@/api/activity'
import { ACTIVITY_STATUS, ACTIVITY_STATUS_OPTIONS, statusName, statusTagType } from '@/constants/activity'
import { downloadTimestamp } from '@/utils/datetime'
import { downloadExcel } from '@/utils/exportExcel'
import PageHeader from '@/components/PageHeader.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const isAdmin = computed(() => userStore.organizationContext?.currentRoles?.includes('ADMIN'))
const isOwner = computed(() => userStore.userInfo?.workspace === 'OWNER')
const isStudent = computed(() => userStore.roles.includes('STUDENT'))
const canWrite = computed(() => isAdmin.value || isOwner.value)
const organizations = ref([])

const loading = ref(false)
const exporting = ref(false)
const rows = ref([])
const total = ref(0)
const types = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', hostOrganizationId: null, undertakingOrganizationId: null, organizationName: '', typeId: null, status: null, timeRange: null })

// 草稿 + 最近审核驳回 = 前端派生的「审核未通过」筛选，不新增活动状态码。
const REJECTED_FILTER = 'REJECTED'

// 学生角色不可见草稿/待审核，故状态筛选只给已发布及以上
const statusOptions = computed(() => {
  if (isStudent.value) {
    return ACTIVITY_STATUS_OPTIONS.filter((o) => o.value >= ACTIVITY_STATUS.PUBLISHED)
  }
  const options = [...ACTIVITY_STATUS_OPTIONS]
  options.splice(1, 0, { value: REJECTED_FILTER, label: '审核未通过' })
  return options
})

function isAuditRejected(row) {
  return !row.awaitingPublication && row.status === ACTIVITY_STATUS.DRAFT && row.latestAuditResult === 2
}

/** 列表与导出共用同一套筛选参数，保证导出结果与当前筛选一致 */
function buildQueryParams(includePage = true) {
  const params = {
    hostOrganizationId: query.hostOrganizationId || undefined,
    undertakingOrganizationId: query.undertakingOrganizationId || undefined,
    organizationName: query.organizationName.trim() || undefined,
    keyword: query.keyword || undefined,
    typeId: query.typeId || undefined
  }
  if (includePage) {
    params.pageNum = query.pageNum
    params.pageSize = query.pageSize
  }
  if (stageView.value && route.query.view!=='attendance') {
    params.status = stageView.value.status
    if (stageView.value.publish) params.awaitingPublication = true
  } else if (query.status === REJECTED_FILTER) {
    params.auditRejected = true
  } else {
    params.status = query.status === null ? undefined : query.status
  }
  // 后端 GET 查询参数按 ISO 格式解析 LocalDateTime（body 才走 yyyy-MM-dd HH:mm）
  if (query.timeRange && query.timeRange.length === 2) {
    params.startTime = query.timeRange[0]
    params.endTime = query.timeRange[1]
  }
  return params
}

// 草稿/已发布/进行中可编辑（发布后只能改简介，关键信息走「变更」）
function editable(row) {
  return (
    !row.awaitingPublication && row.status === ACTIVITY_STATUS.DRAFT ||
    row.status === ACTIVITY_STATUS.PUBLISHED ||
    row.status === ACTIVITY_STATUS.IN_PROGRESS
  )
}

function isLive(row) {
  return row.status === ACTIVITY_STATUS.PUBLISHED || row.status === ACTIVITY_STATUS.IN_PROGRESS
}

function isArchivable(row) {
  return row.status === ACTIVITY_STATUS.CANCELLED || (row.status === ACTIVITY_STATUS.ENDED &&
    isAdmin.value && userStore.userInfo.workspace !== 'DEPARTMENT')
}

/** 除「查看/编辑/审核」外是否还有更多操作，避免空下拉 */
function hasMoreActions(row) {
  if (!row.managementAllowed) return false
  return !row.awaitingPublication && row.status === ACTIVITY_STATUS.DRAFT || isLive(row) || isArchivable(row)
}

/** 列表只展示到分钟，减少日期换行；详情与业务数据仍保留完整时间 */
function shortTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

function handleMoreCommand(command, row) {
  if (command === 'conditions') openConditions(row)
  else if (command === 'submit') handleSubmit(row)
  else if (command === 'postpone') openAction(row, 'postpone')
  else if (command === 'change') router.push('/amendments?activity='+row.id)
  else if (command === 'cancel') openCancel(row)
  else if (command === 'archive') openAction(row, 'archive')
  else if (command === 'delete') handleDelete(row)
}

function openAction(row, action) {
  router.push(`/activity/detail/${row.id}?action=${action}`)
}

async function loadData() {
  loading.value = true
  try {
    const data = await pageActivities(buildQueryParams(true))
    rows.value = data.rows
    total.value = data.total
  } finally {
    loading.value = false
  }
}

async function loadTypes() {
  // 列表筛选只提供启用类型；历史活动仍按自身 typeName 展示
  const data = await pageActivityTypes({ pageNum: 1, pageSize: 100, status: 1 })
  types.value = data.rows
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleReset() {
  query.hostOrganizationId = null
  query.undertakingOrganizationId = null
  query.organizationName = ''
  query.keyword = ''
  query.typeId = null
  query.status = null
  query.timeRange = null
  query.pageNum = 1
  loadData()
}

/** 导出当前筛选结果，失败提示由 downloadExcel 统一处理 */
async function handleExport() {
  exporting.value = true
  try {
    const result = await exportActivities(buildQueryParams(false))
    const ok = await downloadExcel(result, `活动列表_${downloadTimestamp()}.xlsx`)
    if (ok) {
      ElMessage.success('导出成功')
    }
  } catch (e) {
    // 网络错误已由请求拦截器提示
  } finally {
    exporting.value = false
  }
}

function openCreate() {
  router.push('/activity/create')
}

function openEdit(row) {
  router.push(`/activity/edit/${row.id}`)
}

function openConditions(row) {
  router.push(`/activity/conditions/${row.id}`)
}

const stageViews = {
  publish: {title:'待确认发布',status:ACTIVITY_STATUS.DRAFT,publish:true},
  prepare: {title:'筹备中的活动与清单',status:ACTIVITY_STATUS.PUBLISHED},
  registration: {title:'报名管理',status:ACTIVITY_STATUS.PUBLISHED},
  attendance: {title:'签到管理'},
  feedback: {title:'AI 活动反馈分析',status:ACTIVITY_STATUS.ENDED}
}
const stageView = computed(() => isOwner.value && Object.hasOwn(stageViews,route.query.view) ? stageViews[route.query.view] : null)

function endedStep(row) {
  const path = '/execution?id='+row.id
  switch (row.ownerStage) {
    case 'OPEN': return ['提交总结',path+'&action=SUMMARY']
    case 'RECTIFY': return ['补充材料',path+'&action=RESUBMIT']
    case 'PENDING': return ['查看验收进度',path]
    case 'PASSED': return ['验收结果与报销',path]
    default: return ['总结与验收进度',path]
  }
}

function nextStep(row) {
  if (!isOwner.value || !row.managementAllowed) return null
  const path = '/activity/detail/'+row.id
  if (route.query.view==='attendance') return row.status>=2 ? ['签到管理','/activity/attendance/'+row.id] : null
  if (row.awaitingPublication) return ['确认发布',path]
  switch(row.status) {
    case ACTIVITY_STATUS.PUBLISHED:
      return route.query.view==='registration' ? ['管理报名',path+'?section=registration'] : ['筹备清单']
    case ACTIVITY_STATUS.IN_PROGRESS: return ['签到管理','/activity/attendance/'+row.id]
    case ACTIVITY_STATUS.ENDED:
      if (route.query.view==='feedback') return ['查看反馈入口',path+'?section=feedback']
      return endedStep(row)
    case ACTIVITY_STATUS.ARCHIVED: return ['查看档案','/activity/lifecycle/'+row.id]
    default: return null
  }
}

function openDetail(row) {
  router.push(`/activity/detail/${row.id}`)
}

function openAudit(row) {
  router.push(`/activity/detail/${row.id}?action=audit`)
}

function openOwner(row) {
  router.push(`/activity/detail/${row.id}?action=owner`)
}

function openCancel(row) {
  router.push(`/activity/detail/${row.id}?action=cancel`)
}

async function handleSubmit(row) {
  try {
    await ElMessageBox.confirm(`确定提交活动「${row.activityName}」审核吗？`, '提交审核', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await submitActivity(row.id)
    ElMessage.success('已提交审核')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除活动「${row.activityName}」吗？删除后不可恢复。`, '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteActivity(row.id)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

/** 支持从待办工作台等入口通过 URL 直接带入状态筛选，例如 /activity?status=1 */
function applyRouteQuery() {
  const rawStatus = route.query.status
  if (rawStatus === undefined || rawStatus === null || rawStatus === '') return
  const status = Number(rawStatus)
  if (Number.isInteger(status) && status >= ACTIVITY_STATUS.DRAFT && status <= ACTIVITY_STATUS.ARCHIVED) {
    query.status = status
  }
}

onMounted(() => {
  if (canWrite.value) activityOrganizationOptions().then(data => { organizations.value = data.organizations })
  applyRouteQuery()
  loadData()
  loadTypes()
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
.audit-rejected-tag {
  margin-top: 4px;
}
.more-action {
  margin-left: 12px;
}
.more-icon {
  margin-left: 2px;
  font-size: 12px;
}
</style>
