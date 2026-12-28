<template>
  <div v-loading="busy" class="application">
    <PageHeader :title="!opened ? '活动立项' : header.applicationNo || '新建立项申请'"
      :description="opened ? '必要审批全部通过后自动生成待发布活动，由负责人确认发布。' : '管理我的申请，查看当前授权范围内的立项记录。'">
      <template #actions>
        <template v-if="!opened">

          <el-button v-if="owner" @click="router.push('/ai/planner')">AI 辅助策划</el-button>
          <el-button v-if="owner" type="primary" :disabled="!eligible" @click="open()">新建申请</el-button>
        </template>
        <el-button v-else @click="back">返回列表</el-button>
      </template>
    </PageHeader>
    <template v-if="!opened">
      <el-alert v-if="owner && !eligible" title="请切换到已获得活动负责人授权的工作组织后再新建申请。" :closable="false" />
      <el-card>
        <div class="bar">
          <el-radio-group v-model="mine" @change="refresh(1)">
            <el-radio-button v-if="owner" :value="true">我的立项申请</el-radio-button>
            <el-radio-button v-if="!globalAdmin && !owner" :value="false">授权范围</el-radio-button>
            <el-radio-button v-if="reviewer" value="pending">我的待审批</el-radio-button>
          </el-radio-group>
          <template v-if="pending">
            <el-select v-model="filter.org" placeholder="审批组织" filterable clearable style="width:180px">
              <el-option v-for="o in orgs" :key="o.id" :label="o.orgName+' · '+o.orgCode" :value="o.id"/>
            </el-select>
            <el-select v-model="filter.type" placeholder="活动类型" clearable style="width:150px">
              <el-option v-for="t in types" :key="t.id" :label="t.typeName" :value="t.id"/>
            </el-select>
            <el-date-picker v-model="filter.dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="提交起日" end-placeholder="提交止日" />
            <el-button type="primary" @click="refresh(1)">查询</el-button>
          </template>
          <el-select v-else v-model="status" clearable placeholder="全部状态" style="width:160px" @change="refresh(1)">
            <el-option v-for="(label,key) in states" :key="key" :label="label" :value="key" />
          </el-select>
        </div>
        <el-table :data="rows" stripe>
          <el-table-column prop="applicationNo" label="申请编号" width="155" show-overflow-tooltip />
          <el-table-column label="申请名称" prop="title" min-width="180" show-overflow-tooltip />
          <el-table-column label="主办组织" prop="hostName" min-width="140" />
          <el-table-column label="申请人" prop="creatorName" />
          <el-table-column v-if="owner" label="预算（元）" width="140" align="right"><template #default="{row}">{{ row.totalBudget }}</template></el-table-column>
          <el-table-column v-if="pending" label="当前节点" min-width="170">
            <template #default="{row}">{{row.nodeOrg}} · {{row.nodeName}}</template>
          </el-table-column>
          <el-table-column v-else label="状态"><template #default="{row}"><el-tag>{{ states[row.applicationStatus] }}</el-tag></template></el-table-column>
          <el-table-column :label="pending?'提交时间':'更新时间'" width="175"><template #default="{row}">{{ time(pending?row.submitTime:row.updateTime) }}</template></el-table-column>
          <el-table-column label="操作" width="155"><template #default="{row}"><el-button link type="primary" @click="open(row.id)">查看</el-button>
            <el-button v-if="mine===true && row.applicationStatus==='DRAFT'" type="primary" link @click="open(row.id,null,true)">编辑草稿</el-button></template></el-table-column>
        </el-table>
        <div v-if="!pending" class="bar"><el-button :disabled="page===1" @click="refresh(page-1)">上一页</el-button>第 {{page}} 页
          <el-button :disabled="!more" @click="refresh(page+1)">下一页</el-button></div>
      </el-card>
    </template>
    <template v-else>
      <el-alert v-if="fromAi" type="warning" :closable="false" title="AI 建议尚未保存或提交。请核对时间、负责人及预算，建议金额不代表获批经费。" />
      <div class="bar">
        <el-tag>{{ states[header.applicationStatus] || '未保存' }}</el-tag>
        <span>申请人 · {{header.creatorName || store.realName}}</span>
        <span v-if="header.submitTime">提交于 {{time(header.submitTime)}}</span>
        <el-button v-if="data.editable && !scopeEditing && !editing" @click="edit">{{['REJECTED','RETURNED','WITHDRAWN'].includes(header.applicationStatus)?'修改后重新提交':'编辑申请'}}</el-button>
        <el-button v-if="data.editable && !scopeEditing && !editing && header.applicationStatus==='DRAFT'" type="primary" @click="transition('submit')">提交审批</el-button>
        <span v-if="header.applicationStatus==='DRAFT' && !data.editable && owner">仅申请人在主办组织拥有有效负责人授权时可编辑，请核对当前工作组织。</span>
        <el-button v-if="data.convertible" type="primary" @click="convert">生成正式活动草稿</el-button>
        <el-button v-else-if="header.activityId && (owner || reviewer) && !globalAdmin" type="primary"
          @click="router.push('/activity/detail/'+header.activityId)">查看正式活动 #{{header.activityId}}</el-button>
        <span v-else-if="header.applicationStatus==='APPROVED' && header.creatorId===store.userInfo.userId">切换至主办组织并确认负责人授权后可生成草稿</span>
        <el-button v-if="data.withdrawable" @click="transition('withdraw')">撤回申请</el-button>
      </div>
      <el-alert v-if="data.missingRule" type="warning" :closable="false"
        :title="'已保存草稿未匹配到'+({SCHOOL:'校级',COLLEGE:'学院',DEPARTMENT:'系级',FUNCTIONAL_DEPARTMENT:'职能部门'}[header.hostType] || '')+'立项审批规则。请管理员核对主办类型、活动类型和预算区间，再提交审批。'" />
      <el-alert v-if="header.applicationStatus==='PENDING_APPROVAL'" :closable="false" type="info"
        :title="data.finance?.adminPassed?'行政已通过，等待财务审批':data.finance?.status==='APPROVED'?'财务已通过，等待行政审批':form.needsFunding && data.finance?.status?'行政与财务并行审批中':'等待行政审批'" />
      <el-card v-if="data.finance && (data.finance.status || data.progress?.length)" header="财务审批进度">
        <div class="bar">
          <el-tag>{{ !form.needsFunding ? '无需审批' : nodeStates[data.finance.status] || '未发起并行审批' }}</el-tag>
          <span v-if="data.budgetVisible">当前申请 ¥ {{ total }}</span>
          <span v-if="form.needsFunding && data.finance.status==='APPROVED' && data.finance.approved!=null">最近核定 ¥ {{ data.finance.approved }}</span>
        </div>
        <el-table v-if="data.finance.nodes?.length" :data="data.finance.nodes" stripe>
          <el-table-column prop="version" label="财务版本" width="90"/>
          <el-table-column prop="org_name" label="组织"/>
          <el-table-column prop="step_name" label="审批节点"/>
          <el-table-column label="进度"><template #default="{row}">{{nodeStates[row.stage]}}</template></el-table-column>
          <el-table-column prop="actor" label="办理人"/>
          <el-table-column prop="opinion" label="审批意见"/>
        </el-table>
      </el-card>
      <el-card v-if="data.progress?.length" header="行政审批进度与意见">
        <el-table :data="data.progress" stripe>
          <el-table-column label="版本" prop="version" width="70"/>
          <el-table-column label="审批组织" prop="orgName"/>
          <el-table-column label="节点"><template #default="{row}">{{row.step}} · {{row.nodeName}}</template></el-table-column>
          <el-table-column label="状态"><template #default="{row}">
            <el-tag :type="row.nodeStatus==='PENDING'?'warning':'info'">{{nodeStates[row.nodeStatus]}}</el-tag>
          </template></el-table-column>
          <el-table-column label="办理人" prop="actor"/>
          <el-table-column label="意见" prop="opinion" min-width="160"/>
          <el-table-column label="办理时间" width="175"><template #default="{row}">{{time(row.processed)}}</template></el-table-column>
        </el-table>
      </el-card>
      <el-form label-position="top" :disabled="!editing">
        <el-card header="基本信息与主承办组织">
          <div class="grid">
            <el-form-item label="活动名称" required><el-input v-model="form.title" maxlength="200" /></el-form-item>
            <el-form-item label="活动类型">
              <el-select v-if="editing" v-model="form.activityTypeId" filterable><el-option v-for="t in types" :key="t.id" :value="t.id" :label="t.typeName" /></el-select>
              <span v-else>{{header.typeName || '未填'}}</span>
            </el-form-item>
            <el-form-item label="主办组织"><strong>{{ data.snapshot.hostName || header.hostName || currentName }}</strong></el-form-item>
            <el-form-item label="联合承办组织">
              <el-select v-if="editing" v-model="form.undertakingOrganizationIds" multiple filterable @change="search('')">
                <el-option v-for="o in options" :key="o.id" :label="o.orgName+' · '+o.orgCode" :value="o.id"/>
              </el-select>
              <span v-else>{{data.snapshot.undertakingNames.join('、') || '无'}}</span>
            </el-form-item>
            <el-form-item v-if="!form.venues?.length" label="非公共场地地点"><el-input v-model="form.location" maxlength="200" /></el-form-item>
            <el-form-item label="预计人数"><el-input-number v-model="form.participants" :min="1" :precision="0" /></el-form-item>
            <el-form-item v-for="(label,key) in times" :key="key" :label="label">
              <el-date-picker v-model="form[key]" type="datetime" format="YYYY-MM-DD HH:mm" :value-format="dateFormat" />
            </el-form-item>
          </div>
        </el-card>
      </el-form>
      <el-form label-position="top" :disabled="!editing && !scopeEditing">
        <el-card header="活动参与要求">
          <el-form-item label="签到模式">
            <el-radio-group :disabled="!editing" v-model="form.attendanceMode">
              <el-radio value="CHECK_IN_ONLY">单次签到</el-radio>
              <el-radio value="CHECK_IN_OUT">签到及签退</el-radio>
            </el-radio-group>
          </el-form-item>
          <div class="bar">
            <span>是否强制参与</span>
            <el-switch v-if="editing || scopeEditing" v-model="form.forceParticipation" aria-label="是否强制参与" />
            <el-tag :type="form.forceParticipation ? 'warning' : 'info'">{{ form.forceParticipation ? '已开启 · 强制参与' : '已关闭 · 自主报名' }}</el-tag>
            <span v-if="!editing && !scopeEditing">只读</span>
          </div>
          <p v-if="form.forceParticipation">发布时为范围内符合资格的学生自动报名，豁免课表冲突。人数超出活动容量时无法发布，其他活动冲突仍需检查。</p>
          <p v-else>关闭后，活动沿用现有自主报名机制，继续执行原有报名资格、课表冲突及名额限制检查。</p>
          <template v-if="form.forceParticipation">
            <el-form-item v-if="editing || scopeEditing" label="强制参与范围" required>
              <el-select v-model="selectedScopes" multiple filterable clearable placeholder="可组合选择学院、系和班级，或单选全校">
                <el-option-group v-for="(label,type) in scopeLabels" :key="type" :label="label">
                  <el-option v-for="s in targets.filter(t=>t.scopeType===type)" :key="scopeKey(s)" :value="scopeKey(s)"
                    :label="label+' · '+s.name" :disabled="selectedScopes.length>0 && (type==='SCHOOL' || form.participationScopes[0]?.scopeType==='SCHOOL') && !selectedScopes.includes(scopeKey(s))" />
                </el-option-group>
              </el-select>
              <el-text v-if="!targets.length" type="warning">当前组织下没有可选范围，请检查组织及学籍归属。</el-text>
            </el-form-item>
            <div v-else>参与范围　{{form.participationScopes?.map(s=>scopeLabels[s.scopeType]+' · '+s.name).join('；') || '未配置'}}</div>
          </template>
        </el-card>
      </el-form>
      <div v-if="!editing && data.scopeConfigurable" class="bar">
        <el-button v-if="!scopeEditing" @click="beginScope">配置参与要求</el-button>
        <template v-else>
          <el-button @click="open(header.id)">取消配置</el-button>
          <el-button type="primary" @click="saveScope">保存参与要求</el-button>
        </template>
      </div>
      <el-form label-position="top" :disabled="!editing">
        <VenueNeeds :form="form" :editing="editing" :pending="header.applicationStatus==='PENDING_APPROVAL'" />
        <el-card header="活动实施方案">
          <div class="grid">
            <el-form-item v-for="(label,key) in plan" :key="key" :label="label">
              <el-input v-if="editing" v-model="form[key]" type="textarea" :autosize="{minRows:3}" maxlength="5000" />
              <div v-else class="paragraph">{{form[key] || '未填'}}</div>
            </el-form-item>
          </div>
        </el-card>
        <el-card v-if="data.budgetVisible!==false" header="经费需求">
          <div class="bar">
            <el-radio-group v-model="form.needsFunding" :disabled="!editing">
              <el-radio :value="false">不需要经费</el-radio>
              <el-radio :value="true">需要经费</el-radio>
            </el-radio-group>
            <el-select v-if="form.needsFunding" v-model="form.fundingMode" :disabled="!editing" style="width:170px">
              <el-option label="事后报销" value="REIMBURSEMENT"/>
              <el-option label="预拨经费" value="ADVANCE"/>
            </el-select>
          </div>
          <p v-if="!form.needsFunding">无需财务审批。已有预算不会自动删除。</p>
          <template v-else>
            <p>使用下方附件区上传「预算说明」。同名预算项目合并汇总，最终以财务核定为准。</p>
            <div class="bar"><el-tag v-for="[item,sum] in groups" :key="item">{{ item }} · ¥ {{ money(sum) }}</el-tag></div>
          </template>
        </el-card>
        <el-card v-for="(section,key) in shownSections" :key="key" :header="section.title">
          <div v-for="(row,i) in form[key]" :key="i" class="entry">
            <div class="bar"><strong>{{section.title}} {{i+1}}</strong>
              <el-button v-if="editing" link type="danger" @click="form[key].splice(i,1)">移除</el-button>
            </div>
            <div class="grid">
              <el-form-item v-for="(label,field) in section.fields" :key="field" :label="label">
                <el-date-picker v-if="['start','end'].includes(field)" v-model="row[field]" type="datetime" format="YYYY-MM-DD HH:mm" :value-format="dateFormat" />
                <el-checkbox v-else-if="field==='execution'" v-model="row.execution" @change="mark(row)">与活动起止时间一致</el-checkbox>
                <template v-else-if="field==='ownerId'">
                  <el-select v-if="editing" v-model="row.ownerId" filterable remote clearable :remote-method="search" @visible-change="show=>show && search('')" placeholder="搜索有组织授权的负责人">
                    <el-option v-for="p in people" :key="p.id" :value="p.id" :label="p.realName || p.username" />
                  </el-select>
                  <span v-else>{{ data.snapshot.people[row.ownerId] || '待分配' }}</span>
                </template>
                <el-input v-else-if="['quantity','unitPrice'].includes(field)" v-model="row[field]" placeholder="最多两位小数" />
                <el-input v-else v-model="row[field]" type="textarea" :autosize="{minRows:1}" />
              </el-form-item>
            </div>
            <b v-if="key==='budgets'">小计 ¥ {{ money(amount(row)) }}</b>
          </div>
          <el-button v-if="editing" plain type="primary" @click="form[key].push({...section.initial})">添加{{section.title}}</el-button>
          <span v-else-if="!form[key].length">未填</span>
          <div v-if="key==='budgets'" class="total">申请预算合计 ¥ {{total}}</div>
        </el-card>
      </el-form>
      <el-card header="申请附件">
        <p>提交前至少上传一份材料。支持 PDF、JPG、PNG、WebP，单份不超过 5 MB。附件操作即时保存。</p>
        <div v-if="editing" class="bar">
          <el-select v-model="category" style="width:160px"><el-option v-for="c in ['策划书','实施方案','预算说明','其他']" :value="c" :key="c"/></el-select>
          <input v-if="header.id" type="file" accept=".pdf,.jpg,.jpeg,.png,.webp" @change="upload" />
          <span v-else>请先保存草稿再上传。</span>
        </div>
        <div v-for="f in data.snapshot.attachments" :key="f.fileId" class="bar">
          {{f.category}} <el-button link type="primary" @click="download(f)">{{f.name}}</el-button>
          <el-button v-if="editing" link type="danger" @click="remove(f)">移除</el-button>
        </div>
      </el-card>
      <el-card v-if="data.history?.length" header="申请记录">
        <div v-for="h in data.history" :key="h.revision" class="bar">
          #{{h.revision}} · {{time(h.createTime)}} · {{h.operatorName}} · {{h.operation==='SCOPE'?'调整参与要求':actions[h.operation]}} · {{states[h.status]}}
        </div>
      </el-card>
      <el-card v-if="data.task" header="办理当前节点">
        <el-input v-model="opinion" type="textarea" maxlength="1000" show-word-limit placeholder="请填写审批意见或修改要求"/>
        <div class="bar">
          <el-button v-for="(label,key) in decisions" :key="key" :type="key==='APPROVE'?'primary':key==='RETURN'?'warning':'danger'" @click="decide(key)">{{label}}</el-button>
        </div>
      </el-card>
      <div v-if="editing" class="bar footer">
        <strong v-if="data.budgetVisible!==false">预算 ¥ {{total}}</strong>
        <el-button @click="save">保存草稿</el-button>
        <el-button type="primary" @click="transition('submit')">保存并提交</el-button>
      </div>
    </template>
  </div>
