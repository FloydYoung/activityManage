const states={APPROVED:'已通过',PENDING:'审批中',PENDING_APPROVAL:'审批中',RETURNED:'退回补充',REJECTED:'已驳回',WITHDRAWN:'已撤回',CANCELLED:'已取消',DRAFT:'草稿',ADJUSTING:'预算调整中',SETTLED:'已核销'}
export const titles=['活动立项申请','立项与经费审批','活动发布与筹备','活动开展','总结与成果验收','经费报销与结算','综合归档']
export function stages(x){
  const p=x.progress||{}, s=x.activity.status??p.status
  const restricted='仅限授权人员查看', missing='历史未记录'
  const admin=x.approval?.flows?.[0]?.approval_status
  const finance=p.initial_stage||p.funding
  const adminText=states[admin]||(!x.application&&!x.legacy?restricted:'未记录行政审批')
  const financeText=x.noFund?'无需财务审批':states[finance]||'未提供审批进度'
  const routes=[admin,...(x.noFund?[]:[finance])]
  const stopped=['REJECTED','RETURNED','WITHDRAWN','CANCELLED'].find(k=>routes.includes(k))
  const approval=!admin && !x.application && finance?('财务审批 · '+financeText):stopped?states[stopped]:routes.every(v=>v==='APPROVED')?'已完成':
    admin==='APPROVED' && !x.noFund && !finance?'财务审批未记录':admin==='APPROVED' && finance?'等待财务审批':admin && (x.noFund||finance==='APPROVED')?'等待行政审批':
    admin||finance?'处理中':x.legacy?missing:adminText
  const acceptance=p.acceptance||p.latest||x.executionStage
  const accepted=acceptance==='PASSED'
  const summary=({RECTIFY:'退回补充材料',PENDING:'等待成果验收',PASSED:'验收通过'})[acceptance]||
    (s===6?missing:s===5?'活动已取消':s===4?'待提交总结':'等待活动结束')
  const closed=!!p.settled
  const claim=x.noFund?'无需报销':closed?'已结算':p.last_claim?('最近报销 · '+(states[p.last_claim]||p.last_claim)):
    s===6?missing:s===5?'活动已取消':!accepted?'等待总结验收通过':p.funding==='APPROVED'?'待提交报销':financeText
  const archive=x.archive?.created||s===6?'已归档':s===5?'已取消，按取消规则归档':
    x.archiveProgress||(s===4?(accepted?'待核对归档条件':'等待总结验收通过'):'等待活动结束')
  const publish=s===0?(p.generated_activity?'待负责人发布':'活动草稿'):s===1?'等待活动审核':s===5?'活动已取消':
    s===6&&!x.activity.publishedAt&&!x.audit?.some(r=>Number(r.audit_result)===1)?missing:[2,3,4,6].includes(s)?'已发布':restricted
  const values=[x.legacy?'历史活动，未记录立项申请':states[x.application?.application_status]||restricted,
    approval,publish,({0:'等待发布',1:'等待发布',2:'待开始',3:'进行中',4:'已结束',5:'已取消',6:'已归档'})[s]||restricted,
    summary,claim,archive]
  if(!x.basicAccess)for(const i of [0,2,3,6])values[i]=restricted
  if(!x.progress){values[1]=values[5]=restricted;if(!x.executionAccess)values[4]=restricted}
  const current=!x.basicAccess?(x.financeAccess?5:4):s===6?6:s===5?3:
    admin&&approval!=='已完成'?1:s<3?2:s===3?3:!accepted?4:x.noFund||x.archiveProgress==='业务条件已满足，待归档'||closed?6:5
  return {values,current,adminText,financeText}
}
