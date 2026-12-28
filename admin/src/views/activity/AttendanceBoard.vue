<script setup>
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import QRCode from 'qrcode'
import { getActivityDetail } from '@/api/activity'
import { attendanceBoard } from '@/api/attendance'
import { statusName } from '@/constants/activity'
import AttendanceRoster from './AttendanceRoster.vue'

const router = useRouter()
const id = router.currentRoute.value.params.id
const api = attendanceBoard(id)
const activity = ref(), board = ref(), stats = ref({}), tab = ref('roster'), revision = ref(0)
const error = ref(''), loading = ref(false), busy = ref(false)
const dual = computed(() => stats.value.attendanceMode === 'CHECK_IN_OUT')
const mode = computed(() => dual.value ? '签到及签退' : '单次签到')
const label = kind => kind === 'CHECK_OUT' ? '签退' : '签到'
const minute = s => s ? s.replace('T',' ').slice(0,16) : '—'
// 服务端返回同一时区的墙上时间，按统一基准比较，避免客户端时区影响。
const epoch = s => Date.parse(s.replace(' ','T').replace(/(\.\d+)?$/, '')+'Z')
const minuteAt = n => minute(new Date(n).toISOString())
const counts = computed(() => [
  ['registered','有效报名'],['signed','已签到'],['unsigned','未签到'],['completed','有效参与'],
  ...(dual.value ? [['checkedOut','已签退'],['waitingCheckout','等待签退'],['missingCheckout','未签退']] : []),
  ['scanned','扫码签到'],['manual','手动补签']
])
const rates = computed(() => [['rate','签到率'],...(dual.value ? [['checkoutRate','签退率']] : []),['completionRate','有效参与率']])
const clock = ref(performance.now()), offset = ref(0), until = ref(0), qrUntil = ref(0)
const now = computed(() => clock.value + offset.value)
const seconds = end => Math.max(0, Math.ceil((end-clock.value)/1000))
const remaining = computed(() => seconds(until.value))
const timer = computed(() => [Math.floor(remaining.value/60), remaining.value%60].map(n=>String(n).padStart(2,'0')).join(':'))
const active = computed(() => remaining.value && !error.value ? board.value?.sessions.find(s=>s.state==='OPEN') : null)
const atLimit = computed(() => active.value && (active.value.ends_at && epoch(active.value.ends_at)) >= windowFor(active.value.kind)[1])
const out = computed(() => active.value?.kind==='CHECK_OUT')
const current = computed(() => out.value ? stats.value.checkedOut : stats.value.signed)
const expected = computed(() => out.value ? stats.value.signed : stats.value.registered)
const color = computed(() => out.value ? '#00795d' : '#1456bb')
const writable = computed(() => [2,3,4].includes(board.value?.status))
const canSign = computed(() => writable.value && now.value >= epoch(board.value.start))
const canLeave = computed(() => writable.value && now.value >= epoch(board.value.end)-1800000)
function windowFor(kind) {
  const end = epoch(board.value.end)
  return kind==='CHECK_IN' ? [epoch(board.value.start)-1800000,end] : [end-1800000,end+1800000]
}
function reason(kind) {
  if (!writable.value) return '当前活动状态不允许发起场次'
  if (board.value.sessions.some(s=>s.kind===kind || s.kind==='CHECK_OUT')) return '本场已办理，不能重复发起'
  const [from,to] = windowFor(kind)
  if (now.value<from) return minuteAt(from)+' 起开放'
  if (now.value>=to || (kind==='CHECK_IN' && board.value.status===4)) return '开放时间已结束'
  return ''
}

