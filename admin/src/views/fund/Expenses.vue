<template>
<el-card shadow="never">
 <div class="bar"><strong>{{records?'我的报销记录':route.meta.title}}</strong>
 <el-select style="width:420px" filterable v-model="fund" placeholder="选择已批准经费的活动" @change="load">
 <el-option v-for="r in rows" :key="r.id" :value="r.id" :label="r.activity_name+' · '+r.org_name+' · '+r.application_no"/>
 </el-select><el-button @click="load" :disabled="!fund">刷新</el-button>
 <el-tag v-if="data?.closed">财务已结算</el-tag></div>
 <el-empty v-if="!data" description="暂无可选活动，请确认经费已批准"/>
 <template v-else>
 <el-tabs v-model="tab"><el-tab-pane v-for="(v,k) in visibleTabs" :key="k" :label="v" :name="k"/></el-tabs>
 <template v-if="tab==='CLAIM' && data.owner">
  <p>报销申请 · 已申请 {{data.summary.claims}} 元 · 已批准 {{data.summary.confirmed}} 元 · 已核销 {{data.summary.settled}} 元</p>
  <el-alert v-if="!records && !data.closed && data.claimBlock" :closable="false" :title="data.claimBlock"
    :description="data.archived ? '' : '等待活动成果验收，验收通过后可提交报销。可提前登记发票，无需重复申请预算。'"/>
 </template>
 <el-alert v-if="tab==='INVOICE' && data.owner" title="登记发票只保存材料，成果验收通过后请在报销申请中关联发票。" :closable="false"/>
 <template v-if="tab==='CLOSE'">
 <el-alert title="实际支出按已完成采购统计。发票和报销不重复扣预算，未使用拨付按拨付减实际支出计算。报销不含退回及驳回版本。" :closable="false"/>
 <el-descriptions border :column="3"><el-descriptions-item v-for="(name,key) in summary" :key="key" :label="name">{{data.summary[key]}} 元</el-descriptions-item></el-descriptions>
 <el-alert v-if="closing && !data.closed && data.claimBlock && !data.archived" :title="data.claimBlock" :closable="false"/>
 <el-button v-if="closing && data.manager&&!data.closed && (!data.claimBlock||data.archived)" type="primary" @click="open('CLOSE')">正式结算</el-button>
 <p v-for="d in docs" :key="d.id">结算人 {{d.applicant}} · {{d.created}}</p>
 </template>
 <template v-else-if="tab==='SUPPLIER'">
 <el-button v-if="(data.owner||data.manager)&&!data.closed" type="primary" @click="open(tab)">新增供应商</el-button>
 <el-table :data="data.suppliers"><el-table-column v-for="k in fields.SUPPLIER" :key="k" :prop="'profile.'+k" :label="labels[k]"/>
 <el-table-column label="状态"><template #default="{row}">{{row.enabled?'启用':'停用'}}</template></el-table-column>
 <el-table-column v-if="!data.closed"><template #default="{row}"><el-button link @click="open(tab,row)">编辑</el-button></template></el-table-column></el-table>
 </template>
 <template v-else>
 <div class="bar"><el-button type="primary" v-if="route.meta.grant==='OWNER'&&data.owner&&!records&&!data.closed&&(tab!=='CLAIM'||data.claimBlock==='')" @click="open(tab)">{{tab==='CLAIM'?'提交报销':'新增'+tabs[tab]}}</el-button>
 <el-radio-group v-model="filter"><el-radio-button value="all">全部</el-radio-button><el-radio-button value="mine">我的</el-radio-button><el-radio-button v-if="review" value="review">待我审批</el-radio-button></el-radio-group></div>
 <el-table :data="docs" stripe>
 <el-table-column label="编号" prop="id" width="70"/>
 <el-table-column label="名称 / 票号" min-width="150"><template #default="{row}">{{row.form.title||row.form.number}}<small v-if="row.previous_id"> · 重报自 #{{row.previous_id}}</small></template></el-table-column>
 <el-table-column prop="applicant" label="提交人"/><el-table-column prop="created" label="提交时间" width="165"/>
 <el-table-column label="状态" width="130"><template #default="{row}">{{states[row.stage]}}</template></el-table-column>
 <el-table-column prop="requested" label="申请 / 票面"/>
 <el-table-column v-if="tab==='INVOICE'" label="可占用"><template #default="{row}">{{row.stage==='VOIDED'?'—':row.remaining}}</template></el-table-column>
 <template v-else><el-table-column prop="approved" label="批准"/><el-table-column prop="actual" :label="tab==='CLAIM'?'已核销':'实际采购'"/></template>
 <el-table-column label="操作" width="250"><template #default="{row}">
 <el-button link @click="detail=row">详情</el-button>
 <template v-if="!data.closed">
 <el-button v-for="op in actions(row)" :key="op" type="primary" link @click="open(op,row)">{{names[op]||'修改重报'}}</el-button>
 </template></template></el-table-column>
 </el-table>
 </template>
 </template>
