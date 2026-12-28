package com.xingong.activitymanage.activity.fund;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import java.time.LocalDateTime;
import static com.xingong.activitymanage.activity.fund.FundService.id;

@Service
public class LifecycleService {
    private final JdbcTemplate db;
    private final com.xingong.activitymanage.activity.service.PreparationService preparation;
    private final ActivityMapper activities;
    private final ActivityOrganizationService owners;
    private final OrganizationPermissionService permissions;
    private final FundService funds;
    private final ExpenseService expenses;
    private final ExecutionService execution;
    private final ObjectMapper json;

    public LifecycleService(JdbcTemplate db,ActivityMapper activities,ActivityOrganizationService owners,
            OrganizationPermissionService permissions,FundService funds,ExpenseService expenses,
            ExecutionService execution,ObjectMapper json,com.xingong.activitymanage.activity.service.PreparationService preparation){
        this.preparation=preparation;
        this.db=db;this.activities=activities;this.owners=owners;this.permissions=permissions;
        this.funds=funds;this.expenses=expenses;this.execution=execution;this.json=json;
    }

    public record Event(LocalDateTime time,String title,String detail){}
    private static void event(List<Event> events,Object time,String title,Object detail){
        if(time==null)return;
        LocalDateTime date=time instanceof java.sql.Timestamp t?t.toLocalDateTime():
                LocalDateTime.parse(time.toString().replace(' ','T'));
        events.add(new Event(date,title,Objects.toString(detail,"")));
    }
    private Map<String,Object> first(String sql,Object... args){
        var rows=db.queryForList(sql,args);
        return rows.isEmpty()?new LinkedHashMap<>():rows.get(0);
    }
    private ObjectNode object(Object value){
        try{return (ObjectNode)json.readTree(value.toString());}
        catch(Exception e){throw new BusinessException("历史版本数据格式异常");}
    }
    @SuppressWarnings("unchecked")
    private static List<Map<String,Object>> rows(Map<String,Object> map,String key){
        return (List<Map<String,Object>>)map.get(key);
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> detail(long key){
        if(SecurityUtils.hasRole("STUDENT"))throw new BusinessException(403,"无权访问内部活动档案");
        var a=activities.selectById(key);
        if(a==null)throw new BusinessException("活动不存在");
        var range=permissions.dataRange();
        boolean owner=owners.isAuthorizedOwner(a);
        var orgs=db.queryForList("""
            SELECT l.organization_id,o.org_name,l.organization_role FROM activity_organization l
            JOIN organization o ON o.id=l.organization_id WHERE l.activity_id=? ORDER BY l.organization_role,l.organization_id
            """,key);
        boolean basic= (range.scope()==Scope.SELF?owner:
                orgs.stream().anyMatch(o->"HOST".equals(o.get("organization_role")) && range.organizationIds().contains(id(o,"organization_id"))));
        boolean internal=SecurityUtils.hasRole("ACTIVITY_OWNER")||permissions.hasCurrentRole("ADMIN");
        boolean canExecute=internal&&execution.canRead(key);
        var fund=first("SELECT id FROM activity_fund_application WHERE activity_id=?",key);
        boolean finance=!fund.isEmpty()&&!funds.ledger(id(fund,"id")).isEmpty();
        if(!basic&&!finance&&!canExecute)throw new BusinessException(403,"当前组织无权访问活动档案");

        var out=new LinkedHashMap<String,Object>();
        var events=new ArrayList<Event>();
        out.put("basicAccess",basic);
        if(basic) out.put("preparation",preparation.summary(a));
        out.put("financeAccess",finance);
        out.put("executionAccess",canExecute);
        if(basic || finance){
            out.put("noFund",fund.isEmpty());
            var progress=first("""
                SELECT a.status,
                  EXISTS(SELECT 1 FROM activity_change_log l WHERE l.activity_id=a.id AND l.change_type='APPLICATION_GENERATED') generated_activity,
                  (SELECT stage FROM activity_execution_record r WHERE r.activity_id=a.id ORDER BY revision DESC LIMIT 1) latest,
                  (SELECT stage FROM activity_execution_record r WHERE r.activity_id=a.id AND r.action IN ('PASS','RETURN','FAIL','ESCALATE','RESUBMIT','SUMMARY') ORDER BY revision DESC LIMIT 1) acceptance,
                  f.application_status funding,
                  (f.application_status='APPROVED' OR COALESCE(f.approved_amount,0)>0) requires_close,
                  (SELECT i.stage FROM activity_fund_approval_instance i WHERE i.fund_id=f.id AND i.kind='INITIAL' ORDER BY i.version DESC LIMIT 1) initial_stage,
                  (SELECT e.stage FROM activity_expense e WHERE e.fund_id=f.id AND e.kind='CLAIM' ORDER BY e.id DESC LIMIT 1) last_claim,
                  EXISTS(SELECT 1 FROM activity_expense e WHERE e.fund_id=f.id AND e.stage IN ('PENDING','APPROVED','IN_PROGRESS')) outstanding,
                  EXISTS(SELECT 1 FROM activity_expense e WHERE e.closed_fund=f.id) settled
                FROM activity a LEFT JOIN activity_fund_application f ON f.activity_id=a.id WHERE a.id=?
                """,key);
            out.put("progress",progress);
            if(basic && a.getStatus()==4){
                boolean pending=List.of("PENDING","ADJUSTING").contains(String.valueOf(progress.get("funding")))
                    || id(progress,"outstanding")!=0;
                boolean unclosed=progress.get("requires_close")!=null && id(progress,"requires_close")!=0 && id(progress,"settled")==0;
                out.put("archiveProgress",!"PASSED".equals(progress.get("latest"))?"等待总结验收通过":
                    pending?"等待在途单据处理":unclosed?"等待财务结算":"业务条件已满足，待归档");
            }
        }
        if(basic){
            out.put("stats",first(com.xingong.activitymanage.activity.service.AttendanceSessionService.SUMMARY_SQL,key));
        }
        // 财务或外部验收节点仅提供其原业务可见的上下文，不以节点权限授予活动管理权。
        if(basic||canExecute){
            var changes=db.queryForList("""
                SELECT c.id,e.created,e.operation,e.opinion,u.real_name,e.snapshot FROM activity_amendment c
                JOIN activity_amendment_event e ON e.amendment_id=c.id JOIN sys_user u ON u.id=e.actor
                WHERE c.activity_id=? AND e.operation<>'SAVE' ORDER BY e.id
                """,key);
            if(!finance) for(var change:changes) {
                if(change.get("snapshot")==null) continue;
                var snapshot=object(change.get("snapshot"));
                for(String field:List.of("original","proposed"))
                    if(snapshot.path(field) instanceof ObjectNode form) form.remove("budget");
                change.put("snapshot",snapshot.toString());
            }
            out.put("amendments",changes);
            var info=first("""
                SELECT a.id,a.activity_name,t.type_name,a.status,a.description,a.start_time,a.end_time,
                  a.location,a.create_time,a.archive_time,a.attendance_mode,a.force_participation,u.real_name creator_name
                FROM activity a LEFT JOIN activity_type t ON t.id=a.type_id
                LEFT JOIN sys_user u ON u.id=a.creator_id WHERE a.id=?
                """,key);
            var publication=first("SELECT create_time FROM activity_change_log WHERE activity_id=? AND change_type='PUBLISH' ORDER BY id DESC LIMIT 1",key);
            if(!publication.isEmpty()){
                info.put("publishedAt",publication.get("create_time"));
                event(events,publication.get("create_time"),"正式发布",null);
            }
            out.put("activity",info);
            out.put("participation",activities.participation(key));
            out.put("participationScopes",activities.targetLabels(List.of(key)));
            out.put("organization",orgs);
            event(events,info.get("create_time"),"正式活动创建",a.getActivityName());
            var audit=db.queryForList("""
                SELECT x.id,x.audit_result,x.reject_reason,x.audit_time,u.real_name auditor
                FROM activity_audit x LEFT JOIN sys_user u ON u.id=x.auditor_id
                WHERE x.activity_id=? ORDER BY x.audit_time,x.id
                """,key);
            out.put("audit",audit);
            for(var r:audit)event(events,r.get("audit_time"),id(r,"audit_result")==1?"活动审核通过":"活动审核驳回",r.get("reject_reason"));
            if(basic){
                var p=first("""
                    SELECT id,application_no,title,creator_id,host_organization_id,revision,application_status,
                    (SELECT real_name FROM sys_user WHERE id=activity_application.creator_id) applicant,
                    create_time,submit_time FROM activity_application WHERE activity_id=?
                    """,key);
                out.put("legacy",p.isEmpty());
                if(!p.isEmpty() && ((range.scope()==Scope.SELF?
                        SecurityUtils.getUserId()==id(p,"creator_id") && permissions.hasCurrentRole("ACTIVITY_OWNER")
                                && Objects.equals(range.currentOrganizationId(),p.get("host_organization_id")):range.organizationIds().contains(id(p,"host_organization_id")))))
                    application(p,finance,out,events);
                venues(key,range.organizationIds(),range.scope()==Scope.SELF&&owners.isAuthorizedOwner(a),out,events);
            }
            if(canExecute)execution(key,out,events);
            if(info.get("archive_time")!=null)event(events,info.get("archive_time"),"活动归档",null);
        }else{
            out.put("activity",Map.of("id",key,"activity_name",a.getActivityName()));
        }
        if(finance){
            financial(id(fund,"id"),out,events);
            out.put("ownerFinance",owner && "OWNER".equals(SecurityUtils.getLoginUser().activeWorkspace));
        }
        events.sort(Comparator.comparing(Event::time));
        out.put("timeline",events);
        return out;
    }

    private void application(Map<String,Object> p,boolean budget,Map<String,Object> out,List<Event> events){
        long app=id(p,"id");
        var history=db.queryForList("""
            SELECT h.revision,h.operation,h.application_status,h.create_time,u.real_name operator_name,h.snapshot
            FROM activity_application_history h LEFT JOIN sys_user u ON u.id=h.operator_id
            WHERE h.application_id=? ORDER BY h.revision DESC
            """,app);
        event(events,p.get("create_time"),"立项创建",p.get("application_no"));
        for(var h:history){
            var snapshot=object(h.remove("snapshot"));
            var form=snapshot.path("form");
            if(form instanceof ObjectNode fields && !budget)fields.remove(List.of("budgets","attachments","totalBudget","budgetAttachments"));
            h.put("form",form);
            h.put("people",snapshot.path("people"));
            h.put("hostName",snapshot.path("hostName"));
            h.put("undertakingNames",snapshot.path("undertakingNames"));
            event(events,h.get("create_time"),"立项版本 V"+h.get("revision"),h.get("operation"));
        }
        p.put("versions",history);
        p.put("budgetVisible",budget);
        if(budget)p.put("files",db.queryForList("""
            SELECT b.file_id,b.category,f.original_name FROM activity_application_attachment b JOIN sys_file f ON f.id=b.file_id
            WHERE b.application_id=? AND b.active=1
            """,app));
        out.put("application",p);
        var flows=db.queryForList("""
            SELECT id,application_version,approval_status,submit_time,finish_time FROM activity_approval_instance
            WHERE application_id=? ORDER BY application_version DESC
            """,app);
        for(var r:flows)event(events,r.get("submit_time"),"立项提交","V"+r.get("application_version"));
        var nodes=db.queryForList("""
            SELECT i.application_version,n.node_sequence,n.node_name,n.organization_name,n.node_status,
              n.process_time,r.approver_name,r.action,r.opinion,r.create_time
            FROM activity_approval_instance i JOIN activity_approval_node n ON n.instance_id=i.id
            LEFT JOIN activity_approval_record r ON r.node_id=n.id WHERE i.application_id=?
            ORDER BY i.application_version DESC,n.node_sequence,r.id
            """,app);
        for(var n:nodes)event(events,n.get("create_time"),"立项审批 · "+n.get("node_name"),n.get("opinion"));
        out.put("approval",Map.of("flows",flows,"nodes",nodes));
    }

    private void venues(long key,Set<Long> orgs,boolean owner,Map<String,Object> out,List<Event> events){
        var bookings=db.queryForList("""
            SELECT b.id,b.booking_no,b.organizer_org_id,b.booking_status,b.start_time,b.end_time,b.confirmation_time,
              b.cancel_time,b.finish_time,v.name venue_name,c.name campus_name
            FROM venue_booking b JOIN venue v ON v.id=b.venue_id JOIN campus c ON c.id=v.campus_id
            WHERE b.activity_id=? ORDER BY b.start_time,b.id
            """,key);
        bookings.removeIf(b->!owner&&!orgs.contains(id(b,"organizer_org_id")));
        if(bookings.isEmpty())return;
        var ids=new HashSet<Long>();
        for(var b:bookings){
            ids.add(id(b,"id"));
            event(events,b.get("confirmation_time"),"场地确认",b.get("venue_name"));
            event(events,b.get("cancel_time"),"预约取消",b.get("venue_name"));
            event(events,b.get("finish_time"),"场地使用结束",b.get("venue_name"));
        }
        var history=db.queryForList("""
            SELECT h.booking_id,h.operation,h.reason,h.create_time,h.snapshot FROM venue_booking_history h
            JOIN venue_booking b ON b.id=h.booking_id WHERE b.activity_id=? ORDER BY h.id
            """,key);
        history.removeIf(h->!ids.contains(id(h,"booking_id")));
        out.put("venue",Map.of("bookings",bookings,"history",history));
    }

    private void financial(long fid,Map<String,Object> out,List<Event> events){
        var f=funds.detail(fid);
        for(var v:rows(f,"versions")){
            event(events,v.get("submit_time"),"INITIAL".equals(v.get("kind"))?"经费申请":"预算调整申请","V"+v.get("version"));
            event(events,v.get("finish_time"),"财务审批结束",v.get("stage"));
            v.remove("rule_snapshot");
        }
        for(var n:rows(f,"nodes"))event(events,n.get("handled_at"),"财务审批 · "+n.get("step_name"),n.get("opinion"));
        for(var p:rows(f,"payments"))event(events,p.get("create_time"),"拨付登记",p.get("amount")+" 元");
        out.put("fund",f);
        out.put("settledAmount",first("SELECT COALESCE(SUM(actual),0) total FROM activity_expense WHERE fund_id=? AND kind='CLAIM'",fid).get("total").toString());
        var e=expenses.documents(fid);
        var names=Map.of("PURCHASE","采购申请","CLAIM","报销申请","INVOICE","发票登记","CLOSE","财务结算");
        for(var d:rows(e,"docs")){
            event(events,d.get("created"),names.get(d.get("kind")),"#"+d.get("id"));
            for(var s:rows(d,"steps"))event(events,s.get("handled"),"单据 #"+d.get("id")+" · "+s.get("title"),s.get("opinion"));
            if("COMPLETED".equals(d.get("stage")))event(events,d.get("updated"),"采购完成","#"+d.get("id"));
        }
        for(var p:rows(e,"payments"))event(events,p.get("created"),"报销核销登记",p.get("amount")+" 元");
        for(var pair:Map.of("procurement","PURCHASE","invoices","INVOICE","reimbursement","CLAIM","settlement","CLOSE").entrySet())
            out.put(pair.getKey(),rows(e,"docs").stream().filter(d->pair.getValue().equals(d.get("kind"))).toList());
        out.put("invoiceLinks",e.get("links"));
        out.put("payments",e.get("payments"));
    }

    private void execution(long key,Map<String,Object> out,List<Event> events){
        // 不透传 payload.snapshot 或 archive.snapshot，二者都可能包含财务数据。
        var history=db.queryForList("""
            SELECT r.id,r.action,r.stage,r.revision,r.deadline,r.created,r.file_id,f.original_name,
              u.real_name operator_name,o.org_name next_org,JSON_EXTRACT(r.payload,'$.form') form,
              JSON_UNQUOTE(JSON_EXTRACT(r.payload,'$.reviewedOrg')) reviewed_org
            FROM activity_execution_record r LEFT JOIN sys_user u ON u.id=r.actor
            LEFT JOIN organization o ON o.id=r.reviewer_org LEFT JOIN sys_file f ON f.id=r.file_id
            WHERE r.activity_id=? ORDER BY r.revision DESC
            """,key);
        var labels=Map.of("EXECUTE","执行记录","SUMMARY","总结提交","RESUBMIT","补充材料后重新提交","PASS","验收通过",
                "RETURN","退回补充材料","FAIL","验收不通过","ESCALATE","提交复核","CORRECTION","归档更正");
        var records=new ArrayList<Map<String,Object>>();
        var reviews=new ArrayList<Map<String,Object>>();
        var corrections=new ArrayList<Map<String,Object>>();
        for(var r:history){
            String action=r.get("action").toString();
            r.put("label",labels.getOrDefault(action,action));
            var form=object(r.get("form"));
            form.retain("start","end","location","count","leader","content","difference","problem","solution","completion",
                "organization","outcomes","effect","improvement","phase","remark","opinion","assignee","deadline","rectification","reason");
            r.put("form",form);
            event(events,r.get("created"),r.get("label").toString(),r.get("operator_name"));
            if(action.equals("CORRECTION"))corrections.add(r);
            else if(Set.of("EXECUTE","SUMMARY").contains(action))records.add(r);
            else reviews.add(r);
        }
        out.put("execution",records);out.put("acceptance",reviews);
        out.put("executionRecorded",!history.isEmpty());
        if(!history.isEmpty())out.put("executionStage",history.get(0).get("stage"));
        out.put("results",db.queryForList("""
            SELECT r.file_id,r.create_time,s.original_name FROM activity_result r JOIN sys_file s ON s.id=r.file_id WHERE r.activity_id=?
            """,key));
        var archive=first("""
            SELECT ar.created,u.real_name operator_name FROM activity_archive ar LEFT JOIN sys_user u ON u.id=ar.operator_id
            WHERE ar.activity_id=?
            """,key);
        if(!archive.isEmpty()||!corrections.isEmpty()){
            archive.put("corrections",corrections);
            out.put("archive",archive);
        }
        var analysis=first("SELECT analysis,generated_at FROM activity_feedback_snapshot WHERE activity_id=?",key);
        if(!analysis.isEmpty())out.put("feedback",analysis);
    }
}
