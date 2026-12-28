<template>
  <div>
    <PageHeader
      title="我的通知"
      description="查看与本人相关的审核结果、活动变更、报名提醒和公告，未读通知会在顶部铃铛提示。"
    >
      <template #actions>
        <el-button :disabled="!unread" @click="handleMarkAllRead">全部标为已读</el-button>
      </template>
    </PageHeader>

    <el-card v-loading="loading">
    <el-radio-group v-model="query.readStatus" style="margin-bottom:12px" @change="handleFilter">
      <el-radio-button :value="null">全部</el-radio-button>
      <el-radio-button :value="0">未读</el-radio-button>
      <el-radio-button :value="1">已读</el-radio-button>
    </el-radio-group>

    <div v-if="rows.length" class="notice-list">
      <div
        v-for="item in rows"
        :key="item.id"
        class="notice-item"
        :class="{ unread: item.readStatus === 0 }"
        @click="handleRead(item)"
      >
        <div class="notice-title">
          <el-badge is-dot :hidden="item.readStatus !== 0">
            <span>{{ item.title }}</span>
          </el-badge>
          <el-tag size="small" type="info">{{ typeName(item.noticeType) }}</el-tag>
        </div>
        <div class="notice-content">{{ item.content }}</div>
        <div class="notice-meta">
          <span>{{ item.createTime }}</span>
          <span v-if="item.readTime">已读：{{ item.readTime }}</span>
        </div>
      </div>
    </div>
    <el-empty v-else description="暂无通知" :image-size="90" />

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
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pageNotices, getUnreadCount, markNoticeRead, markAllNoticesRead } from '@/api/notice'
import PageHeader from '@/components/PageHeader.vue'

const TYPE_LABELS = {
  BUSINESS_EXCEPTION:'业务异常', ACCEPTANCE_PENDING:'活动待验收', ACCEPTANCE_RESULT:'活动验收进度', RECTIFICATION_OVERDUE:'整改超期',
  FUND_EXPENSE_PENDING:'采购报销待审批', FUND_EXPENSE_RESULT:'采购报销审批结果', FUND_EXPENSE_SUBMITTED:'采购报销已提交', FUND_EXPENSE_CLOSED:'财务结算', FUND_EXPENSE_PAID:'核销登记',
  FUND_APPLICATION_SUBMITTED:'经费已提交', FUND_APPROVAL_PENDING:'财务待审批', FUND_APPLICATION_APPROVED:'经费已核定',
  FUND_APPLICATION_REJECTED:'财务驳回', FUND_APPLICATION_RETURNED:'财务退回', FUND_ADJUSTMENT_SUBMITTED:'预算调整已提交',
  FUND_ADJUSTMENT_APPROVED:'预算调整已批准', FUND_DISBURSEMENT_COMPLETED:'拨付已登记',
  APPLICATION_SUBMITTED:'立项已提交', APPLICATION_APPROVED:'立项已通过', APPLICATION_REJECTED:'立项已驳回',
  APPLICATION_RETURNED:'立项退回修改', APPROVAL_PENDING:'立项待审批', APPROVAL_COMPLETED:'立项审批进度',
  ACTIVITY_APPROVED: '审核通过',
  ACTIVITY_REJECTED: '审核驳回',
  ACTIVITY_POSTPONED: '活动延期',
  ACTIVITY_CHANGED: '关键信息变更',
  ACTIVITY_CANCELLED: '活动取消',
  REGISTRATION_PENDING_CONFIRM: '待确认',
  REGISTRATION_AUTO_CANCELLED: '报名自动取消',
  ACTIVITY_OWNER_ASSIGNED: '负责人指派',
  ACTIVITY_OWNER_TRANSFERRED: '负责人转交',
  ACTIVITY_OWNER_REMOVED: '负责人变更',
  ANNOUNCEMENT: '公告'
}

const router = useRouter()
const loading = ref(false)
const rows = ref([])
const total = ref(0)
const unread = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, readStatus: null })

function typeName(type) {
  return TYPE_LABELS[type] || type
}

async function loadData() {
  loading.value = true
  try {
    const data = await pageNotices({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      readStatus: query.readStatus === null ? undefined : query.readStatus
    })
    rows.value = data.rows
    total.value = data.total
    unread.value = await getUnreadCount()
  } finally {
    loading.value = false
  }
}

function handleFilter() {
  query.pageNum = 1
  loadData()
}

async function handleRead(item) {
  try {
    if (item.readStatus === 0) {
      await markNoticeRead(item.id)
      await loadData()
    }
  } catch (e) {
    // 标记已读失败不阻断查看；错误提示已由拦截器处理
  }
  // 复用通知业务信息跳转活动详情；活动访问权限仍由路由守卫和后端校验
  if(item.bizType==='BUSINESS_EXCEPTION') return router.push({path:'/exceptions',query:{id:item.bizId}})
  if(item.bizType==='EXECUTION') return router.push({path:'/execution',query:{id:item.bizId}})
  if(item.noticeType?.startsWith('FUND_EXPENSE_')) return router.push({path:'/expenses',query:{id:item.bizId}})
  if (item.bizType === 'ACTIVITY_FUND' && item.bizId) return router.push({path:'/funds',query:{id:item.bizId}})
  if (item.bizType === 'ACTIVITY_APPLICATION' && item.bizId) {
    router.push({path:'/applications',query:{applicationId:item.bizId}})
    return
  }
  if (item.bizType === 'ACTIVITY' && item.bizId) {
    router.push(`/activity/detail/${item.bizId}`)
  }
}

async function handleMarkAllRead() {
  try {
    await markAllNoticesRead()
    ElMessage.success('已全部标为已读')
    await loadData()
  } catch (e) {
    // 拦截器已提示
  }
}

onMounted(loadData)
</script>

<style scoped>
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.notice-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.notice-item {
  padding: 12px 14px;
  border: 1px solid #ebeef5;
  border-radius: 4px;
  cursor: pointer;
  transition: background-color 0.2s;
}
.notice-item:hover {
  background: #f5f7fa;
}
.notice-item.unread {
  border-left: 3px solid var(--brand-600);
  background: var(--brand-50);
}
.notice-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
  color: #303133;
}
.notice-content {
  margin-top: 6px;
  color: #606266;
  font-size: 13px;
  line-height: 1.6;
}
.notice-meta {
  display: flex;
  gap: 16px;
  margin-top: 6px;
  color: #909399;
  font-size: 12px;
}
.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