</el-card>
<el-drawer :model-value="!!detail" @close="detail=null" title="单据详情" size="min(850px,96vw)">
 <template v-if="detail">
 <p>#{{detail.id}} · {{states[detail.stage]}} · {{detail.applicant}}</p>
 <el-descriptions border :column="2"><el-descriptions-item v-for="k in fields[detail.kind]" :key="k" :label="labels[k]">{{detail.form[k]}}</el-descriptions-item></el-descriptions>
 <p v-if="detail.form.supplier">供应商快照　{{Object.values(detail.form.supplier).join(' / ')}}</p>
 <el-button v-if="detail.file_id" link type="primary" @click="download">下载私有附件</el-button>
 <template v-for="(list,k) in history(detail)" :key="k">
 <template v-if="list.length"><h4>{{k}}</h4><el-table :data="list" size="small">
 <el-table-column v-for="col in Object.keys(list[0]).filter(c=>cols[c]||labels[c])" :key="col" :prop="col" :label="cols[col]||labels[col]" min-width="110">
 <template #default="{row}">{{states[row[col]]||row[col]}}</template></el-table-column>
 </el-table></template></template></template>
</el-drawer>
<el-dialog v-model="visible" :title="names[op]||tabs[op]" width="min(880px,96vw)" destroy-on-close>
 <el-alert v-if="op==='INVOICE'" title="仅录入蓝字发票，数电票不填代码。手工登记，不提供税务验真。" :closable="false"/>
 <el-alert v-if="op==='PAY'" :closable="false" :title="'已拨付 '+data.summary.paid_amount+' 元，已核销 '+data.summary.settled+' 元，拨付未核销 '+data.summary.advanceBalance+' 元。请先核对预拨款，登记核销不会再次拨付。'"/>
 <el-alert v-if="op==='CLOSE'" title="正式结算后将锁定活动经费和全部费用单据，请核对未报销支出及未使用拨付。" :closable="false"/>
 <p v-if="current && op!=='SUPPLIER'">单据 #{{current.id}} · {{current.form.title||current.form.number}} · 申请 {{current.requested}} · 已批准 {{current.approved}} · 已执行 {{current.actual}}</p>
 <el-form label-position="top">
 <div class="grid">
 <el-form-item v-for="k in fields[op]" :key="k" :label="labels[k]">
 <el-date-picker v-if="k==='date'" v-model="form.date" value-format="YYYY-MM-DD"/>
 <el-select v-else-if="k==='type'&&op==='INVOICE'" v-model="form.type"><el-option v-for="t in ['普通','专用','数电']" :key="t" :value="t"/></el-select>
 <el-input v-else v-model="form[k]"/>
 </el-form-item></div>
 <el-switch v-if="op==='SUPPLIER'&&current" v-model="enabled" active-text="启用"/>
 <el-form-item v-if="op==='PURCHASE'" label="供应商"><el-select filterable v-model="form.supplierId"><el-option v-for="s in data.suppliers.filter(s=>s.enabled)" :key="s.id" :value="s.id" :label="s.profile.name"/></el-select></el-form-item>
 <template v-if="['PURCHASE','CLAIM','COMPLETE'].includes(op)">
 <p>{{op==='COMPLETE'?'登记实际单价':op==='CLAIM'?'按明细顺序分配核定和核销金额':'采购明细'}}</p>
 <div v-for="(r,i) in form.items" :key="i" class="bar">
 <template v-if="op==='CLAIM'">
 <el-select v-model="r.invoice" placeholder="发票 / 余额" style="width:210px"><el-option v-for="v in data.docs.filter(d=>['AVAILABLE','PARTIALLY_REIMBURSED'].includes(d.stage))" :key="v.id" :label="v.form.number+' / '+v.remaining" :value="v.id"/></el-select>
 <el-select :model-value="r.purchase?r.purchase+'-'+r.line:null" placeholder="采购明细" style="width:210px" @change="v=>[r.purchase,r.line]=v.split('-').map(Number)">
 <template v-for="p in data.docs.filter(d=>d.stage==='COMPLETED')" :key="p.id"><el-option v-for="(l,j) in p.execution" :key="j" :value="p.id+'-'+(j+1)" :label="'#'+p.id+' '+l.name+' / '+l.amount"/></template></el-select></template>
 <span v-if="op==='COMPLETE'">{{r.name}} × {{r.quantity}}</span>
 <el-input v-for="k in itemFields[op]" :key="k" v-model="r[k]" :placeholder="labels[k]" style="width:110px"/>
 <el-button v-if="op!=='COMPLETE'" link @click="form.items.splice(i,1)">移除</el-button></div>
 <el-button v-if="op!=='COMPLETE'" @click="form.items.push({})">添加明细</el-button>
 </template>
 <el-form-item v-if="tabs[op]&&op!=='SUPPLIER'" :label="op==='CLAIM'?'支付凭证（必传）':op==='INVOICE'?'发票原件（必传）':'附件（选填）'"><input type="file" accept=".pdf,.jpg,.jpeg,.png,.webp" @change="file=$event.target.files[0]"/></el-form-item>
 </el-form>
 <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="busy" @click="save">确认提交</el-button></template>