const qr = ref(''), qrError = ref(false), screen = ref(false), panel = ref()
let ticker, generation=0, sequence=0, issuing=false, disposed=false, paused=false, nextPoll=Infinity
function clearCode() {
  generation++
  issuing=false
  qr.value=''
  qrUntil.value=0
  qrError.value=false
}
async function issue() {
  if (!active.value || paused || disposed || issuing || qr.value) return
  const serial=++generation, start=performance.now(), s=active.value
  issuing=true
  qrError.value=false
  try {
    const ticket=await api.issue(s.id)
    if (serial!==generation) return
    const image=await QRCode.toDataURL(ticket.credential,{width:1024,margin:4,errorCorrectionLevel:'M'})
    if (serial!==generation || active.value?.id!==s.id) return
    qrUntil.value=start+ticket.expiresInMillis
    if (qrUntil.value<=performance.now() || until.value<=performance.now()) throw Error()
    qr.value=image
  } catch {
    if (serial===generation) qrError.value=true
  } finally {
    if (serial===generation) issuing=false
  }
}
function tick() {
  clock.value=performance.now()
  if (paused || disposed) return
  if (until.value!==0 && !remaining.value) {
    dialog.value=false
    until.value=0
    clearCode()
    nextPoll=clock.value
  }
  if (clock.value>=nextPoll && !loading.value && !busy.value) refresh()
  if (qr.value && clock.value>=qrUntil.value) clearCode()
  if (!loading.value && !busy.value && !qrError.value) issue()
}
async function refresh() {
  if (disposed || paused) return
  const serial=++sequence, start=performance.now()
  loading.value=true
  nextPoll=Infinity
  try {
    const [data, totals, info]=await Promise.all([api.overview(),api.stats(),activity.value || getActivityDetail(id)])
    if (serial!==sequence) return
    const session=data.sessions.find(s=>s.state==='OPEN')
    if (!session || active.value?.id!==session.id || ![2,3,4].includes(data.status)) clearCode()
    if (dialog.value && target !== session?.id) dialog.value=false
    activity.value=info
    stats.value=totals
    board.value=data
    error.value=''
    clock.value=performance.now()
    offset.value=epoch(data.now)-clock.value
    until.value=session && writable.value ? start+Number(session.remaining) : 0
    if (session && writable.value) nextPoll=clock.value+5000
    revision.value++
    if (!qrError.value) issue()
  } catch (e) {
    if (serial!==sequence) return
    clearCode()
    until.value=0
    error.value=e.message || '签到数据加载失败'
  } finally {
    if (serial===sequence) loading.value=false
  }
}
const dialog=ref(false), operation=ref(''), kind=ref(''), preset=ref(10), custom=ref(10)
let target
function configure(op,type=active.value?.kind) {
  operation.value=op
  kind.value=type
  target=active.value?.id
  preset.value=10
  dialog.value=true
}
async function confirm() {
  if (busy.value) return
  const op=operation.value, minutes=preset.value || custom.value
  if (target!==active.value?.id || (op==='发起' && reason(kind.value))) {
    dialog.value=false
    ElMessage.warning('场次已变化，请重新确认')
    return
  }
  busy.value=true
  try {
    if (op==='发起') await api.start(kind.value,minutes)
    else if (op==='延长') await api.extend(target,minutes)
    else {
      clearCode()
      await api.close(target)
      until.value=0
    }
    dialog.value=false
    ElMessage.success(label(kind.value)+'场次已'+op)
  } catch { dialog.value=false }
  finally { await refresh(); busy.value=false }
}
async function enter() {
  screen.value=true
  await nextTick()
  try { await panel.value?.requestFullscreen?.() } catch { /* fixed overlay remains */ }
}
function leave() {
  if (document.fullscreenElement && document.fullscreenElement===panel.value) document.exitFullscreen().catch(()=>{})
  screen.value=false
}
function fullscreenChange() { if (!document.fullscreenElement) leave() }
function escape(e) { if (e.key==='Escape' && !dialog.value) leave() }
function suspend() {
  paused=true
  sequence++
  clearCode()
  clearInterval(ticker)
  dialog.value=false
}
function visibility() {
  suspend()
  if (!document.hidden && !disposed) {
    paused=false
    ticker=setInterval(tick,250)
    refresh()
  }
}
function storage(e) { if (e.key==='token' || !e.key) { suspend(); location.reload() } }
function denied() {
  suspend()
  leave()
  loading.value=false
  until.value=0
  error.value='工作空间权限已变化，请返回活动列表'
}
const events=[[document,'visibilitychange',visibility],[document,'fullscreenchange',fullscreenChange],
  [window,'keydown',escape],[window,'storage',storage],[window,'workspace-denied',denied],
  [window,'pagehide',suspend],[window,'pageshow',visibility]]
onMounted(()=>{ events.forEach(([el,event,fn])=>el.addEventListener(event,fn)); visibility() })
onBeforeUnmount(()=>{
  disposed=true
  suspend()
  leave()
  events.forEach(([el,event,fn])=>el.removeEventListener(event,fn))
})
watch(screen,enabled=>{ if (!enabled) dialog.value=false })
</script>