</template>
<script setup>
import { cleanPlan } from '../ai/planContent'
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import PageHeader from '@/components/PageHeader.vue'
import { useUserStore } from '@/stores/user'
import { activityOrganizationOptions, pageActivityTypes } from '@/api/activity'
import * as api from '@/api/application'
import * as approval from '@/api/approval'
import VenueNeeds from '@/views/venue/VenueNeeds.vue'


const route = useRoute(), router = useRouter(), store = useUserStore()
const owner = computed(() => store.userInfo.workspace==='OWNER')
const ctx = computed(() => store.organizationContext)
const eligible = computed(() => owner.value && ctx.value?.currentRoles.includes('ACTIVITY_OWNER'))
const currentName = computed(() => ctx.value?.organizations.find(o => o.organizationId === ctx.value.currentOrganizationId)?.orgName)
const states = { DRAFT:'草稿', PENDING_APPROVAL:'待审批', WITHDRAWN:'已撤回', APPROVED:'已通过', RETURNED:'退回修改', REJECTED:'已驳回' }
const nodeStates = {...states,NOT_REQUIRED:"无需审批",WAITING:'未开始',PENDING:'待审批',CANCELLED:'流程结束'}

const globalAdmin = computed(()=>store.userInfo.workspace==='SYSTEM')
const reviewer = computed(()=>globalAdmin.value || ctx.value?.currentRoles.includes('ADMIN'))
const pending = computed(()=>mine.value==='pending')
const filter = ref({}), orgs = ref([]), opinion = ref('')
const decisions = {APPROVE:'同意',RETURN:'退回修改',REJECT:'驳回'}
const actions = { CREATE:'创建', EDIT:'保存草稿', SUBMIT:'提交', WITHDRAW:'撤回', UPLOAD:'上传附件', REMOVE:'移除附件' }
const times = { preparationStart:'筹备开始', preparationEnd:'筹备结束', startTime:'活动开始', endTime:'活动结束', completionTime:'总结完成' }
const plan = { theme:'活动主题', background:'活动背景', purpose:'活动目标', significance:'活动意义', content:'活动内容', format:'活动形式', implementationPlan:'实施步骤', expectedOutcomes:'预期成果', emergencyPlan:'风险及应急措施' }
const sections = {
  schedules:{ title:'时间计划', fields:{name:'阶段',execution:'活动实施阶段',start:'开始',end:'结束',work:'工作内容'}, initial:{execution:false} },
  tasks:{ title:'人员分工', fields:{team:'工作小组',name:'任务',ownerId:'负责人',duties:'职责'} },
  budgets:{ title:'预算明细', fields:{item:'预算项目',quantity:'数量',unit:'单位',unitPrice:'单价（元）',purpose:'用途',remark:'备注'}, initial:{quantity:'1',unit:'项'} }
}
const scopeEditing = ref(false)
async function beginScope() {
  targets.value = await api.participationOptions(header.value.hostOrganizationId)
  scopeEditing.value = true
}
function saveScope() {
  return run(async () => {
    const {forceParticipation,participationScopes} = form.value
    const {id,revision} = header.value
    await api.configureScope(id,revision,{forceParticipation,participationScopes})
    data.value = await api.detail(id)
    form.value = data.value.snapshot.form
    scopeEditing.value = false
    ElMessage.success('参与要求已更新')
  })
}
const targets = ref([])
const scopeLabels = { CLASS:'指定班级', DEPARTMENT:'指定系', COLLEGE:'指定学院', SCHOOL:'全校' }
const scopeKey = s => [s.scopeType,s.organizationId,s.classId].join(':')
const selectedScopes = computed({
  get: () => (form.value.participationScopes || []).map(scopeKey),
  set: ids => { form.value.participationScopes = targets.value.filter(t => ids.includes(scopeKey(t))) }
})
const dateFormat = 'YYYY-MM-DD HH:mm'
const time = v => String(v || '').replace('T',' ').slice(0,19)
const busy = ref(false), opened = ref(false), editing = ref(false), fromAi = ref(false)
const mine = ref(globalAdmin.value ? 'pending' : owner.value), page = ref(1), more = ref(false), status = ref(''), rows = ref([])
const types = ref([]), options = ref([]), people = ref([]), category = ref('策划书')
const data = ref({}), form = ref({}), header = computed(() => data.value.header || {})
function scaled(value) {
  if (!/^\d{1,12}(\.\d{1,2})?$/.test(String(value))) return null
  const [n,d=''] = String(value).split('.')
  return BigInt(n + d.padEnd(2,'0'))
}
function amount(row) {
  const q = scaled(row.quantity), p = scaled(row.unitPrice)
  return !q || p == null ? null : (q*p + 50n)/100n
}
const money = n => n == null ? '待核对' : String(n/100n)+'.'+String(n%100n).padStart(2,'0')
const total = computed(() => {
  const amounts = form.value.budgets.map(amount)
  return amounts.includes(null) ? '待核对' : money(amounts.reduce((a,b)=>a+b,0n))
})
const shownSections = computed(()=> {
  const { budgets, ...rest } = sections
  return data.value.budgetVisible!==false && (form.value.needsFunding || form.value.budgets.length) ? sections : rest
})
const groups = computed(()=>{
  const values = new Map()
  for(const row of form.value.budgets){
    const item = row.item?.trim() || '未命名'
    const value = amount(row)
    if(value!=null) values.set(item,(values.get(item)||0n)+value)
  }
  return Array.from(values)
})
function mark(row) {
  if (!row.execution) return
  form.value.schedules.forEach(s => { s.execution = s === row })
  row.start = form.value.startTime
  row.end = form.value.endTime
}
async function run(fn) {
  if (busy.value) return
  busy.value = true
  try { await fn() } finally { busy.value = false }
}
let listVersion = 0
async function refresh(n) {
  const version = ++listVersion
  if (pending.value) {
    rows.value = []
    const {org,type,dates} = filter.value
    const records = await approval.inbox({org:org||undefined,type:type||undefined,fromDate:dates?.[0],toDate:dates?.[1]})
    if (version===listVersion) rows.value=records
    return
  }
  const result = await api.list({ page:n, mine:mine.value, status:status.value })
  if (version !== listVersion) return
  page.value = n
  rows.value = result.rows
  more.value = result.more
}
async function back() {
  if (editing.value) await ElMessageBox.confirm('离开后未保存的内容将丢失，确定返回？')
  if (route.query.view === 'create' || route.query.applicationId) return router.replace('/applications')
  opened.value = false
  await refresh(page.value)
}
async function search(keyword) {
  const list = await api.owners(form.value.hostOrganizationId, form.value.undertakingOrganizationIds, keyword)
  const known = Object.entries(data.value.snapshot.people || {}).map(([id,realName])=>({id:Number(id),realName}))
  people.value = [...list,...known.filter(p=>!list.some(o=>o.id===p.id))]
}
async function edit() {
  const [orgs,dict] = await Promise.all([activityOrganizationOptions(),pageActivityTypes({pageNum:1,pageSize:100,status:1})])
  options.value = orgs.organizations.filter(o=>o.orgType!=='SCHOOL' && o.id!==form.value.hostOrganizationId)
  types.value = dict.rows
  targets.value = await api.participationOptions(form.value.hostOrganizationId)
  editing.value = true
  await search('')
}
function prefill(input) {
  const p = cleanPlan(input.plan), stages = p.activityProcess
  Object.assign(form.value, {
    title:p.activityName,theme:p.activityName,activityTypeId:input.type,participants:input.count,
    location:p.timeAndLocation.location ?? input.location,background:p.backgroundAndPurpose,
    purpose:input.goal || p.backgroundAndPurpose,content:p.activityDescription,emergencyPlan:p.riskAndEmergencyPlan,
    implementationPlan:stages.map(s=>[s.stage,s.time,s.content].join(' ')).join('\n'),
    schedules:stages.map(s=>({name:s.stage,work:[s.time,s.content].join(' '),execution:false})),
    tasks:(p.staffing || []).map(t=>({team:t.role,name:t.role,duties:t.responsibility})),
    budgets:form.value.budgets.length ? form.value.budgets : p.budgetSuggestions.map(b=>({item:b.item,unit:'项',quantity:'1',unitPrice:String(b.amount ?? ''),
      purpose:b.note,remark:'AI 建议数量：'+(b.quantity === '' ? '待核对' : b.quantity)}))
  })
  fromAi.value = true
}
function open(id,ai,resume=false) {
  return run(async () => {
    opinion.value = ''
    scopeEditing.value = editing.value = fromAi.value = false
    data.value = id ? await api.detail(id) : {snapshot:{attachments:[],people:{}}}
    form.value = id ? data.value.snapshot.form : {
      attendanceMode: 'CHECK_IN_ONLY', forceParticipation: false, participationScopes: [],
      hostOrganizationId:ctx.value.currentOrganizationId,undertakingOrganizationIds:[],venues:[],schedules:[],tasks:[],budgets:[]
    }
    if (ai) prefill(ai)
    form.value.needsFunding ??= form.value.budgets.some(b=>Number(b.unitPrice)>0)
    form.value.fundingMode ??= 'REIMBURSEMENT' 
    if (!id || (resume && data.value.editable)) await edit()
    opened.value = true
  })
}
async function persist() {
  if (form.value.forceParticipation && !selectedScopes.value.length) { ElMessage.warning('请选择强制参与范围'); return null }
  if (form.value.venues?.some(v=>!v.venueId)) { ElMessage.warning('请选择场地或移除空白需求'); return null }
  if (!form.value.title?.trim()) { ElMessage.warning('请输入活动名称'); return null }
  if (total.value==='待核对') { ElMessage.warning('请核对数量和单价'); return null }
  const id = await api.save(header.value.id,header.value.revision,form.value)
  data.value = await api.detail(id)
  fromAi.value = false
  return id
}
function save() {
  run(async () => { if (await persist()) ElMessage.success('草稿已保存') })
}
async function decide(action) {
  if (!opinion.value.trim()) return ElMessage.warning('请填写审批意见')
  const {id,revision} = header.value
  const payload = {version:revision,nodeId:data.value.task,action,opinion:opinion.value.trim()}
  await ElMessageBox.confirm('确认'+decisions[action]+'《'+header.value.title+'》？提交后不可修改本次意见。')
  await run(async () => {
    await approval.decide(id,payload)
    ElMessage.success('已办理')
    await back()
  })
}
async function convert() {
  await ElMessageBox.confirm('生成后不会自动发布。报名时间默认从筹备开始至活动开始，请在草稿中核对。')
  await run(async () => {
    const id = await api.action(header.value.id,header.value.revision,'convert')
    ElMessage.success('已生成活动草稿')
    router.push('/activity/detail/'+id)
  })
}
async function transition(op) {
  if(op!=='submit') await ElMessageBox.confirm('确定撤回这份申请？')
  run(async () => {
    const id = op==='submit' && editing.value ? await persist() : header.value.id
    if (!id) return
    if(op==='submit'){
      const routes=await api.routes(id,header.value.revision)
      await ElMessageBox.confirm(
        '行政审批：'+routes.administration.join(' → ')+'；财务审批：'+routes.finance.join(' → ')+
        '。提交后不可直接修改，是否确认提交？','审批路线预览',{confirmButtonText:'确认提交',cancelButtonText:'返回草稿'})
    }
    await api.action(id,header.value.revision,op)
    data.value = await api.detail(id)
    form.value = data.value.snapshot.form
    editing.value = false
    ElMessage.success(actions[op]+'成功')
  })
}
function upload(event) {
  const file = event.target.files[0]
  event.target.value = ''
  if (!file) return
  run(async () => {
    await api.upload(header.value.id,header.value.revision,category.value,file)
    data.value = await api.detail(header.value.id)
  })
}
async function remove(f) {
  await ElMessageBox.confirm('从申请中移除该附件？')
  run(async () => {
    await api.remove(header.value.id,header.value.revision,f.fileId)
    data.value = await api.detail(header.value.id)
  })
}
async function download(f) {
  const blob = await api.download(header.value.id,f.fileId)
  if (blob.type.includes('json')) return ElMessage.error(JSON.parse(await blob.text()).message)
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = f.name
  a.click()
  setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
onMounted(async () => {
  if (reviewer.value) {
    const [organizations,dict]=await Promise.all([activityOrganizationOptions(),pageActivityTypes({pageNum:1,pageSize:100})])
    orgs.value=organizations.organizations
    types.value=dict.rows
  }
  await refresh(1)

  if (route.query.view === 'create' && eligible.value) return open()
  if (route.query.applicationId) await open(Number(route.query.applicationId))
  if (!route.query.fromAi || !eligible.value) return
  const input = JSON.parse(sessionStorage.getItem('applicationPlan') || 'null')
  sessionStorage.removeItem('applicationPlan')
  router.replace('/applications')
  if (input?.user === store.userInfo.userId && input?.plan) await open(null,input)
})
</script>

<style scoped>
.application { color:#344860; }
.el-card,.el-alert { margin-bottom:16px; }
.grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%,320px),1fr)); gap:0 24px; }
.bar { display:flex; align-items:center; gap:12px; margin:12px 0; flex-wrap:wrap; font-size:14px; }
.entry { border-bottom:1px solid #e4ebf3; margin-bottom:14px; padding-bottom:10px; }
.paragraph { white-space:pre-wrap; overflow-wrap:anywhere; }
.total { font-size:18px; text-align:right; color:#285884; font-weight:600; }
.footer { position:sticky; bottom:0; background:white; padding:16px; justify-content:flex-end; z-index:5; box-shadow:0 -3px 15px #29466512; }
</style>