</el-dialog>
</template>
<script setup>
import {ref,computed,onMounted} from 'vue'
import {useRoute} from 'vue-router'
import {useUserStore} from '@/stores/user'
import {ledger} from '@/api/fund'
import request from '@/utils/request'
import {ElMessage} from 'element-plus'
const route=useRoute(),store=useUserStore()
const rows=ref([]),fund=ref(),data=ref(),tab=ref(route.meta.tab || 'PURCHASE'),filter=ref(route.meta.grant==='FINANCE_APPROVER'?'review':'all'),detail=ref(),current=ref(),busy=ref(false),visible=ref(false),enabled=ref(true),op=ref(''),form=ref({}),file=ref()
const tabs={PURCHASE:'采购申请',INVOICE:'发票管理',CLAIM:'费用报销',CLOSE:'财务结算',SUPPLIER:'供应商'}
const review=route.meta.grant==='FINANCE_APPROVER'
const records=route.meta.nav==='/owner/claim' && route.query.view==='records'
const closing=route.meta.nav==='/finance/close'
const paying=route.meta.nav==='/finance/pay'
const visibleTabs=route.meta.tab ? {
 [route.meta.tab]:route.meta.title,
 ...(['/owner/purchase','/finance/invoice'].includes(route.meta.nav)?{SUPPLIER:'供应商'}:{})
} : tabs
const states={PENDING:'待审批',WAITING:'等待中',APPROVED:'已批准',RETURNED:'已退回',REJECTED:'已驳回',IN_PROGRESS:'执行中',COMPLETED:'已完成',AVAILABLE:'未核销',VOIDED:'已作废',PARTIALLY_REIMBURSED:'部分核销',FULLY_REIMBURSED:'全额核销',SETTLED:'已核销',CANCELLED:'已取消'}
const names={APPROVE:'同意',REJECT:'驳回',RETURN:'退回',PAY:'登记核销',START:'开始执行',COMPLETE:'完成采购',VOID:'作废发票',CLOSE:'正式结算'}
const labels={title:'标题',reason:'用途与说明',name:'名称',contact:'联系人',phone:'联系电话',tax:'税额 / 供应商税号',address:'地址',type:'类别',code:'发票代码',number:'发票号码',seller:'销售方',sellerTax:'销方税号',buyer:'购买方',buyerTax:'购方税号',date:'日期',amount:'金额',voucher:'凭证编号',method:'核销方式',opinion:'审批意见',price:'单价',quantity:'数量',unit:'单位',purpose:'用途',spec:'型号规格'}
const cols={claim_id:'报销单',purchase_id:'采购单',invoice_id:'发票编号',line_no:'行号',requested:'申请金额',reserved:'占用 / 核准',settled:'已核销',org_name:'审批组织',reviewer:'审批人',stage:'状态',handled:'处理时间',paid_date:'核销日期',operator_name:'经办人'}
const fields={SUPPLIER:['name','contact','phone','tax','address','type'],PURCHASE:['title','reason'],CLAIM:['title','reason'],INVOICE:['type','code','number','date','seller','sellerTax','buyer','buyerTax','amount','tax'],PAY:['amount','date','voucher','method'],APPROVE:['amount','opinion'],REJECT:['opinion'],RETURN:['opinion']}
const itemFields={PURCHASE:['name','spec','quantity','unit','price','purpose'],COMPLETE:['price'],CLAIM:['amount','purpose']}
const summary={original_amount:'立项预算',approved_amount:'批准预算',requested_amount:'经费申请',paid_amount:'实际拨付',awaiting_amount:'在途采购预占',estimate:'完成采购预计',purchased:'实际采购支出',invoices:'有效发票',claims:'有效报销申请',pending:'待审核',confirmed:'批准报销',settled:'已核销',unpaid:'批准待核销',available:'预算可用',unused:'未使用拨付',advanceBalance:'拨付未核销',outsideAdvance:'超出拨付的核销额'}
const docs=computed(()=>data.value.docs.filter(d=>d.kind===tab.value&&(!paying||d.stage==='APPROVED')&&(tab.value==='CLOSE'||filter.value==='all'||(filter.value==='review'?d.review:d.creator===(store.userInfo.userId??store.userInfo.id)))))
function actions(d){
 if(records)return []
 const a=review&&d.review?['APPROVE','RETURN','REJECT']:[]
 if(paying&&data.value.manager&&d.kind==='CLAIM'&&d.stage==='APPROVED')a.push('PAY')
 if(route.meta.grant==='OWNER' && data.value.owner){
 if(d.kind==='PURCHASE'&&d.stage==='APPROVED')a.push('START')
 if(d.stage==='IN_PROGRESS')a.push('COMPLETE')
 if(d.stage==='AVAILABLE')a.push('VOID')
 if((d.kind!=='CLAIM'||data.value.claimBlock==='')&&['RETURNED','REJECTED'].includes(d.stage)&&!data.value.docs.some(x=>x.previous_id===d.id))a.push(d.kind)
 }
 return a
}
function history(d){
 return {'申请明细':d.form.items||[],'采购执行':d.execution||[],'审批记录':d.steps,'发票关联':data.value.links.filter(l=>[l.claim_id,l.invoice_id,l.purchase_id].includes(d.id)),'核销记录':data.value.payments.filter(p=>p.doc===d.id)}
}
function open(k,d){
 op.value=k;current.value=d;enabled.value=d?!!d.enabled:true;file.value=null
 form.value=JSON.parse(JSON.stringify(k==='SUPPLIER'?d?.profile||{}:tabs[k]&&d?d.form:k==='COMPLETE'?{items:d.form.items}:k==='APPROVE'?{amount:d.requested}:{items:[{}]}))
 visible.value=true
}
const parse=s=>typeof s==='string'?JSON.parse(s):s
async function load(){
 const id=fund.value
 data.value=null
 const result=await request.get('/expenses/'+id)
 result.docs.forEach(d=>{d.form=parse(d.form);d.execution=parse(d.execution)})
 result.suppliers.forEach(s=>s.profile=parse(s.profile))
 if(fund.value===id)data.value=result
}
async function save(){
 busy.value=true
 try{
 const body=new FormData()
 body.append('data',new Blob([JSON.stringify({version:rows.value.find(r=>r.id===fund.value).version,op:op.value,form:form.value,enabled:enabled.value,doc:current.value?.id,revision:current.value?.revision})],{type:'application/json'}))
 if(file.value)body.append('file',file.value)
 await request.post('/expenses/'+fund.value,body)
 visible.value=false;ElMessage.success('已提交');await load()
 }finally{busy.value=false}
}
async function download(){
 const blob=await request.get('/expenses/'+fund.value+'/files/'+detail.value.file_id,{responseType:'blob'})
 const a=document.createElement('a');a.href=URL.createObjectURL(blob);a.download='附件-'+detail.value.id;a.click()
 setTimeout(()=>URL.revokeObjectURL(a.href),1000)
}
onMounted(async()=>{
 rows.value=(await ledger()).rows.filter(r=>r.activity_id && ['APPROVED','ADJUSTING'].includes(r.application_status))
 fund.value=(route.query.id ? rows.value.find(r=>r.id==route.query.id) : rows.value[0])?.id
 if(fund.value)await load()
 if(route.query.doc){
   const doc=data.value?.docs.find(r=>r.id==route.query.doc)
   if(doc){if(visibleTabs[doc.kind])tab.value=doc.kind;detail.value=doc}
   else ElMessage.warning('该单据不存在或当前组织无权查看')
 }
})
</script>
<style scoped>
.bar{display:flex;gap:10px;flex-wrap:wrap;align-items:center;margin:14px 0}
.grid{display:grid;grid-template-columns:1fr 1fr;gap:0 16px}
.el-descriptions,.el-form,.el-form-item,.el-table{margin:14px 0}
</style>
