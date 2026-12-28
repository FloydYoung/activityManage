<template>
  <div v-loading="loading">
    <SpecialGrants :activity="Number(route.params.id)" />
    <PageHeader
      title="活动详情"
      description="查看活动基本信息、报名条件与报名/签到/评价/成果记录；操作权限由当前角色和活动负责人决定。"
      back
      @back="back"
    >
      <template v-if="ready">
        <Preparation v-if="!isStudent && (isOwner || isAdmin) && detail.status>=ACTIVITY_STATUS.PUBLISHED"
          :key="detail.id" :activity="detail" />
        <el-button v-if="detail.executionStage && !isStudent" type="primary" plain @click="router.push('/execution?id='+detail.id)">
          {{ ({OPEN:'活动总结',PENDING:'待成果验收',RECTIFY:'待补充材料',PASSED:'成果已验收',ARCHIVED:'已归档'})[detail.executionStage] }}
        </el-button>
        <el-button v-if="!isStudent" type="primary" plain @click="router.push({name:'ActivityLifecycle',params:{id:route.params.id}})">全生命周期档案</el-button>
        <el-tag :type="statusTagType(detail.status)">{{ detail.awaitingPublication ? '待发布' : statusName(detail.status) }}</el-tag>
        <el-tooltip
          v-if="isAuditRejected"
          :content="detail.latestRejectReason || '审核已驳回，请修改后重新提交'"
          placement="top"
        >
          <el-tag type="danger" effect="plain">审核未通过</el-tag>
        </el-tooltip>
        <el-tag v-else-if="isAuditApproved" type="success" effect="plain">审核通过</el-tag>
      </template>
    </PageHeader>

    <template v-if="ready">
      <!-- 基本信息 -->
      <el-card class="section">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="活动名称">{{ detail.activityName }}</el-descriptions-item>
          <el-descriptions-item label="签到模式">{{ detail.attendanceMode === 'CHECK_IN_OUT' ? '签到及签退' : '单次签到' }}</el-descriptions-item>
          <el-descriptions-item label="强制参与">{{ detail.forceParticipation ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.forceParticipation" label="强制参与范围" :span="2">{{ detail.participationScopes?.map(s=>s.scopeType==='SCHOOL'?'全校 · '+s.name:s.name).join('；') || '未配置' }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.forceParticipation" label="预计参与人数">{{ detail.participation?.expected }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.participation" label="自动报名 / 有效报名">{{ detail.participation.automatic }} / {{ detail.participation.registered }}</el-descriptions-item>
          <el-descriptions-item label="活动类型">{{ detail.typeName }}</el-descriptions-item>
          <el-descriptions-item label="主办组织">{{ detail.hostOrganizationName || '历史活动待补录' }}</el-descriptions-item>
          <el-descriptions-item label="承办组织">{{ (detail.undertakingOrganizations || []).map(o => o.orgName).join('、') || '—' }}</el-descriptions-item>
          <el-descriptions-item label="负责人">
            <span>{{ detail.creatorName || '—' }}</span>
            <el-button
              v-if="isAdmin && detail.hostOrganizationId"
              link
              type="primary"
              size="small"
              class="owner-action"
              @click="openOwnerDialog"
            >指派/更换</el-button>
            <span v-if="isAdmin && !detail.hostOrganizationId" style="color:var(--el-text-color-secondary)">
              需先补录主办组织才能转交
            </span>
            <el-button
              v-if="canOperate"
              link
              size="small"
              class="owner-action"
              @click="openOwnerHistory"
            >变更记录</el-button>
          </el-descriptions-item>
          <el-descriptions-item label="最大人数">{{ detail.maxParticipants === 0 ? '不限制' : detail.maxParticipants }}</el-descriptions-item>
          <el-descriptions-item label="活动时间">{{ detail.startTime }} 至 {{ detail.endTime }}</el-descriptions-item>
          <el-descriptions-item label="报名时间">{{ detail.signupStartTime }} 至 {{ detail.signupEndTime }}</el-descriptions-item>
          <el-descriptions-item label="活动地点">{{ detail.location || '—' }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.createTime }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.status === ACTIVITY_STATUS.CANCELLED" label="取消原因" :span="2">{{ detail.cancelReason }}</el-descriptions-item>
          <el-descriptions-item label="活动海报" :span="2">
            <el-image
              v-if="detail.posterUrl"
              :src="detail.posterUrl"
              :preview-src-list="[detail.posterUrl]"
              preview-teleported
              fit="cover"
              class="poster-img"
            >
              <template #error>
                <div class="poster-img-error">海报加载失败</div>
              </template>
            </el-image>
            <span v-else class="poster-empty-text">未设置（小程序端显示默认插画）</span>
          </el-descriptions-item>
          <el-descriptions-item label="活动简介" :span="2">{{ detail.description || '—' }}</el-descriptions-item>
          <el-descriptions-item label="活动兴趣标签" :span="2">
            <template v-if="detail.interestTags && detail.interestTags.length">
              <el-tag
                v-for="tag in detail.interestTags"
                :key="'interest-' + tag.id"
                type="primary"
                effect="plain"
                class="tag-item"
              >{{ tag.categoryName ? tag.categoryName + ' · ' : '' }}{{ tag.tagName }}</el-tag>
            </template>
            <span v-else>—</span>
          </el-descriptions-item>
        </el-descriptions>

        <div class="actions">
          <el-button @click="back">返回</el-button>
          <el-button v-if="canOperate && !hasInterestTags" type="primary" plain @click="openAiInterestTags">
            AI 补全兴趣标签
          </el-button>
          <el-button v-if="canWrite && editable && !isPublishedOrInProgress" type="primary" @click="openEdit">编辑</el-button>
          <el-button v-if="canWrite && isDraft" type="primary" @click="openConditions">条件配置</el-button>
          <el-button v-if="detail.awaitingPublication && isOwner && canWrite && detail.creatorId===userStore.userInfo.userId"
            type="success" :loading="acting" @click="handlePublish">确认发布</el-button>
          <el-button v-if="canWrite && isDraft" type="success" :loading="acting" @click="handleSubmit">提交审核</el-button>
          <el-button v-if="canWrite && isDraft" type="danger" @click="handleDelete">删除</el-button>
          <el-button v-if="isAdmin && isPending && detail.creatorId !== userStore.userInfo.userId" type="warning" @click="openAudit">审核</el-button>
        
          <el-button v-if="canWrite && isPublishedOrInProgress && userStore.userInfo.workspace==='OWNER'" type="primary" @click="router.push('/amendments?activity='+route.params.id)">变更申请</el-button>
          <el-button v-if="canWrite && isEndedOrCancelled && (status === ACTIVITY_STATUS.CANCELLED || (isAdmin && userStore.userInfo.workspace !== 'DEPARTMENT'))" type="success" :loading="acting" @click="handleArchive">归档</el-button>
          <el-button v-if="canWrite && isPublishedOrInProgress" type="danger" @click="openCancel">取消活动</el-button>
        </div>
      </el-card>

      <!-- 报名条件 -->
      <el-card class="section" header="报名条件">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="专业">{{ conditionText.major.join('、') || '不限制' }}</el-descriptions-item>
          <el-descriptions-item label="年级">{{ conditionText.grade.join('、') || '不限制' }}</el-descriptions-item>
          <el-descriptions-item label="班级">{{ conditionText.cls.join('、') || '不限制' }}</el-descriptions-item>
          <el-descriptions-item label="技能">{{ conditionText.skill.join('、') || '不限制' }}</el-descriptions-item>
        </el-descriptions>
      </el-card>

      <!-- 报名（学生） -->
      <el-card v-if="isStudent" class="section" header="活动报名">
        <!-- 冲突预检：仅在当前确实可以报名时展示（已报名/已结束/已取消时无意义） -->
        <template v-if="canRegister && myRegistration.status !== 1 && conflictCheck">
          <el-alert
            v-if="conflictCheck.conflicts && conflictCheck.conflicts.length"
            class="conflict-alert"
            type="warning"
            title="该活动与你的以下安排存在时间冲突，报名将被拒绝"
            show-icon
            :closable="false"
          >
            <div v-for="(c, idx) in conflictCheck.conflicts" :key="idx" class="conflict-item">
              <el-tag size="small" :type="c.type === 'COURSE' ? 'warning' : 'danger'">
                {{ c.type === 'COURSE' ? '课程' : '已报名活动' }}
              </el-tag>
              <span class="conflict-name">{{ c.name }}</span>
              <span class="conflict-detail">{{ c.detail }}</span>
            </div>
            <div v-if="!conflictCheck.hasSchedule" class="sub-text">注：你尚未导入课表，此处仅检测已报名活动冲突。</div>
          </el-alert>
          <el-alert
            v-else-if="conflictCheck.hasSchedule"
            class="conflict-alert"
            type="success"
            title="未检测到时间冲突"
            show-icon
            :closable="false"
          />
          <el-alert
            v-else
            class="conflict-alert"
            type="info"
            title="你尚未导入课表，无法检测课程冲突"
            description="可在「活动管理 → 我的课表」导入教务系统课表后再报名。"
            show-icon
            :closable="false"
          />
        </template>
        <template v-if="myRegistration.status === 2">
          <el-tag type="warning">待确认</el-tag>
          <template v-if="status === ACTIVITY_STATUS.CANCELLED || status === ACTIVITY_STATUS.ARCHIVED">
            <div class="sub-text">活动{{ status === ACTIVITY_STATUS.CANCELLED ? '已取消' : '已归档' }}，待确认报名已自动取消。</div>
          </template>
          <template v-else>
            <div class="sub-text">活动已延期，请确认是否继续参加。待确认状态不占用名额。</div>
            <div v-if="hasEnded" class="sub-text">活动已结束，无法再确认参加；你可以取消这条待确认报名。</div>
            <div class="sub-text" style="margin-top:8px">
              <el-button v-if="canConfirm" type="primary" :loading="acting" @click="handleConfirmRegistration">确认继续参加</el-button>
              <el-button v-if="canCancelPending && !detail.forceParticipation" type="danger" plain :loading="acting" @click="handleCancelRegistration">取消报名</el-button>
            </div>
          </template>
        </template>
        <template v-else-if="myRegistration.status === 1">
          <el-tag type="success">已报名</el-tag>
          <div v-if="myRegistration.registerTime" class="sub-text">报名时间：{{ myRegistration.registerTime }}</div>
          <div v-if="hasEnded" class="sub-text">活动已结束，报名记录不可撤销。</div>
          <div v-else-if="status === ACTIVITY_STATUS.CANCELLED" class="sub-text">活动已取消，报名记录已保留。</div>
          <div v-else-if="status === ACTIVITY_STATUS.ARCHIVED" class="sub-text">活动已归档，报名记录不可撤销。</div>
          <div v-else class="sub-text" style="margin-top:8px">
            <el-button v-if="!detail.forceParticipation" type="danger" plain :loading="acting" @click="handleCancelRegistration">取消报名</el-button>
          </div>
        </template>
        <template v-else-if="myRegistration.status === 0">
          <el-tag type="info">已取消</el-tag>
          <div v-if="myRegistration.cancelTime" class="sub-text">取消时间：{{ myRegistration.cancelTime }}</div>
          <div v-if="myRegistration.cancelReason" class="sub-text">取消原因：{{ myRegistration.cancelReason }}</div>
          <div v-if="canRegister" class="sub-text" style="margin-top:8px">
            <el-button type="primary" :loading="acting" @click="handleRegister">重新报名</el-button>
          </div>
          <div v-else class="sub-text" style="margin-top:8px">{{ registerBlockedText }}</div>
        </template>
        <template v-else>
          <el-button v-if="canRegister" type="primary" :loading="acting" @click="handleRegister">立即报名</el-button>
          <div v-else class="sub-text">{{ registerBlockedText }}</div>
        </template>
      </el-card>

      <!-- 签到状态（学生，只读）：签到由活动负责人现场代为办理 -->
      <el-card v-if="isStudent" class="section" header="签到状态">
        <template v-if="myAttendance.signed">
          <el-tag type="success">已签到</el-tag>
          <div v-if="myAttendance.checkTime" class="sub-text">签到时间：{{ myAttendance.checkTime }}</div>
        </template>
        <template v-else>
          <div class="sub-text">尚未签到。签到由活动负责人现场统一办理，无需本人操作。</div>
        </template>
      </el-card>

      <!-- 评价（学生） -->
      <el-card v-if="isStudent" class="section" header="活动评价">
        <template v-if="myEvaluation.evaluated">
          <el-rate :model-value="myEvaluation.rating" disabled />
          <div v-if="myEvaluation.content" class="sub-text">评价内容：{{ myEvaluation.content }}</div>
          <div v-if="myEvaluation.createTime" class="sub-text">评价时间：{{ myEvaluation.createTime }}</div>
        </template>
        <template v-else>
          <div class="rate-row">
            <span class="rate-label">评分：</span>
            <el-rate v-model="evaForm.rating" />
          </div>
          <el-input
            v-model="evaForm.content"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="评价内容（可选，最多500字）"
          />
          <div class="actions">
            <el-button type="primary" :loading="evaSubmitting" @click="handleSubmitEvaluation">提交评价</el-button>
          </div>
        </template>
      </el-card>

      <!-- 报名管理（管理员/活动负责人） -->
      <el-card id="owner-registration" v-if="canOperate" class="section">
        <template #header>
          <div class="header">
            <span>报名管理</span>
            <el-button
              class="header-export"
              size="small"
              :icon="Download"
              :loading="regExporting"
              @click="handleExportRegistrations"
            >导出名单</el-button>
          </div>
        </template>
        <el-descriptions :column="4" border style="margin-bottom:12px">
          <el-descriptions-item label="有效报名">{{ regStats.registered }}</el-descriptions-item>
          <el-descriptions-item label="强制参与自动报名">{{ regStats.forcedCount || 0 }}</el-descriptions-item>
          <el-descriptions-item label="学生自主报名">{{ regStats.selfCount || 0 }}</el-descriptions-item>
          <el-descriptions-item label="待确认">{{ regStats.pending }}</el-descriptions-item>
          <el-descriptions-item label="已取消">{{ regStats.cancelled }}</el-descriptions-item>
          <el-descriptions-item label="报名记录总数">{{ regStats.total }}</el-descriptions-item>
        </el-descriptions>
        <div class="search-row reg-filter">
          <el-input
            v-model="regQuery.keyword"
            placeholder="按姓名 / 学号搜索"
            clearable
            style="width: 220px"
            @keyup.enter="handleRegSearch"
            @clear="handleRegSearch"
          />
          <el-select v-model="regQuery.sourceType" clearable placeholder="全部报名来源" style="width:160px" @change="handleRegSearch">
            <el-option label="强制参与自动报名" value="FORCED"/>
            <el-option label="学生自主报名" value="SELF"/>
          </el-select>
          <el-select
            v-model="regQuery.status"
            placeholder="全部报名状态"
            clearable
            style="width: 140px"
            @change="handleRegSearch"
          >
            <el-option
              v-for="item in REGISTRATION_STATUS_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-select
            v-model="regQuery.attendanceStatus"
            placeholder="全部签到状态"
            clearable
            style="width: 140px"
            @change="handleRegSearch"
          >
            <el-option label="已签到" :value="1" />
            <el-option label="未签到" :value="0" />
          </el-select>
          <el-button type="primary" @click="handleRegSearch">查询</el-button>
          <el-button @click="handleRegReset">重置</el-button>
        </div>
        <el-table v-loading="regLoading" :data="regRows" border stripe>
          <el-table-column prop="studentName" label="姓名" width="90" align="center" />
          <el-table-column prop="studentNo" label="学号" width="120" align="center" />
          <el-table-column prop="majorName" label="专业" min-width="130" show-overflow-tooltip />
          <el-table-column prop="gradeName" label="年级" width="90" align="center" />
          <el-table-column prop="className" label="班级" min-width="110" show-overflow-tooltip />
          <el-table-column prop="registerTime" label="报名时间" width="155" align="center" />
          <el-table-column label="报名来源" width="150"><template #default="{row}">{{row.sourceType==='FORCED'?'强制参与自动报名':'学生自主报名'}}</template></el-table-column>
          <el-table-column label="报名状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="regStatusTag(row.status)">{{ regStatusName(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="签到状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.attendanceStatus ? 'success' : 'info'">
                {{ row.attendanceStatus ? '已签到' : '未签到' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="checkTime" label="签到时间" width="155" align="center">
            <template #default="{ row }">{{ row.checkTime || '—' }}</template>
          </el-table-column>
          <el-table-column prop="cancelTime" label="取消时间" width="155" align="center" />
          <el-table-column prop="cancelReason" label="取消原因" min-width="160" show-overflow-tooltip />
          <el-table-column label="操作" width="220" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openRegDetail(row)">详情</el-button>
              <template v-if="canWrite && row.status === 1">
                <el-tooltip
                  v-if="row.attendanceStatus"
                  content="该学生已签到，请先撤销签到"
                  placement="top"
                >
                  <span class="reg-cancel-disabled">
                    <el-button link type="danger" size="small" disabled>代取消</el-button>
                  </span>
                </el-tooltip>
                <el-button
                  v-else
                  link
                  type="danger"
                  size="small"
                  @click="openRegCancel(row)"
                >代取消</el-button>
              </template>
              <template v-else-if="canWrite && row.status === 2">
                <el-button
                  link
                  type="success"
                  size="small"
                  :loading="regConfirmingId === row.id"
                  :disabled="regConfirmingId === row.id"
                  @click="handleRegConfirm(row)"
                >代确认</el-button>
                <el-button
                  link
                  type="danger"
                  size="small"
                  @click="openRegCancel(row)"
                >代取消</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
        <div class="pagination">
          <el-pagination
            v-model:current-page="regQuery.pageNum"
            v-model:page-size="regQuery.pageSize"
            :total="regTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next, jumper"
            @size-change="loadRegistrations"
            @current-change="loadRegistrations"
          />
        </div>
      </el-card>

      <!-- 签到管理（管理员/活动负责人）：统计与现场管理入口 -->
      <el-card id="owner-attendance" v-if="canOperate" class="section">
        <template #header>
          <div class="header">
            <span>签到管理</span>
            <el-button
              class="header-export"
              size="small"
              :icon="Download"
              :loading="attExporting"
              @click="handleExportAttendances"
            >导出签到</el-button>
          </div>
        </template>
        <el-alert
          v-if="attStatsError"
          class="stats-alert"
          type="error"
          :closable="false"
          show-icon
          :title="attStatsError"
        >
          <el-button link type="primary" @click="loadAttendanceStats">重新加载</el-button>
        </el-alert>
        <el-descriptions v-else v-loading="attStatsLoading" :column="4" border>
          <el-descriptions-item label="有效报名">{{ attStats.registered }}</el-descriptions-item>
          <el-descriptions-item label="已签到">{{ attStats.signed }}</el-descriptions-item>
          <el-descriptions-item label="未签到">{{ attStats.unsigned }}</el-descriptions-item>
          <el-descriptions-item label="签到率">{{ attendanceRate }}</el-descriptions-item>
          <el-descriptions-item v-if="attStats.attendanceMode==='CHECK_IN_OUT'" label="签退人数 / 签退率">{{attStats.checkedOut}} / {{attStats.checkoutRate}}%</el-descriptions-item>
          <el-descriptions-item label="有效参与 / 参与率">{{attStats.completed}} / {{attStats.completionRate}}%</el-descriptions-item>
        </el-descriptions>
        <div class="sub-text stats-scope-note">
          {{ attendanceScopeNote }} 统计口径：有效报名（status=1）；未签到 = 有效报名 - 已签到；已签到按报名记录去重。
        </div>
        <el-button type="primary" @click="router.push('/activity/attendance/'+detail.id)">进入签到管理</el-button>
      </el-card>

      <!-- 评价管理（管理员/活动负责人） -->
      <el-card id="owner-feedback" v-if="canOperate" class="section">
        <template #header>
          <div class="header">
            <span>评价管理</span>
            <el-button
              class="feedback-entry-btn"
              type="primary"
              plain
              size="small"
              :loading="feedbackLoading"
              @click="openFeedbackAnalysis"
            >AI 活动反馈分析</el-button>
          </div>
        </template>
        <el-alert
          v-if="evaStatsError"
          class="stats-alert"
          type="error"
          :closable="false"
          show-icon
          :title="evaStatsError"
        >
          <el-button link type="primary" @click="loadEvaluationStats">重新加载</el-button>
        </el-alert>
        <template v-else>
          <el-descriptions v-loading="evaStatsLoading" :column="3" border>
            <el-descriptions-item label="已提交评价">{{ evaStats.total }}</el-descriptions-item>
            <el-descriptions-item label="综合平均分">{{ evaAverageDisplay }}</el-descriptions-item>
            <el-descriptions-item label="评分范围">1–5 星</el-descriptions-item>
          </el-descriptions>
          <div class="sub-text eval-scope-note">
            当前评价表仅有单一综合评分维度（1–5 星），没有分项维度；平均分 = 已提交评价总分 / 已提交评价人数，保留 1 位小数，未评价学生不计入分母。
          </div>
          <div v-if="evaStats.total > 0" class="rating-distribution">
            <div v-for="item in evaDistributionRows" :key="item.rating" class="rating-row">
              <span class="rating-label">{{ item.rating }} 星</span>
              <div class="rating-bar">
                <div class="rating-fill" :style="{ width: item.percent + '%' }"></div>
              </div>
              <span class="rating-count">{{ item.count }} 人（{{ item.percent }}%）</span>
            </div>
          </div>
          <el-empty v-else-if="!evaStatsLoading" description="该活动暂无评价数据" :image-size="60" />
        </template>

        <el-alert
          v-if="evaError"
          class="stats-alert eval-list-alert"
          type="error"
          :closable="false"
          show-icon
          :title="evaError"
        >
          <el-button link type="primary" @click="loadEvaluations">重新加载</el-button>
        </el-alert>
        <template v-else-if="evaTotal > 0">
          <el-table v-loading="evaLoading" :data="evaRows" border stripe style="margin-top:12px">
            <el-table-column prop="studentName" label="姓名" width="100" align="center" />
            <el-table-column prop="studentNo" label="学号" width="130" align="center" />
            <el-table-column label="评分" width="160" align="center">
              <template #default="{ row }">
                <el-rate :model-value="row.rating" disabled />
              </template>
            </el-table-column>
            <el-table-column label="评价内容" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">{{ row.content || '—' }}</template>
            </el-table-column>
            <el-table-column prop="createTime" label="评价时间" width="160" align="center" />
          </el-table>
          <div class="pagination">
            <el-pagination
              v-model:current-page="evaQuery.pageNum"
              v-model:page-size="evaQuery.pageSize"
              :total="evaTotal"
              :page-sizes="[10, 20, 50]"
              layout="total, sizes, prev, pager, next, jumper"
              @size-change="loadEvaluations"
              @current-change="loadEvaluations"
            />
          </div>
        </template>
      </el-card>

      <!-- 成果照片（全角色可见；管理员/负责人仅可对已发布及之后的活动上传删除） -->
      <el-card v-if="canOperate || isStudent" class="section">
        <template #header>
          <div class="header"><span>活动成果</span></div>
        </template>
        <div v-if="canOperate && canManageResults" class="upload-row">
          <el-upload
            :show-file-list="false"
            :http-request="doUpload"
            :before-upload="beforeResultUpload"
            accept=".jpg,.jpeg,.png,.webp"
          >
            <el-button type="primary" :icon="Upload" :loading="resultUploading">上传照片</el-button>
          </el-upload>
        </div>
        <div v-if="results.length" class="result-grid">
          <div v-for="(item, idx) in results" :key="item.id" class="result-item">
            <el-image
              :src="item.url"
              :preview-src-list="results.map((r) => r.url)"
              :initial-index="idx"
              fit="cover"
              class="result-img"
            />
            <el-button
              v-if="canOperate && canManageResults"
              type="danger"
              size="small"
              circle
              :icon="Delete"
              class="result-del"
              @click="handleDeleteResult(item)"
            />
          </div>
        </div>
        <el-empty v-else description="暂无成果照片" :image-size="80" />
      </el-card>

      <!-- 审核记录 -->
      <el-card class="section" header="审核记录">
        <el-table v-if="audits.length" :data="audits" border stripe>
          <el-table-column prop="auditorName" label="审核人" width="120" align="center" />
          <el-table-column label="结果" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.auditResult === 1 ? 'success' : 'danger'">{{ row.auditResult === 1 ? '通过' : '驳回' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="rejectReason" label="驳回原因" min-width="160" show-overflow-tooltip />
          <el-table-column prop="auditTime" label="审核时间" width="170" align="center" />
        </el-table>
        <el-empty v-else description="暂无审核记录" :image-size="80" />
      </el-card>

      <!-- 变更历史（管理员/活动负责人） -->
      <el-card v-if="canWrite" class="section" header="变更历史">
        <el-table v-if="changeLogs.length" :data="changeLogs" border stripe>
          <el-table-column prop="createTime" label="操作时间" width="170" align="center" />
          <el-table-column label="变更类型" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small">{{ changeTypeName(row.changeType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="字段" width="130" align="center">
            <template #default="{ row }">{{ fieldName(row.fieldName) }}</template>
          </el-table-column>
          <el-table-column prop="oldValue" label="变更前" min-width="150" show-overflow-tooltip />
          <el-table-column prop="newValue" label="变更后" min-width="150" show-overflow-tooltip />
          <el-table-column prop="reason" label="原因" min-width="180" show-overflow-tooltip />
          <el-table-column prop="operatorName" label="操作人" width="110" align="center" />
        </el-table>
        <el-empty v-else description="暂无变更记录" :image-size="80" />
      </el-card>

      <!-- 延期对话框 -->
      <el-dialog v-model="postponeVisible" title="活动延期" width="560px" destroy-on-close>
        <el-alert
          type="warning"
          show-icon
          :closable="false"
          title="延期后系统将重新校验有效报名：无冲突转待确认，有课程/已报名活动冲突则自动取消并通知学生。"
          style="margin-bottom:12px"
        />
        <el-form label-width="120px">
          <el-form-item label="新的开始时间" required>
            <el-date-picker v-model="postponeForm.startTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" />
          </el-form-item>
          <el-form-item label="新的结束时间" required>
            <el-date-picker v-model="postponeForm.endTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" />
          </el-form-item>
          <el-form-item label="报名开始时间">
            <el-date-picker v-model="postponeForm.signupStartTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" placeholder="留空则沿用原报名开始时间" />
          </el-form-item>
          <el-form-item label="报名截止时间">
            <el-date-picker v-model="postponeForm.signupEndTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" placeholder="留空则沿用原报名截止时间" />
          </el-form-item>
          <el-form-item label="延期原因" required>
            <el-input v-model="postponeForm.reason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="必填，将记录到变更历史并通知受影响学生" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="postponeVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitPostpone">确定延期</el-button>
        </template>
      </el-dialog>

      <!-- 关键信息变更对话框 -->
      <el-dialog v-model="changeVisible" title="关键信息变更" width="640px" destroy-on-close>
        <el-alert
          type="info"
          show-icon
          :closable="false"
          title="系统会评估影响：时间变更与延期使用同一套规则重新校验已报名学生——无冲突转为待确认，有课程/已报名活动冲突则自动取消报名并通知；条件收紧导致已报名学生失去资格时将拒绝本次变更。"
          style="margin-bottom:12px"
        />
        <el-form label-width="120px">
          <el-form-item label="活动地点">
            <el-input v-model="changeForm.location" maxlength="200" placeholder="留空表示不修改" />
          </el-form-item>
          <el-form-item label="活动开始时间">
            <el-date-picker v-model="changeForm.startTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" />
          </el-form-item>
          <el-form-item label="活动结束时间">
            <el-date-picker v-model="changeForm.endTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" />
          </el-form-item>
          <el-form-item label="报名开始时间">
            <el-date-picker v-model="changeForm.signupStartTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" />
          </el-form-item>
          <el-form-item label="报名截止时间">
            <el-date-picker v-model="changeForm.signupEndTime" type="datetime" format="YYYY-MM-DD HH:mm" value-format="YYYY-MM-DD HH:mm" :shortcuts="timeShortcuts" style="width:100%" />
          </el-form-item>
          <el-form-item label="最大参与人数">
            <el-input-number v-model="changeForm.maxParticipants" :min="0" :step="1" style="width:200px" />
            <span class="sub-text" style="margin-left:8px">0 表示不限制</span>
          </el-form-item>
          <el-form-item label="报名条件">
            <el-checkbox v-model="changeConditions">同时修改报名条件</el-checkbox>
          </el-form-item>
          <template v-if="changeConditions">
            <el-form-item label="专业">
              <el-select v-model="changeForm.majorIds" multiple collapse-tags clearable placeholder="不选择表示不限制" style="width:100%" @change="onChangeMajor">
                <el-option v-for="m in conditionOptions.majors" :key="m.id" :label="m.majorName" :value="m.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="年级">
              <el-select v-model="changeForm.gradeIds" multiple collapse-tags clearable placeholder="不选择表示不限制" style="width:100%" @change="onChangeGrade">
                <el-option v-for="g in filteredChangeGrades" :key="g.id" :label="g.gradeName" :value="g.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="班级">
              <el-select v-model="changeForm.classIds" multiple collapse-tags clearable placeholder="不选择表示不限制" style="width:100%">
                <el-option v-for="c in filteredChangeClasses" :key="c.id" :label="c.className" :value="c.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="技能标签">
              <el-select v-model="changeForm.skillIds" multiple collapse-tags filterable clearable placeholder="不选择表示不限制，可输入名称搜索" style="width:100%">
                <el-option-group v-for="group in groupedChangeSkillTags" :key="group.key" :label="group.label">
                  <el-option v-for="t in group.options" :key="t.id" :label="t.tagName" :value="t.id" />
                </el-option-group>
              </el-select>
              <div class="sub-text" style="width:100%">按方向分组，可多选；留空表示不限制技能。</div>
            </el-form-item>
          </template>
          <el-form-item label="变更原因" required>
            <el-input v-model="changeForm.reason" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="必填，将记录到变更历史并通知已报名学生" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="changeVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitKeyChange">确定变更</el-button>
        </template>
      </el-dialog>

      <!-- 审核对话框 -->
      <el-dialog v-model="auditVisible" title="活动审核" width="480px" destroy-on-close>
        <el-form ref="auditFormRef" :model="auditForm" :rules="auditRules" label-width="90px">
          <el-form-item label="审核结果" prop="approved">
            <el-radio-group v-model="auditForm.approved">
              <el-radio :value="true">通过</el-radio>
              <el-radio :value="false">驳回</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item v-if="!auditForm.approved" label="驳回原因" prop="remark">
            <el-input v-model="auditForm.remark" type="textarea" :rows="3" placeholder="驳回时必填" maxlength="500" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="auditVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitAudit">确定</el-button>
        </template>
      </el-dialog>

      <!-- 取消对话框 -->
      <el-dialog v-model="cancelVisible" title="取消活动" width="480px" destroy-on-close>
        <el-form ref="cancelFormRef" :model="cancelForm" :rules="cancelRules" label-width="90px">
          <el-checkbox v-model="cancelForm.requireAck">要求学生确认知悉取消通知</el-checkbox>
          <el-form-item label="取消原因" prop="cancelReason">
            <el-input v-model="cancelForm.cancelReason" type="textarea" :rows="3" placeholder="请输入取消原因" maxlength="500" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="cancelVisible = false">取消</el-button>
          <el-button type="primary" :loading="acting" @click="submitCancel">确定</el-button>
        </template>
      </el-dialog>

      <!-- 指派/更换负责人 -->
      <el-dialog v-model="ownerVisible" title="指派/更换活动负责人" width="520px" destroy-on-close>
        <el-alert
          type="info"
          show-icon
          :closable="false"
          title="负责人将获得该活动的负责人管理权限；变更后原负责人将不再负责该活动。"
          style="margin-bottom:12px"
        />
        <el-form ref="ownerFormRef" :model="ownerForm" :rules="ownerRules" label-width="90px">
          <el-form-item label="当前负责人">
            <span>{{ detail.creatorName || '—' }}</span>
          </el-form-item>
          <el-form-item label="新负责人" prop="ownerId">
            <el-select
              v-model="ownerForm.ownerId"
              filterable
              remote
              :remote-method="searchOwnerCandidates"
              :loading="ownerCandidateLoading"
              placeholder="输入姓名或账号搜索"
              style="width:100%"
            >
              <el-option
                v-for="item in ownerOptions"
                :key="item.id"
                :label="`${item.realName || item.username}（${item.username}）`"
                :value="item.id"
              />
            </el-select>
            <div v-if="!ownerCandidateLoading && !ownerOptions.length" class="owner-empty">
              没有符合条件的活动负责人账号
            </div>
          </el-form-item>
          <el-form-item label="操作原因" prop="reason">
            <el-input
              v-model="ownerForm.reason"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="请填写指派或转交原因"
            />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="ownerVisible = false">取消</el-button>
          <el-button type="primary" :loading="ownerSaving" :disabled="ownerSaving" @click="submitOwnerChange">确认更换</el-button>
        </template>
      </el-dialog>

      <!-- 负责人变更历史 -->
      <el-dialog
        v-model="ownerHistoryVisible"
        :title="`负责人变更历史${detail.activityName ? ' - ' + detail.activityName : ''}`"
        width="900px"
        destroy-on-close
      >
        <el-alert
          v-if="ownerHistoryError"
          type="error"
          show-icon
          :closable="false"
          :title="ownerHistoryError"
          style="margin-bottom:10px"
        >
          <el-button size="small" @click="loadOwnerHistory">重试</el-button>
        </el-alert>
        <el-table v-loading="ownerHistoryLoading" :data="ownerHistory" border stripe empty-text="暂无负责人变更记录">
          <el-table-column prop="createTime" label="操作时间" width="170" align="center" />
          <el-table-column label="操作类型" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.changeType === 'OWNER_ASSIGN' ? 'success' : 'warning'">
                {{ row.changeTypeName }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="原负责人" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ ownerDisplay(row.oldOwnerId, row.oldOwnerName, row.oldOwnerUsername) }}</template>
          </el-table-column>
          <el-table-column label="新负责人" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">{{ ownerDisplay(row.newOwnerId, row.newOwnerName, row.newOwnerUsername) }}</template>
          </el-table-column>
          <el-table-column prop="operatorName" label="操作人" width="110" align="center" />
          <el-table-column prop="reason" label="变更原因" min-width="200" show-overflow-tooltip />
        </el-table>
      </el-dialog>

      <!-- 报名记录详情（只读） -->
      <el-dialog v-model="regDetailVisible" title="报名记录详情" width="620px" destroy-on-close>
        <el-descriptions v-if="regDetail" :column="2" border>
          <el-descriptions-item label="姓名">{{ regDetail.studentName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="学号">{{ regDetail.studentNo || '—' }}</el-descriptions-item>
          <el-descriptions-item label="登录账号">{{ regDetail.username || '—' }}</el-descriptions-item>
          <el-descriptions-item label="报名状态">
            <el-tag :type="regStatusTag(regDetail.status)">{{ regStatusName(regDetail.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="专业">{{ regDetail.majorName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="年级">{{ regDetail.gradeName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="班级">{{ regDetail.className || '—' }}</el-descriptions-item>
          <el-descriptions-item label="报名时间">{{ regDetail.registerTime || '—' }}</el-descriptions-item>
          <el-descriptions-item label="签到状态">
            <el-tag :type="regDetail.attendanceStatus ? 'success' : 'info'">
              {{ regDetail.attendanceStatus ? '已签到' : '未签到' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="签到时间">{{ regDetail.checkTime || '—' }}</el-descriptions-item>
          <el-descriptions-item label="取消时间">{{ regDetail.cancelTime || '—' }}</el-descriptions-item>
          <el-descriptions-item label="取消原因">{{ regDetail.cancelReason || '—' }}</el-descriptions-item>
        </el-descriptions>
        <template #footer>
          <el-button @click="regDetailVisible = false">关闭</el-button>
        </template>
      </el-dialog>

      <!-- 代取消报名 -->
      <el-dialog
        v-model="regCancelVisible"
        :title="regCancelMode === 'pending' ? '代取消待确认报名' : '代取消报名'"
        width="520px"
        destroy-on-close
      >
        <el-alert
          type="warning"
          show-icon
          :closable="false"
          :title="detail.forceParticipation ? '代取消后将保留原报名及取消原因，学生不能自行恢复强制报名。' : regCancelMode === 'pending'
            ? '待确认报名不占用活动名额；取消后原报名保留为已取消，学生需重新报名（如仍可报名）。'
            : '取消后将释放活动名额；此操作不可直接恢复，需学生在符合条件时重新报名。'"
          style="margin-bottom:12px"
        />
        <el-descriptions v-if="regCancelRow" :column="1" border size="small" style="margin-bottom:12px">
          <el-descriptions-item label="学生">{{ regCancelRow.studentName }}（{{ regCancelRow.studentNo }}）</el-descriptions-item>
          <el-descriptions-item label="活动">{{ detail.activityName }}</el-descriptions-item>
          <el-descriptions-item label="签到模式">{{ detail.attendanceMode === 'CHECK_IN_OUT' ? '签到及签退' : '单次签到' }}</el-descriptions-item>
          <el-descriptions-item label="强制参与">{{ detail.forceParticipation ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="当前报名状态">{{ regStatusName(regCancelRow.status) }}</el-descriptions-item>
        </el-descriptions>
        <el-form ref="regCancelFormRef" :model="regCancelForm" :rules="regCancelRules" label-width="90px">
          <el-form-item label="取消原因" prop="reason">
            <el-input
              v-model="regCancelForm.reason"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="请填写代取消原因"
            />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="regCancelVisible = false">取消</el-button>
          <el-button
            type="danger"
            :loading="regCancelSaving"
            :disabled="regCancelSaving"
            @click="submitRegCancel"
          >确认代取消</el-button>
        </template>
      </el-dialog>

      <!-- AI 活动反馈分析 -->
      <el-dialog
        v-model="feedbackVisible"
        title="AI 活动反馈分析"
        width="min(92vw, 900px)"
        top="5vh"
        destroy-on-close
        :close-on-click-modal="false"
      >
        <div
          v-loading="feedbackLoading"
          element-loading-text="正在分析学生评价，请稍候（可能需要 30 秒以上）"
          class="feedback-body"
        >
          <el-alert
            v-if="feedbackError"
            type="error"
            show-icon
            :closable="false"
            class="feedback-alert"
            :title="feedbackError"
          >
            <el-button link type="primary" @click="runFeedbackAnalysis">重试</el-button>
          </el-alert>

          <template v-if="feedbackData">
            <div class="feedback-head">
              <div>
                <div class="feedback-title">{{ feedbackData.activityName }}</div>
                <div class="feedback-sub">
                  {{ feedbackData.activityTypeName || '未分类' }}
                  · 分析时间 {{ feedbackData.analyzedAt }}
                  · 模型 {{ feedbackData.model || '—' }}
                </div>
              </div>
              <el-button size="small" :loading="feedbackLoading" @click="reanalyzeFeedback">重新分析</el-button>
            </div>

            <div class="feedback-note">
              以下内容为 AI 对匿名评价的归纳，不代表学生身份或逐条原话；改进建议为 AI 建议，不是学生真实提出的意见。
            </div>

            <el-descriptions :column="4" border size="small" class="feedback-stats">
              <el-descriptions-item label="有效评价人数">
                {{ feedbackData.statistics.totalEvaluations }}
              </el-descriptions-item>
              <el-descriptions-item label="平均评分">
                {{ feedbackAverageDisplay }}
              </el-descriptions-item>
              <el-descriptions-item label="文字评价数量">
                {{ feedbackData.statistics.textEvaluationCount }}
              </el-descriptions-item>
              <el-descriptions-item label="参与分析评价数">
                {{ feedbackData.analyzedEvaluationCount }}
              </el-descriptions-item>
            </el-descriptions>

            <div class="feedback-distribution">
              <div v-for="item in feedbackDistributionRows" :key="'fb-' + item.rating" class="feedback-rating-row">
                <span class="feedback-rating-label">{{ item.rating }} 星</span>
                <div class="feedback-rating-bar">
                  <div class="feedback-rating-fill" :style="{ width: item.percent + '%' }"></div>
                </div>
                <span class="feedback-rating-count">{{ item.count }} 人（{{ item.percent }}%）</span>
              </div>
            </div>

            <div class="feedback-section">
              <div class="feedback-section-title">整体反馈总结</div>
              <p class="feedback-text">{{ feedbackAnalysis.overallSummary || '—' }}</p>
            </div>

            <div class="feedback-section">
              <div class="feedback-section-title">满意度分析</div>
              <p class="feedback-text">{{ feedbackAnalysis.satisfactionAnalysis || '—' }}</p>
            </div>

            <el-row :gutter="16">
              <el-col :xs="24" :md="12">
                <div class="feedback-section">
                  <div class="feedback-section-title">活动优点（AI 归纳）</div>
                  <ul v-if="(feedbackAnalysis.strengths || []).length" class="feedback-list">
                    <li v-for="(item, index) in feedbackAnalysis.strengths" :key="'strength-' + index">{{ item }}</li>
                  </ul>
                  <div v-else class="feedback-empty-text">暂无明确的文字依据</div>
                </div>
              </el-col>
              <el-col :xs="24" :md="12">
                <div class="feedback-section">
                  <div class="feedback-section-title">存在的问题（AI 归纳）</div>
                  <ul v-if="(feedbackAnalysis.problems || []).length" class="feedback-list">
                    <li v-for="(item, index) in feedbackAnalysis.problems" :key="'problem-' + index">{{ item }}</li>
                  </ul>
                  <div v-else class="feedback-empty-text">暂无明确的文字依据</div>
                </div>
              </el-col>
            </el-row>

            <div class="feedback-section">
              <div class="feedback-section-title">组织与流程反馈</div>
              <p class="feedback-text">{{ feedbackAnalysis.organizationFeedback || '—' }}</p>
            </div>

            <div class="feedback-section">
              <div class="feedback-section-title">活动内容反馈</div>
              <p class="feedback-text">{{ feedbackAnalysis.contentFeedback || '—' }}</p>
            </div>

            <div class="feedback-improvement">
              <div class="feedback-improvement-title">AI 改进建议（非学生原话）</div>
              <ul v-if="(feedbackAnalysis.improvementSuggestions || []).length" class="feedback-list">
                <li v-for="(item, index) in feedbackAnalysis.improvementSuggestions" :key="'improve-' + index">{{ item }}</li>
              </ul>
              <div v-else class="feedback-empty-text">暂无改进建议</div>
            </div>

            <el-row :gutter="16">
              <el-col :xs="24" :md="12">
                <div class="feedback-section">
                  <div class="feedback-section-title">正面反馈摘要</div>
                  <ul v-if="(feedbackAnalysis.positiveFeedback || []).length" class="feedback-list">
                    <li v-for="(item, index) in feedbackAnalysis.positiveFeedback" :key="'positive-' + index">{{ item }}</li>
                  </ul>
                  <div v-else class="feedback-empty-text">暂无明确的正面文字反馈</div>
                </div>
              </el-col>
              <el-col :xs="24" :md="12">
                <div class="feedback-section">
                  <div class="feedback-section-title">负面反馈摘要</div>
                  <ul v-if="(feedbackAnalysis.negativeFeedback || []).length" class="feedback-list">
                    <li v-for="(item, index) in feedbackAnalysis.negativeFeedback" :key="'negative-' + index">{{ item }}</li>
                  </ul>
                  <div v-else class="feedback-empty-text">暂无明确的负面文字反馈</div>
                </div>
              </el-col>
            </el-row>

            <el-alert
              type="warning"
              show-icon
              :closable="false"
              class="feedback-limitation"
              title="分析局限性"
              :description="feedbackAnalysis.limitations || '暂无说明'"
            />

            <div class="feedback-meta">
              分析时间：{{ feedbackData.analyzedAt }} ·
              参与分析评价：{{ feedbackData.analyzedEvaluationCount }} 条 ·
              模型：{{ feedbackData.model || '—' }} ·
              耗时：{{ feedbackData.durationMs }} ms
            </div>
          </template>

          <div v-else-if="!feedbackLoading && !feedbackError" class="feedback-empty-text">
            点击「重新分析」读取当前有效评价并生成反馈分析。
          </div>
        </div>
        <template #footer>
          <el-button @click="feedbackVisible = false">关闭</el-button>
        </template>
      </el-dialog>

      <!-- 存量活动 AI 兴趣标签补全 -->
      <el-dialog
        v-model="aiTagVisible"
        title="AI 补全活动兴趣标签"
        width="780px"
        destroy-on-close
      >
        <el-alert
          type="info"
          show-icon
          :closable="false"
          class="ai-tag-tip"
          title="根据活动名称、类型和简介生成建议；不会自动保存，也不会创建新的公共兴趣标签。"
        />
        <el-alert
          v-if="aiTagError"
          type="warning"
          show-icon
          :closable="false"
          class="ai-tag-tip"
          :title="aiTagError"
        />

        <div class="ai-tag-toolbar">
          <span class="text-muted">AI 仅推荐数据库中审核通过且启用的兴趣标签</span>
          <el-button size="small" :loading="aiTagGenerating" :disabled="aiTagGenerating" @click="generateAiInterestTags">
            重新生成标签
          </el-button>
        </div>

        <div v-loading="aiTagGenerating" class="ai-tag-body">
          <template v-if="aiTagGroups.length">
            <div v-for="group in aiTagGroups" :key="group.categoryName" class="ai-tag-group">
              <div class="ai-tag-category">{{ group.categoryName }}</div>
              <div class="ai-tag-list">
                <div
                  v-for="tag in group.tags"
                  :key="tag.id"
                  class="ai-tag-item"
                  :class="{ 'ai-tag-selected': aiTagSelected.includes(tag.id) }"
                >
                  <div class="ai-tag-item-head">
                    <el-checkbox
                      :model-value="aiTagSelected.includes(tag.id)"
                      @change="toggleAiTag(tag.id)"
                    >{{ tag.tagName }}</el-checkbox>
                    <span class="ai-tag-confidence">置信度 {{ confidenceText(tag.confidence) }}</span>
                  </div>
                  <div class="ai-tag-reason">{{ tag.reason }}</div>
                </div>
              </div>
            </div>
          </template>
          <div v-else-if="!aiTagGenerating" class="ai-tag-empty">
            暂无 AI 推荐标签，可从下方手动选择现有公共兴趣标签。
          </div>

          <el-alert
            v-if="aiTagCustomSuggestions.length"
            type="warning"
            show-icon
            :closable="false"
            class="ai-tag-tip"
            title="AI 还提出了自定义标签建议，但自定义标签未进入公共标签库，需先在标签管理中创建并审核通过后才能使用。"
          />

          <div class="ai-tag-manual">
            <div class="ai-tag-manual-label">已选兴趣标签（{{ aiTagSelected.length }}）</div>
            <el-select
              v-model="aiTagSelected"
              multiple
              filterable
              collapse-tags
              collapse-tags-tooltip
              placeholder="手动补充现有公共兴趣标签"
              style="width:100%"
            >
              <el-option
                v-for="tag in aiTagOptions"
                :key="tag.id"
                :label="tag.categoryName ? tag.categoryName + ' · ' + tag.tagName : tag.tagName"
                :value="tag.id"
              />
            </el-select>
            <div class="ai-tag-manual-tip">
              保存后仅更新活动兴趣标签，不会修改活动状态、名称、简介、时间、地点或报名数据。
            </div>
          </div>
        </div>

        <template #footer>
          <el-button @click="aiTagVisible = false">取消</el-button>
          <el-button
            type="primary"
            :loading="aiTagSaving"
            :disabled="aiTagSaving || aiTagGenerating"
            @click="saveAiInterestTags"
          >确认并保存</el-button>
        </template>
      </el-dialog>
    </template>
  </div>
</template>

<script setup>
import Preparation from './Preparation.vue'
import SpecialGrants from './SpecialGrants.vue'
import { ref, reactive, computed, onMounted, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import { Upload, Delete, Download } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import {
  getActivityDetail,
  deleteActivity,
  publishActivity,
  submitActivity,
  auditActivity,
  cancelActivity,
  postponeActivity,
  changeActivityKeyInfo,
  archiveActivity,
  getActivityChanges,
  getConditionOptions,
  qualifiedOwners,
  changeActivityOwner,
  getActivityOwnerHistory,
  listTags,
  updateActivityInterestTags
} from '@/api/activity'
import { analyzeActivityFeedback, generateActivityInterestTags } from '@/api/ai'
import {
  register,
  cancelRegistration,
  cancelRegistrationByManager,
  confirmRegistrationByManager,
  cancelPendingRegistrationByManager,
  confirmRegistration,
  getMyRegistration,
  pageRegistrations,
  getRegistrationStats,
  checkConflict,
  exportRegistrations
} from '@/api/registration'
import {
  getMyAttendance,
  getAttendanceStats,
  exportAttendances
} from '@/api/attendance'
import { createEvaluation, getMyEvaluation, pageEvaluations, getEvaluationStats } from '@/api/evaluation'
import { uploadActivityResult, listActivityResults, deleteActivityResult } from '@/api/activityResult'
import { ACTIVITY_STATUS, statusName, statusTagType } from '@/constants/activity'
import PageHeader from '@/components/PageHeader.vue'
import { REGISTRATION_STATUS_OPTIONS } from '@/constants/registration'
import { datetimeShortcuts, firstTimeError, downloadTimestamp } from '@/utils/datetime'
import { downloadExcel } from '@/utils/exportExcel'
import { groupTags } from '@/constants/tagGroups'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const isAdmin = computed(() => userStore.organizationContext?.currentRoles?.includes('ADMIN'))
const isOwner = computed(() => userStore.userInfo?.workspace === 'OWNER')
const isStudent = computed(() => userStore.roles.includes('STUDENT'))
const canWrite = computed(() => detail.value.managementAllowed === true)
// 名单、签到和成果等功能沿用全局管理员或本人负责的限制。
const canOperate = computed(() => canWrite.value && (isAdmin.value ||
  (isOwner.value && detail.value.creatorId === userStore.userInfo?.userId &&
    (!detail.value.hostOrganizationId || userStore.organizationContext?.currentRoles?.includes('ACTIVITY_OWNER')))))
const hasInterestTags = computed(
  () => Array.isArray(detail.value.interestTags) && detail.value.interestTags.length > 0
)

const loading = ref(false)
const ready = ref(false)
const acting = ref(false)

const detail = ref({})

// ---------- 存量活动 AI 兴趣标签补全 ----------
const aiTagVisible = ref(false)
const aiTagGenerating = ref(false)
const aiTagSaving = ref(false)
const aiTagError = ref('')
const aiTagSuggestions = ref([])
const aiTagCustomSuggestions = ref([])
const aiTagOptions = ref([])
const aiTagSelected = ref([])

const aiTagGroups = computed(() => {
  const groups = new Map()
  for (const tag of aiTagSuggestions.value) {
    const key = tag.categoryName || '未分类'
    if (!groups.has(key)) {
      groups.set(key, [])
    }
    groups.get(key).push(tag)
  }
  return Array.from(groups, ([categoryName, tags]) => ({ categoryName, tags }))
})

function confidenceText(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) return '—'
  return `${Math.round(number * 100)}%`
}

function toggleAiTag(id) {
  const current = aiTagSelected.value
  aiTagSelected.value = current.includes(id)
    ? current.filter((item) => item !== id)
    : current.concat(id)
}

async function loadAiTagOptions() {
  try {
    const tags = await listTags(1)
    aiTagOptions.value = tags || []
  } catch (e) {
    ElMessage.warning('公共兴趣标签加载失败，仍可使用 AI 推荐标签')
  }
}

function mergeAiTagOptions(tags) {
  const ids = new Set(aiTagOptions.value.map((item) => item.id))
  const extras = (tags || []).filter((item) => !ids.has(item.id))
  if (extras.length) {
    aiTagOptions.value = aiTagOptions.value.concat(extras)
  }
}

async function openAiInterestTags() {
  if (!canWrite.value || hasInterestTags.value) {
    return
  }
  aiTagVisible.value = true
  aiTagError.value = ''
  aiTagSuggestions.value = []
  aiTagCustomSuggestions.value = []
  aiTagSelected.value = []
  await loadAiTagOptions()
  await generateAiInterestTags()
}

/**
 * 每次生成前重新读取活动详情，避免使用详情页过期信息；
 * 只调用现有 AI 兴趣标签接口，不重新生成整份策划方案。
 */
async function generateAiInterestTags() {
  if (aiTagGenerating.value) return
  aiTagGenerating.value = true
  aiTagError.value = ''
  try {
    const latest = await getActivityDetail(route.params.id)
    if (!isAdmin.value
        && !(isOwner.value && latest.creatorId === userStore.userInfo?.userId)) {
      ElMessage.error('无权管理该活动')
      aiTagVisible.value = false
      return
    }
    if (Array.isArray(latest.interestTags) && latest.interestTags.length) {
      detail.value = latest
      aiTagVisible.value = false
      ElMessage.info('该活动已有兴趣标签，无需补全')
      return
    }
    detail.value = latest
    const data = await generateActivityInterestTags({
      activityName: latest.activityName,
      keywords: null,
      goal: null,
      description: latest.description || null,
      activityType: latest.typeName || null
    })
    if (data?.aiAvailable === false) {
      aiTagError.value = data.message || 'AI 标签建议暂时不可用，请手动选择兴趣标签'
      aiTagSuggestions.value = []
      aiTagCustomSuggestions.value = []
      aiTagSelected.value = []
      return
    }
    aiTagSuggestions.value = data?.interestTags || []
    aiTagCustomSuggestions.value = data?.customTagSuggestions || []
    aiTagSelected.value = aiTagSuggestions.value.map((tag) => tag.id)
    mergeAiTagOptions(aiTagSuggestions.value.map((tag) => ({
      id: tag.id,
      tagName: tag.tagName,
      categoryName: tag.categoryName
    })))
    if (!aiTagSuggestions.value.length) {
      aiTagError.value = data?.message || 'AI 未给出相关标签，请手动选择'
    }
  } catch (e) {
    aiTagSuggestions.value = []
    aiTagCustomSuggestions.value = []
    aiTagSelected.value = []
    aiTagError.value = e?.message || 'AI 标签生成失败，可手动选择兴趣标签'
  } finally {
    aiTagGenerating.value = false
  }
}

async function saveAiInterestTags() {
  if (aiTagSaving.value) return
  if (!aiTagSelected.value.length) {
    ElMessage.warning('请至少选择一个兴趣标签')
    return
  }
  aiTagSaving.value = true
  try {
    await updateActivityInterestTags(route.params.id, aiTagSelected.value)
    ElMessage.success('活动兴趣标签已保存')
    aiTagVisible.value = false
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示，保留弹窗便于调整后重试
  } finally {
    aiTagSaving.value = false
  }
}

// 报名（学生本人状态）
const myRegistration = ref({ status: null })
// 报名冲突预检（学生）
const conflictCheck = ref(null)
// 报名管理（名单）
const regLoading = ref(false)
const regExporting = ref(false)
const regRows = ref([])
const regTotal = ref(0)
const regQuery = reactive({
  pageNum: 1,
  pageSize: 10,
  keyword: '',
  status: null,
  attendanceStatus: null
})
const regDetailVisible = ref(false)
const regDetail = ref(null)

const regCancelVisible = ref(false)
const regCancelRow = ref(null)
const regCancelMode = ref('valid')
const regCancelFormRef = ref()
const regCancelSaving = ref(false)
const regConfirmingId = ref(null)
const regCancelForm = reactive({ reason: '' })
const regCancelRules = {
  reason: [
    {
      validator: (_rule, value, callback) => {
        if (!value || !String(value).trim()) callback(new Error('请填写取消原因'))
        else if (String(value).length > 500) callback(new Error('取消原因不能超过500字'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}
const regStats = ref({ total: 0, registered: 0, pending: 0, cancelled: 0 })

// 签到（学生本人状态，只读）
const myAttendance = ref({})
const attExporting = ref(false)
const attStatsLoading = ref(false)
const attStatsError = ref('')
const attStats = ref({ registered: 0, signed: 0, unsigned: 0, rate: 0 })
const attendanceRate = computed(() => {
  // 有效报名为 0 时明确显示 0%，不进行除法；后端同样返回 0.0，避免 NaN/Infinity
  if (!attStats.value.registered) return '0%'
  const rate = Number(attStats.value.rate)
  return Number.isFinite(rate) ? `${rate.toFixed(1)}%` : '0%'
})
const attendanceScopeNote = computed(() => {
  const status = detail.value.status
  if (status === 4) return '活动已结束，未签到人数为最终统计结果。'
  if (status === 6) return '活动已归档，未签到人数为最终统计结果。'
  if (status === 5) return '活动已取消，统计基于当前保留的有效报名与签到记录。'
  if (status === 2 || status === 3) {
    return '活动尚未结束，当前为实时签到统计；未签到人数不是最终缺席人数。'
  }
  return '活动尚未发布，当前统计仅供参考。'
})

// 评价（学生本人状态 + 提交表单）
const myEvaluation = ref({})
const evaForm = reactive({ rating: 0, content: '' })
const evaSubmitting = ref(false)
// 评价管理（列表 + 统计）
const evaLoading = ref(false)
const evaRows = ref([])
const evaTotal = ref(0)
const evaQuery = reactive({ pageNum: 1, pageSize: 10 })
const evaStatsLoading = ref(false)
const evaStatsError = ref('')
const evaError = ref('')
const evaStats = ref({ total: 0, averageRating: null, distribution: [] })
const evaAverageDisplay = computed(() => {
  const avg = evaStats.value.averageRating
  return avg == null ? '—' : Number(avg).toFixed(1)
})
const evaDistributionRows = computed(() => {
  const total = evaStats.value.total || 0
  return (evaStats.value.distribution || []).map((item) => ({
    ...item,
    percent: total > 0 ? Math.round((item.count / total) * 1000) / 10 : 0
  }))
})

// ---------- AI 活动反馈分析 ----------
const feedbackVisible = ref(false)
const feedbackLoading = ref(false)
const feedbackError = ref('')
const feedbackData = ref(null)
const feedbackAnalysis = computed(() => feedbackData.value?.analysis || {})
const feedbackAverageDisplay = computed(() => {
  const average = feedbackData.value?.statistics?.averageRating
  return average == null ? '—' : Number(average).toFixed(1)
})
const feedbackDistributionRows = computed(() =>
  (feedbackData.value?.statistics?.distribution || []).map((item) => ({
    ...item,
    percent: Number(item.percentage) || 0
  }))
)

// 成果照片（全角色可见，管理员/负责人可上传删除）
const results = ref([])
const resultUploading = ref(false)

const status = computed(() => detail.value.status)
const isAuditRejected = computed(
  () => status.value === ACTIVITY_STATUS.DRAFT && detail.value.latestAuditResult === 2
)
// 审核通过只在活动已进入发布后的生命周期展示，避免草稿/重新提交审核时出现歧义
const isAuditApproved = computed(
  () =>
    detail.value.latestAuditResult === 1 &&
    [ACTIVITY_STATUS.PUBLISHED, ACTIVITY_STATUS.IN_PROGRESS, ACTIVITY_STATUS.ENDED, ACTIVITY_STATUS.ARCHIVED].includes(
      status.value
    )
)
const isDraft = computed(() => status.value === ACTIVITY_STATUS.DRAFT && !detail.value.awaitingPublication)
const isPending = computed(() => status.value === ACTIVITY_STATUS.PENDING)
const isPublishedOrInProgress = computed(
  () => status.value === ACTIVITY_STATUS.PUBLISHED || status.value === ACTIVITY_STATUS.IN_PROGRESS
)
const isEndedOrCancelled = computed(
  () => status.value === ACTIVITY_STATUS.ENDED || status.value === ACTIVITY_STATUS.CANCELLED
)
const editable = computed(() => isDraft.value || isPublishedOrInProgress.value)
// 成果上传/删除与后端一致：仅已发布及之后、且未取消未归档的活动可操作
const canManageResults = computed(
  () =>
    status.value === ACTIVITY_STATUS.PUBLISHED ||
    status.value === ACTIVITY_STATUS.IN_PROGRESS ||
    (status.value === ACTIVITY_STATUS.ENDED && isOwner.value && ['OPEN','RECTIFY'].includes(detail.value.executionStage))
)

// 后端返回 "yyyy-MM-dd HH:mm"；显式替换分隔符，避免 Safari 解析失败
function toTimestamp(value) {
  if (!value) return null
  const time = new Date(String(value).replace(/-/g, '/')).getTime()
  return Number.isNaN(time) ? null : time
}

// D3：结束边界同时看状态与结束时间，避免定时任务最长 60 秒延迟期间前端仍展示可操作按钮。
// 后端仍是最终权威，这里只保证按钮语义与后端规则一致。
const hasEnded = computed(() => {
  if (status.value === ACTIVITY_STATUS.ENDED) return true
  const end = toTimestamp(detail.value.endTime)
  return end !== null && Date.now() >= end
})

const signupOpen = computed(() => {
  const now = Date.now()
  const start = toTimestamp(detail.value.signupStartTime)
  const end = toTimestamp(detail.value.signupEndTime)
  return (start === null || now >= start) && (end === null || now < end + 60000)
})

const canRegister = computed(
  () => !detail.value?.forceParticipation && isPublishedOrInProgress.value && !hasEnded.value && signupOpen.value
)
// 活动取消后不允许再确认待确认报名；结束后同样不允许
const canConfirm = computed(() => isPublishedOrInProgress.value && !hasEnded.value)
// 已取消/已归档活动的报名由后端拒绝；活动结束后仍允许取消待确认报名
const canCancelPending = computed(
  () => status.value !== ACTIVITY_STATUS.CANCELLED && status.value !== ACTIVITY_STATUS.ARCHIVED
)

const registerBlockedText = computed(() => {
  if (detail.value?.forceParticipation) return '本活动仅由系统按指定范围自动报名。'
  if (status.value === ACTIVITY_STATUS.CANCELLED) return '活动已取消，不可报名'
  if (status.value === ACTIVITY_STATUS.ARCHIVED) return '活动已归档，不可报名'
  if (hasEnded.value) return '活动已结束，不可报名'
  if (status.value === ACTIVITY_STATUS.DRAFT || status.value === ACTIVITY_STATUS.PENDING) {
    return '活动尚未发布'
  }
  const now = Date.now()
  const start = toTimestamp(detail.value.signupStartTime)
  const end = toTimestamp(detail.value.signupEndTime)
  if (start !== null && now < start) return '报名尚未开始'
  if (end !== null && now >= end + 60000) return '报名已截止'
  return '当前不可报名'
})

const audits = computed(() => detail.value.audits || [])
// 变更历史（管理员/负责人）：独立刷新，便于延期/变更/归档后立即看到记录
const changeLogs = ref([])

// ---------- 负责人指派/转交 ----------
const ownerVisible = ref(false)
const ownerFormRef = ref()
const ownerSaving = ref(false)
const ownerCandidateLoading = ref(false)
const ownerCandidates = ref([])
const ownerForm = reactive({ ownerId: null, reason: '' })
const ownerRules = {
  ownerId: [{ required: true, message: '请选择新负责人', trigger: 'change' }],
  reason: [
    {
      validator: (_rule, value, callback) => {
        if (!value || !String(value).trim()) callback(new Error('请填写操作原因'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}
const ownerOptions = computed(() =>
  ownerCandidates.value.filter((item) => item.id !== detail.value.creatorId)
)

const ownerHistoryVisible = ref(false)
const ownerHistoryLoading = ref(false)
const ownerHistoryError = ref('')
const ownerHistory = ref([])

// 报名条件名称由后端随详情一并返回（专业/年级/班级字典接口仅 ADMIN 可用，不能由前端反查）
const conditionText = computed(() => {
  const c = detail.value.conditions || {}
  return {
    major: c.majorNames || [],
    grade: c.gradeNames || [],
    cls: c.classNames || [],
    skill: c.skillNames || []
  }
})

function back() {
  router.push('/activity')
}

function openEdit() {
  router.push(`/activity/edit/${route.params.id}`)
}

function openConditions() {
  router.push(`/activity/conditions/${route.params.id}`)
}

async function reloadDetail() {
  detail.value = await getActivityDetail(route.params.id)
}

async function loadChangeLogs() {
  try {
    const logs = await getActivityChanges(route.params.id)
    // 负责人变更使用独立历史（含原/新负责人姓名），不在通用变更表中重复显示原始用户 ID
    changeLogs.value = (logs || []).filter(
      (item) => item.changeType !== 'OWNER_ASSIGN' && item.changeType !== 'OWNER_TRANSFER'
    )
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 负责人指派/转交操作 ----------

async function searchOwnerCandidates(keyword) {
  ownerCandidateLoading.value = true
  try {
    const list = await qualifiedOwners(detail.value.hostOrganizationId,
      (detail.value.undertakingOrganizations || []).map(o => o.id), keyword)
    ownerCandidates.value = list || []
  } catch (e) {
    ownerCandidates.value = []
  } finally {
    ownerCandidateLoading.value = false
  }
}

function openOwnerDialog() {
  if (!isAdmin.value || !detail.value.hostOrganizationId) return
  ownerForm.ownerId = null
  ownerForm.reason = ''
  ownerCandidates.value = []
  ownerVisible.value = true
  searchOwnerCandidates('')
}

function ownerDisplay(id, name, username) {
  if (name) return name
  if (username) return username
  return id ? `用户 #${id}` : '—'
}

async function submitOwnerChange() {
  // 从校验、二次确认到接口返回全程置忙，避免连点产生两次负责人变更/通知
  if (ownerSaving.value) return
  ownerSaving.value = true
  try {
    await ownerFormRef.value.validate()
  } catch (e) {
    ownerSaving.value = false
    return
  }
  const target = ownerCandidates.value.find((item) => item.id === ownerForm.ownerId)
  const targetName = target ? `${target.realName || target.username}（${target.username}）` : `用户 #${ownerForm.ownerId}`
  try {
    await ElMessageBox.confirm(
      `确认将活动负责人从「${detail.value.creatorName || '—'}」更换为「${targetName}」吗？变更后原负责人将不再负责该活动。`,
      '确认更换负责人',
      { type: 'warning' }
    )
  } catch (e) {
    ownerSaving.value = false
    return
  }
  try {
    const result = await changeActivityOwner(route.params.id, {
      ownerId: ownerForm.ownerId,
      reason: ownerForm.reason.trim()
    })
    const notification = result?.notification
    const oldName = result?.oldOwnerName || '—'
    const newName = result?.newOwnerName || targetName
    const isTransfer = result?.transfer === true
    const action = isTransfer ? '转交' : '指派'
    const base = isTransfer ? `原负责人：${oldName}；新负责人：${newName}。` : `新负责人：${newName}。`
    if (notification?.success) {
      ElNotification({
        title: `负责人${action}成功`,
        message: `${base}${notification.message || '站内通知已发送'}`,
        type: 'success',
        duration: 5000
      })
    } else if (notification) {
      ElNotification({
        title: `负责人${action}成功，通知未发送`,
        message: `${base}${notification.message || '站内通知发送失败'}`,
        type: 'warning',
        duration: 7000
      })
    } else {
      ElMessage.success('负责人已更新')
    }
    ownerVisible.value = false
    await reloadDetail()
    if (ownerHistoryVisible.value) {
      await loadOwnerHistory()
    }
  } catch (e) {
    // 拦截器已提示具体原因
  } finally {
    ownerSaving.value = false
  }
}

async function openOwnerHistory() {
  ownerHistoryVisible.value = true
  await loadOwnerHistory()
}

async function loadOwnerHistory() {
  ownerHistoryLoading.value = true
  ownerHistoryError.value = ''
  try {
    ownerHistory.value = await getActivityOwnerHistory(route.params.id)
  } catch (e) {
    ownerHistory.value = []
    ownerHistoryError.value = e?.message || '负责人变更历史加载失败'
  } finally {
    ownerHistoryLoading.value = false
  }
}

function changeTypeName(type) {
  const map = {
    POSTPONE: '延期',
    KEY_CHANGE: '关键信息变更',
    CANCEL: '取消',
    ARCHIVE: '归档',
    ATTENDANCE_CORRECTION: '签到修正',
    OWNER_ASSIGN: '首次指派',
    APPLICATION_GENERATED: '立项生成活动',
    OWNER_TRANSFER: '负责人转交',
    REGISTRATION_CANCEL: '代取消报名',
    REGISTRATION_CONFIRM: '代确认待确认报名',
    REGISTRATION_PENDING_CANCEL: '代取消待确认报名'
  }
  return map[type] || type
}

function fieldName(field) {
  const map = {
    status: '状态',
    location: '地点',
    start_time: '开始时间',
    end_time: '结束时间',
    signup_start_time: '报名开始时间',
    signup_end_time: '报名截止时间',
    max_participants: '人数上限',
    major_condition: '专业条件',
    grade_condition: '年级条件',
    class_condition: '班级条件',
    skill_condition: '技能条件',
    registration_status: '报名状态'
  }
  return map[field] || field || '—'
}

async function loadData() {
  loading.value = true
  try {
    // 报名条件名称已随详情返回，不再调用专业/年级/班级字典接口
    // （这三个接口仅 ADMIN 可用，学生调用会 403 并使整页数据加载失败）
    detail.value = await getActivityDetail(route.params.id)
    // 角色相关数据：成果照片全角色可见；学生查本人报名/签到/评价状态；管理员/负责人查名单与统计
    const tasks = canOperate.value || isStudent.value ? [loadResults()] : []
    if (isStudent.value) tasks.push(loadMyRegistration(), loadMyAttendance(), loadMyEvaluation(), loadConflictCheck())
    if (canWrite.value) tasks.push(loadChangeLogs())
    if (canOperate.value) {
      tasks.push(loadRegistrations(), loadRegistrationStats(), loadAttendanceStats(),
        loadEvaluationStats(), loadEvaluations())
    }
    await Promise.all(tasks)
    if (route.query.action === 'audit') openAudit()
    else if (route.query.action === 'cancel') openCancel()
    else if (route.query.action === 'postpone') openPostpone()
    else if (route.query.action === 'change') openKeyChange()
    else if (route.query.action === 'owner') openOwnerDialog()
  } finally {
    loading.value = false
    ready.value = true
    const section=route.query.section
    if (isOwner.value && ['registration','attendance','feedback'].includes(section)) {
      await nextTick()
      document.getElementById('owner-'+section)?.scrollIntoView({block:'start'})
    }
  }
}

// ---------- 报名（学生） ----------
async function loadMyRegistration() {
  try {
    myRegistration.value = await getMyRegistration(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

async function loadConflictCheck() {
  try {
    conflictCheck.value = await checkConflict(route.params.id)
  } catch (e) {
    conflictCheck.value = null
  }
}

async function handleRegister() {
  acting.value = true
  try {
    await register(route.params.id)
    ElMessage.success('报名成功')
    await loadMyRegistration()
    await loadConflictCheck()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

async function handleConfirmRegistration() {
  acting.value = true
  try {
    await confirmRegistration(route.params.id)
    ElMessage.success('已确认继续参加')
    await loadMyRegistration()
    await loadConflictCheck()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

async function handleCancelRegistration() {
  try {
    await ElMessageBox.confirm('确定取消报名吗？', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await cancelRegistration(route.params.id)
    ElMessage.success('已取消报名')
    await loadMyRegistration()
    await loadConflictCheck()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 报名管理（管理员/负责人） ----------
/** 报名筛选参数：空字符串/空选项按未传处理，避免后端类型绑定失败 */
function regFilterParams() {
  const keyword = String(regQuery.keyword || '').trim()
  return {
    keyword: keyword || undefined,
    sourceType: regQuery.sourceType || undefined,
    status: regQuery.status === '' || regQuery.status === null || regQuery.status === undefined
      ? undefined
      : regQuery.status,
    attendanceStatus:
      regQuery.attendanceStatus === '' || regQuery.attendanceStatus === null
      || regQuery.attendanceStatus === undefined
        ? undefined
        : regQuery.attendanceStatus
  }
}

function handleRegSearch() {
  regQuery.pageNum = 1
  loadRegistrations()
}

function handleRegReset() {
  regQuery.keyword = ''
  regQuery.sourceType = null
  regQuery.status = null
  regQuery.attendanceStatus = null
  regQuery.pageNum = 1
  loadRegistrations()
}

function openRegDetail(row) {
  regDetail.value = row
  regDetailVisible.value = true
}

function openRegCancel(row) {
  if (!canWrite.value || !row) return
  if (row.status !== 1 && row.status !== 2) return
  if (row.status === 1 && row.attendanceStatus) return
  regCancelRow.value = row
  regCancelMode.value = row.status === 2 ? 'pending' : 'valid'
  regCancelForm.reason = ''
  regCancelVisible.value = true
}

async function refreshRegistrationsAfterAction() {
  await loadRegistrations()
  // 当前页最后一条记录被处理掉时，回到上一页而不是停留在空页
  if (!regRows.value.length && regQuery.pageNum > 1) {
    regQuery.pageNum = regTotal.value > 0 ? regQuery.pageNum - 1 : 1
    await loadRegistrations()
  }
  await loadRegistrationStats()
}

async function submitRegCancel() {
  if (regCancelSaving.value || !regCancelRow.value) return
  try {
    await regCancelFormRef.value.validate()
  } catch (e) {
    return
  }
  const reason = String(regCancelForm.reason || '').trim()
  if (!reason) return
  regCancelSaving.value = true
  try {
    if (regCancelMode.value === 'pending') {
      await cancelPendingRegistrationByManager(route.params.id, regCancelRow.value.id, { reason })
      ElMessage.success('待确认报名已代取消')
    } else {
      await cancelRegistrationByManager(route.params.id, regCancelRow.value.id, { reason })
      ElMessage.success('报名已代取消')
    }
    regCancelVisible.value = false
    await refreshRegistrationsAfterAction()
  } catch (e) {
    // 失败时保留弹窗和原因；具体错误由请求拦截器提示
  } finally {
    regCancelSaving.value = false
  }
}

async function handleRegConfirm(row) {
  if (!canWrite.value || !row || row.status !== 2 || regConfirmingId.value) return
  try {
    await ElMessageBox.confirm(
      `确认代确认「${row.studentName}（${row.studentNo}）」继续参加该活动吗？系统会重新检查报名资格、活动人数、课表和活动冲突。`,
      '代确认待确认报名',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  regConfirmingId.value = row.id
  try {
    await confirmRegistrationByManager(route.params.id, row.id)
    ElMessage.success('待确认报名已代确认')
    await refreshRegistrationsAfterAction()
  } catch (e) {
    // 后端具体原因由请求拦截器提示
  } finally {
    regConfirmingId.value = null
  }
}

async function loadRegistrations() {
  regLoading.value = true
  try {
    const data = await pageRegistrations(route.params.id, {
      pageNum: regQuery.pageNum,
      pageSize: regQuery.pageSize,
      ...regFilterParams()
    })
    regRows.value = data.rows
    regTotal.value = data.total
  } catch (e) {
    // 拦截器已提示
  } finally {
    regLoading.value = false
  }
}

async function loadRegistrationStats() {
  try {
    regStats.value = await getRegistrationStats(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

function exportFileName(prefix) {
  const name = String(detail.value.activityName || route.params.id)
    .replace(/[\\/:*?"<>|]/g, '_')
    .slice(0, 50)
  return `${prefix}_${name}_${downloadTimestamp()}.xlsx`
}

async function handleExportRegistrations() {
  regExporting.value = true
  try {
    const result = await exportRegistrations(route.params.id, regFilterParams())
    if (await downloadExcel(result, exportFileName('报名名单'))) {
      ElMessage.success('报名名单导出成功')
    }
  } catch (e) {
    // 网络错误已由请求拦截器提示
  } finally {
    regExporting.value = false
  }
}

function regStatusName(status) {
  if (status === 1) return '已报名'
  if (status === 2) return '待确认'
  return '已取消'
}

function regStatusTag(status) {
  if (status === 1) return 'success'
  if (status === 2) return 'warning'
  return 'info'
}

// ---------- 签到（学生，只读） ----------
async function loadMyAttendance() {
  try {
    myAttendance.value = await getMyAttendance(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 签到管理（管理员/负责人：搜索 + 代签到） ----------
async function loadAttendanceStats() {
  attStatsLoading.value = true
  attStatsError.value = ''
  try {
    attStats.value = await getAttendanceStats(route.params.id)
  } catch (e) {
    // 拦截器已提示，同时保留区块内的重试入口
    attStatsError.value = '签到统计加载失败，请重试'
  } finally {
    attStatsLoading.value = false
  }
}

async function handleExportAttendances() {
  attExporting.value = true
  try {
    const result = await exportAttendances(route.params.id)
    if (await downloadExcel(result, exportFileName('签到记录'))) {
      ElMessage.success('签到记录导出成功')
    }
  } catch (e) {
    // 网络错误已由请求拦截器提示
  } finally {
    attExporting.value = false
  }
}

// ---------- 评价（学生） ----------
async function loadMyEvaluation() {
  try {
    myEvaluation.value = await getMyEvaluation(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

async function handleSubmitEvaluation() {
  if (!evaForm.rating) {
    ElMessage.warning('请先选择评分')
    return
  }
  evaSubmitting.value = true
  try {
    await createEvaluation(route.params.id, { rating: evaForm.rating, content: evaForm.content || null })
    ElMessage.success('评价成功')
    evaForm.rating = 0
    evaForm.content = ''
    await loadMyEvaluation()
  } catch (e) {
    // 拦截器已提示
  } finally {
    evaSubmitting.value = false
  }
}

// ---------- 评价管理（管理员/负责人） ----------
async function loadEvaluationStats() {
  evaStatsLoading.value = true
  evaStatsError.value = ''
  try {
    evaStats.value = await getEvaluationStats(route.params.id)
  } catch (e) {
    // 拦截器已提示，同时保留区块内的重试入口
    evaStatsError.value = '评价统计加载失败，请重试'
  } finally {
    evaStatsLoading.value = false
  }
}

async function loadEvaluations() {
  evaLoading.value = true
  evaError.value = ''
  try {
    const data = await pageEvaluations(route.params.id, {
      pageNum: evaQuery.pageNum,
      pageSize: evaQuery.pageSize
    })
    evaRows.value = data.rows
    evaTotal.value = data.total
  } catch (e) {
    // 拦截器已提示，同时保留列表内的重试入口
    evaError.value = '评价列表加载失败，请重试'
  } finally {
    evaLoading.value = false
  }
}

function feedbackErrorMessage(error) {
  const message = error?.message || ''
  if (message.includes('登录') || message.includes('未认证')) {
    return '登录状态已失效，请重新登录后再试'
  }
  if (message.includes('无权')) {
    return message
  }
  if (message.includes('暂无有效评价')) {
    return message
  }
  if (error?.code === 'ECONNABORTED' || message.toLowerCase().includes('timeout')) {
    return 'AI 分析响应超时，请稍后重试'
  }
  if (message.includes('AI 服务')) {
    return message
  }
  return 'AI 活动反馈分析失败，请稍后重试'
}

function openFeedbackAnalysis() {
  feedbackVisible.value = true
  runFeedbackAnalysis()
}

/**
 * 每次分析前清空旧结果，避免把上一次结果显示成本次最新结果。
 * 请求期间通过 feedbackLoading 阻止重复提交。
 */
async function runFeedbackAnalysis() {
  if (feedbackLoading.value) return
  feedbackLoading.value = true
  feedbackError.value = ''
  feedbackData.value = null
  try {
    feedbackData.value = await analyzeActivityFeedback(route.params.id)
  } catch (error) {
    feedbackError.value = feedbackErrorMessage(error)
  } finally {
    feedbackLoading.value = false
  }
}

async function reanalyzeFeedback() {
  if (feedbackLoading.value) return
  if (feedbackData.value) {
    try {
      await ElMessageBox.confirm(
        '将重新读取当前有效评价数据，本次显示的结果会被新分析结果替换。是否继续？',
        '重新分析确认',
        { type: 'info' }
      )
    } catch (e) {
      return
    }
  }
  runFeedbackAnalysis()
}

// ---------- 成果照片 ----------
async function loadResults() {
  try {
    results.value = await listActivityResults(route.params.id)
  } catch (e) {
    // 拦截器已提示
  }
}

// 上传前轻量校验（收紧，后端仍会二次校验；不在此放宽限制）
function beforeResultUpload(file) {
  const ext = (file.name.split('.').pop() || '').toLowerCase()
  if (!['jpg', 'jpeg', 'png', 'webp'].includes(ext)) {
    ElMessage.error('仅支持 jpg/png/webp 格式图片')
    return false
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.error('文件大小不能超过10MB')
    return false
  }
  return true
}

async function doUpload(options) {
  resultUploading.value = true
  try {
    const formData = new FormData()
    formData.append('file', options.file)
    await uploadActivityResult(route.params.id, formData)
    ElMessage.success('上传成功')
    await loadResults()
  } catch (e) {
    // 拦截器已提示
  } finally {
    resultUploading.value = false
  }
}

async function handleDeleteResult(item) {
  try {
    await ElMessageBox.confirm('确定删除该成果照片吗？', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  try {
    await deleteActivityResult(item.id)
    ElMessage.success('删除成功')
    await loadResults()
  } catch (e) {
    // 拦截器已提示
  }
}

// ---------- 提交审核 ----------
async function handlePublish() {
  if (acting.value) return
  acting.value = true
  try {
    const hint = detail.value.forceParticipation ? '发布后系统将为符合范围和资格的学生自动报名。' : '发布后学生可按报名时间参与。'
    await ElMessageBox.confirm('请核对活动时间、地点、人数与参与要求。'+hint, '确认发布活动', {confirmButtonText:'确认发布',cancelButtonText:'继续核对'})
    await publishActivity(route.params.id)
    ElMessage.success('活动已发布')
    await reloadDetail()
  } catch (e) {
    // 取消不提交，业务错误由统一请求拦截器展示。
  } finally {
    acting.value = false
  }
}

async function handleSubmit() {
  try {
    await ElMessageBox.confirm('提交后将进入审核流程，确定提交吗？', '提交审核', { type: 'warning' })
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await submitActivity(route.params.id)
    ElMessage.success('已提交审核')
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 删除 ----------
async function handleDelete() {
  try {
    await ElMessageBox.confirm('确定删除该活动吗？删除后不可恢复。', '提示', { type: 'warning' })
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await deleteActivity(route.params.id)
    ElMessage.success('删除成功')
    router.push('/activity')
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 审核 ----------
const auditVisible = ref(false)
const auditFormRef = ref()
const auditForm = reactive({ approved: true, remark: '' })
const auditRules = {
  remark: [
    {
      validator: (_rule, value, callback) => {
        if (!auditForm.approved && !value) callback(new Error('驳回原因不能为空'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

function openAudit() {
  if (!(isAdmin.value && isPending.value)) return
  auditForm.approved = true
  auditForm.remark = ''
  auditVisible.value = true
}

async function submitAudit() {
  try {
    await auditFormRef.value.validate()
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await auditActivity(route.params.id, {
      approved: auditForm.approved,
      remark: auditForm.approved ? null : auditForm.remark
    })
    ElMessage.success(auditForm.approved ? '审核通过' : '已驳回')
    auditVisible.value = false
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 取消 ----------
const cancelVisible = ref(false)
const cancelFormRef = ref()
const cancelForm = reactive({ cancelReason: '', requireAck:true })
const cancelRules = {
  cancelReason: [{ required: true, message: '请输入取消原因', trigger: 'blur' }]
}

function openCancel() {
  if (!(canWrite.value && isPublishedOrInProgress.value)) return
  cancelForm.requireAck=true
  cancelForm.cancelReason = ''
  cancelVisible.value = true
}

async function submitCancel() {
  try {
    await cancelFormRef.value.validate()
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await cancelActivity(route.params.id, { cancelReason: cancelForm.cancelReason, requireAck:cancelForm.requireAck })
    ElMessage.success('活动已取消')
    cancelVisible.value = false
    await reloadDetail()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

// ---------- 延期 / 关键信息变更 / 归档 ----------
const timeShortcuts = datetimeShortcuts()

const postponeVisible = ref(false)
const postponeForm = reactive({
  startTime: '',
  endTime: '',
  signupStartTime: '',
  signupEndTime: '',
  reason: ''
})

function openPostpone() {
  if (!(canWrite.value && isPublishedOrInProgress.value)) return
  postponeForm.startTime = detail.value.startTime || ''
  postponeForm.endTime = detail.value.endTime || ''
  postponeForm.signupStartTime = ''
  postponeForm.signupEndTime = ''
  postponeForm.reason = ''
  postponeVisible.value = true
}

function checkPostponeTimes() {
  const { startTime, endTime, signupStartTime, signupEndTime } = postponeForm
  if (!startTime || !endTime) {
    ElMessage.warning('请选择延期后的活动开始与结束时间')
    return false
  }
  // 报名时间留空表示沿用原值，因此按「表单值 → 原活动时间」合并后再校验
  const message = firstTimeError({
    startTime,
    endTime,
    signupStartTime: signupStartTime || detail.value.signupStartTime || '',
    signupEndTime: signupEndTime || detail.value.signupEndTime || ''
  })
  if (message) {
    ElMessage.warning(message)
    return false
  }
  return true
}

async function submitPostpone() {
  if (!postponeForm.reason || !postponeForm.reason.trim()) {
    ElMessage.warning('请填写延期原因')
    return
  }
  if (!checkPostponeTimes()) return
  acting.value = true
  try {
    await postponeActivity(route.params.id, {
      startTime: postponeForm.startTime,
      endTime: postponeForm.endTime,
      signupStartTime: postponeForm.signupStartTime || null,
      signupEndTime: postponeForm.signupEndTime || null,
      reason: postponeForm.reason
    })
    ElMessage.success('延期成功，已重新校验受影响报名')
    postponeVisible.value = false
    await refreshManagementData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

const changeVisible = ref(false)
const changeConditions = ref(false)
const conditionOptions = ref({ majors: [], grades: [], classes: [], skillTags: [] })
const changeForm = reactive({
  location: '',
  startTime: '',
  endTime: '',
  signupStartTime: '',
  signupEndTime: '',
  maxParticipants: 0,
  majorIds: [],
  gradeIds: [],
  classIds: [],
  skillIds: [],
  reason: ''
})

const filteredChangeGrades = computed(() => {
  if (changeForm.majorIds.length === 0) return conditionOptions.value.grades
  return conditionOptions.value.grades.filter((g) => changeForm.majorIds.includes(g.majorId))
})
const filteredChangeClasses = computed(() => {
  if (changeForm.gradeIds.length === 0) return conditionOptions.value.classes
  return conditionOptions.value.classes.filter((c) => changeForm.gradeIds.includes(c.gradeId))
})
// 技能标签展示分组，提交仍使用 tag_id
const groupedChangeSkillTags = computed(() => groupTags(conditionOptions.value.skillTags))

function onChangeMajor() {
  changeForm.gradeIds = changeForm.gradeIds.filter((gid) => {
    const g = conditionOptions.value.grades.find((x) => x.id === gid)
    return g && changeForm.majorIds.includes(g.majorId)
  })
  changeForm.classIds = changeForm.classIds.filter((cid) => {
    const c = conditionOptions.value.classes.find((x) => x.id === cid)
    return c && changeForm.gradeIds.includes(c.gradeId)
  })
}

function onChangeGrade() {
  changeForm.classIds = changeForm.classIds.filter((cid) => {
    const c = conditionOptions.value.classes.find((x) => x.id === cid)
    return c && changeForm.gradeIds.includes(c.gradeId)
  })
}

async function openKeyChange() {
  if (!(canWrite.value && isPublishedOrInProgress.value)) return
  changeForm.location = detail.value.location || ''
  changeForm.startTime = detail.value.startTime || ''
  changeForm.endTime = detail.value.endTime || ''
  changeForm.signupStartTime = detail.value.signupStartTime || ''
  changeForm.signupEndTime = detail.value.signupEndTime || ''
  changeForm.maxParticipants = detail.value.maxParticipants ?? 0
  const c = detail.value.conditions || {}
  changeForm.majorIds = [...(c.majorIds || [])]
  changeForm.gradeIds = [...(c.gradeIds || [])]
  changeForm.classIds = [...(c.classIds || [])]
  changeForm.skillIds = [...(c.skillIds || [])]
  changeForm.reason = ''
  changeConditions.value = false
  try {
    const options = await getConditionOptions()
    conditionOptions.value = {
      majors: options?.majors || [],
      grades: options?.grades || [],
      classes: options?.classes || [],
      skillTags: options?.skillTags || []
    }
  } catch (e) {
    // 字典加载失败时仍可变更地点/时间/人数
  }
  changeVisible.value = true
}

async function submitKeyChange() {
  if (!changeForm.reason || !changeForm.reason.trim()) {
    ElMessage.warning('请填写变更原因')
    return
  }
  if (!changeForm.startTime || !changeForm.endTime) {
    ElMessage.warning('请选择活动开始与结束时间')
    return
  }
  if (!changeForm.signupStartTime || !changeForm.signupEndTime) {
    ElMessage.warning('请选择报名开始与截止时间')
    return
  }
  const timeMessage = firstTimeError(changeForm)
  if (timeMessage) {
    ElMessage.warning(timeMessage)
    return
  }
  const payload = {
    location: changeForm.location,
    startTime: changeForm.startTime,
    endTime: changeForm.endTime,
    signupStartTime: changeForm.signupStartTime,
    signupEndTime: changeForm.signupEndTime,
    maxParticipants: changeForm.maxParticipants,
    reason: changeForm.reason
  }
  if (changeConditions.value) {
    payload.majorIds = changeForm.majorIds
    payload.gradeIds = changeForm.gradeIds
    payload.classIds = changeForm.classIds
    payload.skillIds = changeForm.skillIds
  }
  acting.value = true
  try {
    await changeActivityKeyInfo(route.params.id, payload)
    ElMessage.success('关键信息变更成功')
    changeVisible.value = false
    await refreshManagementData()
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

async function handleArchive() {
  try {
    await ElMessageBox.confirm(
      '归档后活动进入只读状态，不可再报名、签到、上传成果或评价。确定归档吗？',
      '归档活动',
      { type: 'warning' }
    )
  } catch (e) {
    return
  }
  acting.value = true
  try {
    await archiveActivity(route.params.id)
    ElMessage.success('活动已归档')
    await Promise.all([reloadDetail(), loadChangeLogs()])
  } catch (e) {
    // 拦截器已提示
  } finally {
    acting.value = false
  }
}

/** 延期/关键信息变更后：活动、名单、统计、签到候选人、变更历史一起刷新 */
async function refreshManagementData() {
  await reloadDetail()
  if (!canOperate.value) return canWrite.value ? loadChangeLogs() : undefined
  await Promise.all([
    loadChangeLogs(),
    loadRegistrations(),
    loadRegistrationStats(),
 
    loadAttendanceStats(),
    loadEvaluationStats(),
    loadEvaluations()
  ])
}

onMounted(loadData)

// 同一路由组件切换到另一个活动时，报名筛选不能沿用上一个活动的条件
watch(
  () => route.params.id,
  () => {
    regQuery.keyword = ''
    regQuery.sourceType = null
    regQuery.status = null
    regQuery.attendanceStatus = null
    regQuery.pageNum = 1
    regQuery.pageSize = 10
    regDetailVisible.value = false
  }
)
</script>

<style scoped>
.section {
  margin-bottom: 12px;
}
.header {
  display: flex;
  align-items: center;
}
.header-export {
  margin-left: auto;
}
.search-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 12px 0;
}
.actions {
  margin-top: 16px;
}
.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
.sub-text {
  margin-top: 8px;
  color: #606266;
  font-size: 13px;
}
.stats-alert {
  margin-bottom: 12px;
}
.stats-scope-note {
  margin: 8px 0 0;
}
.eval-scope-note {
  margin: 8px 0 12px;
}
.rating-distribution {
  padding: 4px 0;
}
.rating-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 7px 0;
  font-size: 13px;
}
.rating-label {
  width: 42px;
  color: #606266;
}
.rating-bar {
  flex: 1;
  height: 10px;
  overflow: hidden;
  background: #f0f2f5;
  border-radius: 5px;
}
.rating-fill {
  height: 100%;
  border-radius: 5px;
  background: var(--el-color-primary);
  transition: width 0.3s;
}
.rating-count {
  width: 118px;
  color: #606266;
  text-align: right;
}
.eval-list-alert {
  margin-top: 12px;
}
.rate-row {
  display: flex;
  align-items: center;
  margin-bottom: 8px;
}
.conflict-alert {
  margin-bottom: 12px;
}
.conflict-item {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
  font-size: 13px;
}
.conflict-name {
  font-weight: 600;
}
.conflict-detail {
  color: #909399;
}
.rate-label {
  margin-right: 8px;
  color: #606266;
  font-size: 14px;
}
.poster-img {
  width: 240px;
  height: 135px;
  border-radius: 8px;
  border: 1px solid #ebeef5;
  background: #f5f7fa;
}
.poster-empty-text {
  color: #909399;
  font-size: 13px;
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
.upload-row {
  margin-bottom: 12px;
}
.result-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.result-item {
  position: relative;
  width: 120px;
  height: 120px;
}
.result-img {
  width: 120px;
  height: 120px;
  border-radius: 4px;
}
.result-del {
  position: absolute;
  top: 4px;
  right: 4px;
}
.owner-action {
  margin-left: 8px;
}
.owner-empty {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
}
.tag-item {
  margin: 0 8px 8px 0;
}
.ai-tag-tip {
  margin-bottom: 12px;
}
.ai-tag-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.ai-tag-body {
  min-height: 80px;
}
.ai-tag-group {
  margin-bottom: 14px;
}
.ai-tag-category {
  margin-bottom: 8px;
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 600;
}
.ai-tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.ai-tag-item {
  box-sizing: border-box;
  min-width: 220px;
  max-width: 340px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-fill-color-blank);
}
.ai-tag-selected {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.ai-tag-item-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.ai-tag-confidence {
  color: var(--app-text-secondary);
  font-size: 12px;
}
.ai-tag-reason {
  margin-top: 6px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
.ai-tag-empty {
  padding: 12px 0;
  color: var(--app-text-secondary);
  font-size: 13px;
}
.ai-tag-manual {
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed var(--el-border-color);
}
.ai-tag-manual-label {
  margin-bottom: 8px;
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 600;
}
.ai-tag-manual-tip {
  margin-top: 6px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
.feedback-entry-btn {
  margin-left: auto;
}
.feedback-body {
  min-height: 120px;
}
.feedback-alert {
  margin-bottom: 12px;
}
.feedback-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}
.feedback-title {
  color: var(--app-text);
  font-size: 16px;
  font-weight: 600;
}
.feedback-sub {
  margin-top: 4px;
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
.feedback-note {
  margin-bottom: 12px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--el-color-info-light-9);
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}
.feedback-stats {
  margin-bottom: 14px;
}
.feedback-distribution {
  margin-bottom: 16px;
  padding: 10px 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
}
.feedback-rating-row {
  display: flex;
  align-items: center;
  gap: 10px;
  line-height: 1.8;
}
.feedback-rating-label {
  width: 44px;
  flex-shrink: 0;
  color: var(--app-text-secondary);
  font-size: 12px;
}
.feedback-rating-bar {
  flex: 1;
  height: 8px;
  border-radius: 999px;
  background: var(--el-fill-color);
  overflow: hidden;
}
.feedback-rating-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--el-color-primary);
}
.feedback-rating-count {
  width: 110px;
  flex-shrink: 0;
  text-align: right;
  color: var(--app-text-secondary);
  font-size: 12px;
}
.feedback-section {
  margin-bottom: 16px;
}
.feedback-section-title {
  margin-bottom: 6px;
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
}
.feedback-text {
  margin: 0;
  color: var(--app-text-secondary);
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
}
.feedback-list {
  margin: 0;
  padding-left: 20px;
  color: var(--app-text-secondary);
  font-size: 13px;
  line-height: 1.8;
}
.feedback-empty-text {
  padding: 6px 0;
  color: var(--app-text-secondary);
  font-size: 12px;
}
.feedback-improvement {
  margin-bottom: 16px;
  padding: 12px 14px;
  border: 1px solid var(--el-color-warning-light-5);
  border-radius: 8px;
  background: var(--el-color-warning-light-9);
}
.feedback-improvement-title {
  margin-bottom: 6px;
  color: var(--el-color-warning-dark-2);
  font-size: 14px;
  font-weight: 600;
}
.feedback-limitation {
  margin-bottom: 14px;
}
.feedback-meta {
  color: var(--app-text-secondary);
  font-size: 12px;
  line-height: 1.6;
  text-align: right;
}
.reg-cancel-disabled {
  display: inline-block;
  margin-left: 8px;
}
</style>