<template>
  <main class="attendance">
    <header class="line">
      <el-button @click="router.push('/activity/detail/'+id)">返回活动详情</el-button>
      <h2>签到管理</h2>
      <el-button :loading="loading" @click="refresh">刷新数据</el-button>
    </header>
    <el-alert v-if="error" type="error" :title="error" :closable="false"><el-button @click="visibility">重新加载</el-button></el-alert>
    <el-skeleton v-else-if="!board" :rows="6" animated/>
    <template v-else>
      <el-card shadow="never">
        <div class="line"><h2>{{ activity.activityName }}</h2><el-tag>{{statusName(board.status)}}</el-tag><el-tag type="info">{{mode}}</el-tag></div>
        <div class="line meta"><span>{{activity.hostOrganizationName || '主办组织未记录'}} · {{activity.creatorName}}</span>
          <span>{{activity.location}}</span><span>{{minute(board.start)}} — {{minute(board.end)}}</span></div>
        <div class="metrics"><div v-for="[key,text] in counts" :key="key">{{text}}<strong>{{stats[key]}}</strong></div></div>
        <div class="rates"><div v-for="[key,text] in rates" :key="key">{{text}}<el-progress :percentage="Number(stats[key]||0)" :stroke-width="9"/></div></div>
      </el-card>
      <el-card v-if="!active" shadow="never">
        <div class="line"><b>{{board.sessions.length?'场次已结束':'暂无开放场次'}}</b>
          <span v-for="type in dual ? ['CHECK_IN','CHECK_OUT'] : ['CHECK_IN']" :key="type">
            <el-button :type="type==='CHECK_IN'?'primary':'success'" :disabled="!!reason(type)||busy" @click="configure('发起',type)">发起{{label(type)}}</el-button>
            <small>{{reason(type)}}</small>
          </span>
        </div>
      </el-card>
      <el-card shadow="never">
        <el-tabs v-model="tab">
          <el-tab-pane label="学生签到名单" name="roster"/>
          <el-tab-pane label="场次历史" name="sessions"/>
          <el-tab-pane label="补签及撤销记录" name="operations"/>
        </el-tabs>
        <el-table v-if="tab==='sessions'" :data="board.sessions" empty-text="尚未发起场次">
          <el-table-column label="类型"><template #default="{row}">{{label(row.kind)}}</template></el-table-column>
          <el-table-column prop="initiator" label="发起人"/>
          <el-table-column v-for="[key,title] in [['starts_at','发起时间'],['ends_at','计划结束'],['closed_at','实际结束']]" :key="key" :label="title" min-width="155">
            <template #default="{row}">{{minute(row[key] || (key==='closed_at' && row.state==='EXPIRED' ? row.ends_at : null))}}</template>
          </el-table-column>
          <el-table-column label="状态"><template #default="{row}">{{({OPEN:'进行中',EXPIRED:'已到期',CLOSED:'提前结束'})[row.state]}}</template></el-table-column>
          <el-table-column prop="scans" label="扫码人数"/>
        </el-table>
        <AttendanceRoster v-show="tab!=='sessions'" :api="api" :tab="tab" :revision="revision" :dual="dual" :activity="activity" :writable="writable" :can-sign="canSign" :can-leave="canLeave" :late="now>=epoch(board.end)+1800000 || board.status===6 || board.sessions.some(s=>s.kind==='CHECK_OUT' && s.state!=='OPEN')"  @refresh="refresh"/>
      </el-card>
    </template>
    <Teleport to="body" :disabled="!screen">
      <section v-if="active || screen" ref="panel" class="projection" :class="{screen}" :style="{'--accent':color}">
        <header v-if="screen" class="line"><img width="42" src="/assets/branding/campus-activities.svg" alt="">高校学生活动管理系统
          <el-button style="margin-left:auto" @click="leave">退出全屏</el-button></header>
        <div v-if="active" class="stage">
          <div class="code">
            <img v-if="qr && seconds(qrUntil)" :src="qr" alt="动态二维码"/>
            <el-button v-else-if="qrError" @click="issue">二维码加载失败 · 重新加载</el-button>
            <span v-else>正在更新二维码…</span>
          </div>
          <div class="summary">
            <strong>{{label(active.kind)}}进行中</strong>
            <h2>{{activity.activityName}}</h2>
            <p>请使用小程序扫描二维码完成{{label(active.kind)}}</p>
            <p>二维码刷新 <b>{{seconds(qrUntil)}} 秒</b>　场次剩余 <b>{{timer}}</b></p>
            <div class="number">{{current}} <small>/ {{expected}} 人已{{label(active.kind)}}</small></div>
            <el-progress :percentage="Number(out?stats.checkoutRate:stats.rate)" :stroke-width="screen?18:10" :color="color"/>
            <div class="line">
              <el-button v-if="!screen" type="primary" @click="enter">全屏展示</el-button>
              <el-button :disabled="busy || !!atLimit" @click="configure('延长')">{{atLimit?'已达时间上限':'延长时间'}}</el-button>
              <el-button :disabled="busy" type="danger" plain @click="configure('结束')">结束{{label(active.kind)}}</el-button>
            </div>
          </div>
        </div>
        <div v-else class="finish">{{error || '本场次已结束'}} <el-button v-if="error" @click="visibility">重新加载</el-button></div>
      </section>
    </Teleport>
    <el-dialog v-if="board" v-model="dialog" :append-to="screen && panel ? panel : 'body'" :title="operation+label(kind)" width="min(460px,94vw)" :close-on-click-modal="false">
      <b>{{activity?.activityName}}</b>
      <p>{{mode}} · 有效报名 {{stats.registered}} 人</p>
      <p v-if="operation==='结束'">确认提前结束{{label(kind)}}？当前二维码将立即失效，本场不可重新发起。</p>
      <template v-else>
        <p>允许时段 {{windowFor(kind).map(minuteAt).join(' 至 ')}}</p>
        <p>时长（分钟，超过允许时段将自动截短）</p>
        <el-radio-group v-model="preset"><el-radio-button v-for="m in [5,10,15,0]" :key="m" :value="m">{{m||'自定义'}}</el-radio-button></el-radio-group>
        <p v-if="!preset"><el-input-number v-model="custom" :min="1" :max="60" :precision="0"/> 分钟</p>
      </template>
      <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="busy" :disabled="!preset&&!custom" @click="confirm">确认{{operation}}{{label(kind)}}</el-button></template>
    </el-dialog>
  </main>
</template>
<style scoped>
.attendance {display:flex;flex-direction:column;gap:16px;color:#163354}
.line,.rates {display:flex;align-items:center;gap:14px;flex-wrap:wrap}
.line :deep(.el-button+.el-button){margin-left:0}
h2 {margin:0;overflow-wrap:anywhere}
.meta,small {color:#58718b;margin:8px 0}
.metrics {display:grid;grid-template-columns:repeat(auto-fit,minmax(96px,1fr));gap:8px;margin:16px 0}
.metrics div {background:#f1f6fc;border-radius:10px;padding:12px;color:#45607c;font-size:14px}
.metrics strong {display:block;color:#164779;font-size:26px;margin-top:6px}
.rates>div {flex:1;min-width:170px;font-size:14px}
.rates :deep(.el-progress){margin-top:8px}
.attendance>.el-card:last-of-type {order:2}
.projection {border:1px solid #d9e5f2;background:#fff;border-radius:14px;padding:18px;color:#102b45}
.stage {display:flex;align-items:center;justify-content:center;gap:4vw}
.code {background:white;width:240px;aspect-ratio:1;display:grid;place-items:center;flex:none}
.code img {width:100%;display:block;image-rendering:pixelated}
.summary {max-width:62%;min-width:0}
.summary strong,.summary b,.number {color:var(--accent);font-variant-numeric:tabular-nums}
.summary h2 {margin:.35em 0;font-size:1.28em}
.summary p {margin:.6em 0}
.summary .line {margin-top:18px}
.number {font-size:2em;font-weight:700}
.number small {font-size:.55em}
.screen {box-sizing:border-box;position:fixed;inset:0;z-index:3000;background:#f4f8fd;background:color-mix(in srgb,var(--accent) 5%,white);border:0;border-radius:0;overflow:auto;padding:3vh 4vw;display:flex;flex-direction:column}
.screen header {font-size:clamp(18px,1.6vw,32px);font-weight:600}
.screen .stage {flex:1;font-size:clamp(18px,1.65vw,36px)}
.screen .code {width:min(44vw,76vh);border-radius:20px}
.screen .summary {width:43vw}
.screen strong {font-size:2em}
.screen .number {font-size:2.5em}
.screen h2 {max-height:4.5em;overflow:auto;line-height:1.45}
.screen :deep(.el-button){font-size:clamp(16px,1.2vw,24px);height:auto;padding:.72em 1em}
.screen :deep(.el-progress__text){font-size:1em!important}
.finish {margin:auto;font-size:2rem}
@media(max-width:850px){
.stage {flex-direction:column}
.summary,.screen .summary {width:100%;max-width:100%}
.screen .code {width:min(78vw,46vh)}
}
</style>
