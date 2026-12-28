package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xingong.activitymanage.activity.venue.VenueBookingService;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;
import static com.xingong.activitymanage.notice.constant.NoticeType.*;

@Service
public class ParallelApproval {
    private final com.xingong.activitymanage.activity.service.ActivityService activities;
    private final JdbcTemplate sql;
    private final ApplicationMapper apps;
    private final ApprovalMapper flows;
    private final ObjectMapper json;
    private final VenueBookingService bookings;
    private final org.springframework.context.ApplicationEventPublisher events;

    public ParallelApproval(JdbcTemplate sql, ApplicationMapper apps, ApprovalMapper flows,
            ObjectMapper json, VenueBookingService bookings, org.springframework.context.ApplicationEventPublisher events,
            com.xingong.activitymanage.activity.service.ActivityService activities) {
        this.activities=activities;
        this.sql=sql; this.apps=apps; this.flows=flows; this.json=json; this.bookings=bookings; this.events=events;
    }

    private ApplicationService.Snapshot snapshot(long id,int version) {
        try { return json.readValue(apps.snapshot(id,version),ApplicationService.Snapshot.class); }
        catch(Exception ex){throw new IllegalStateException("立项快照读取失败",ex);}
    }

    // 只排除预算字段及预算附件。规则、组织路线或方案变化时重新办理行政审批。
    private ObjectNode administrative(ApplicationService.Snapshot data) {
        ObjectNode node=json.valueToTree(data.form());
        node.remove(List.of("needsFunding","fundingMode","budgets"));
        node.set("materials",json.valueToTree(data.attachments().stream().filter(x->!"预算说明".equals(x.category())).toList()));
        return node;
    }

    boolean prepare(ApplicationMapper.Header h, ApprovalMapper.Definition rule,List<ApprovalMapper.Org> route,boolean preview) {
        var versions=sql.queryForList("""
            SELECT i.application_version FROM activity_application a JOIN activity_approval_instance i
            ON i.application_id=a.id AND i.application_version=a.admin_revision
            WHERE a.id=? AND i.approval_status='APPROVED' AND i.rule_id=? AND i.rule_snapshot=CAST(? AS JSON)
            """,Integer.class,h.id,rule.id(),rule.definition());
        boolean reuse=!versions.isEmpty() && route.stream().map(ApprovalMapper.Org::id).toList().equals(
            sql.queryForList("""
                SELECT n.organization_id FROM activity_approval_node n JOIN activity_approval_instance i ON i.id=n.instance_id
                WHERE i.application_id=? AND i.application_version=? ORDER BY n.node_sequence
                """,Long.class,h.id,versions.get(0)))
            && administrative(snapshot(h.id,versions.get(0))).equals(administrative(snapshot(h.id,h.revision)));
        if(!preview) sql.update("UPDATE activity_application SET admin_revision=? WHERE id=?",reuse?versions.get(0):h.revision,h.id);
        return reuse;
    }

    boolean approvedAdmin(long id) {
        return sql.queryForObject("""
            SELECT COUNT(*) FROM activity_application a JOIN activity_approval_instance i
            ON i.application_id=a.id AND i.application_version=COALESCE(a.admin_revision,a.revision)
            WHERE a.id=? AND i.approval_status='APPROVED'
            """,Integer.class,id)==1;
    }

    public void stopFund(long id) {
        sql.update("""
            UPDATE activity_fund_application f JOIN activity_fund_approval_instance i ON i.fund_id=f.id AND i.version=f.version
            JOIN activity_fund_approval_node n ON n.instance_id=i.id
            SET f.application_status='WITHDRAWN',i.stage='WITHDRAWN',i.finish_time=NOW(),n.stage='CANCELLED'
            WHERE f.source_application_id=? AND f.activity_id IS NULL AND i.stage='PENDING' AND n.stage IN ('WAITING','PENDING')
            """,id);
    }

    // 两个终审入口都先锁同一立项主行。仅在汇合时确认场地。
    @Transactional(propagation=Propagation.MANDATORY)
    public void finish(long id,String result,boolean financial) {
        var h=apps.find(id);
        if(!"PENDING_APPROVAL".equals(h.applicationStatus)) throw new BusinessException("立项已处理");
        ApplicationForm approved=null;
        if("APPROVED".equals(result)){
            if(!approvedAdmin(id)) return;
            var data=snapshot(id,h.revision);
            boolean merged=sql.queryForObject("SELECT admin_revision FROM activity_application WHERE id=?",Integer.class,id)!=null;
            if(merged && data.form().needsFunding() && sql.queryForObject("""
                    SELECT COUNT(*) FROM activity_fund_application WHERE source_application_id=? AND activity_id IS NULL
                    AND application_status='APPROVED'
                    """,Integer.class,id)!=1) return;
            bookings.confirm(h,data.form());
            // v31 以前已提交的申请仍走原手动转换。
            if(merged) approved=data.form();
        } else if(financial) {
            var active=flows.lock(id);
            if(active!=null){
                sql.update("UPDATE activity_approval_node SET node_status='CANCELLED' WHERE instance_id=? AND node_status IN ('PENDING','WAITING')",active.id);
                flows.finish(active.id,"WITHDRAWN");
            }
        } else stopFund(id);
        if(flows.finishApplication(id,h.revision,result)!=1) throw new BusinessException("立项版本已变化");
        if(approved!=null) generate(h,approved);
        String type="APPROVED".equals(result)?APPLICATION_APPROVED:"RETURNED".equals(result)?APPLICATION_RETURNED:APPLICATION_REJECTED;
        String title="APPROVED".equals(result)?"立项已通过":"RETURNED".equals(result)?"立项已退回修改":"立项已驳回";
        if(approved!=null) title="立项已通过，请确认发布活动";
        events.publishEvent(new ApprovalNotification.Message(id,List.of(h.creatorId),type,title,"《"+h.title+"》"+title));
    }

    private void generate(ApplicationMapper.Header h,ApplicationForm form) {
        if(h.activityId!=null) throw new BusinessException("该立项已关联活动");
        if(!java.util.Objects.equals(h.hostOrganizationId,form.hostOrganizationId()))
            throw new BusinessException("主办组织与已审批版本不一致");
        if(form.forceParticipation()){
            var valid=new HashSet<String>();
            for(var target:apps.targets(h.hostOrganizationId,false)) valid.add(target.key());
            if(form.participationScopes().isEmpty() || form.participationScopes().stream().anyMatch(t->!valid.remove(t.key())))
                throw new BusinessException("强制参与范围已失效，请退回修改");
        }
        var dto=ApprovalService.approvedForm(h,form,bookings);
        long activity=activities.createApproved(dto,h.id,h.revision);
        if(flows.linkActivity(h.id,activity)!=1) throw new BusinessException("立项关联发生变化，请刷新");
        if(form.forceParticipation() && apps.publishScopes(activity,form.participationScopes())!=form.participationScopes().size())
            throw new BusinessException("参与范围复制失败");
        if(form.needsFunding() && bind(h.id,activity)!=1) throw new BusinessException("批准预算关联失败");
        bookings.link(h.id,activity,form.venues().size());
    }

    void noFunding(long id){
        sql.update("UPDATE activity_fund_application SET application_status='NOT_REQUIRED' WHERE source_application_id=? AND activity_id IS NULL",id);
    }

    int bind(long id,long activity) {
        return sql.update("UPDATE activity_fund_application SET activity_id=? WHERE source_application_id=? AND activity_id IS NULL AND application_status='APPROVED'",activity,id);
    }

    public Map<String,Object> progress(long id,boolean amounts) {
        var data=new HashMap<String,Object>();
        data.put("adminPassed",approvedAdmin(id));
        var rows=sql.queryForList("""
            SELECT f.application_status FROM activity_fund_application f
            JOIN activity_application a ON a.id=f.source_application_id WHERE a.id=? AND a.admin_revision IS NOT NULL
            """,id);
        if(!rows.isEmpty()){
            var nodes=sql.queryForList("""
                SELECT i.version,n.org_name,n.step_name,n.stage,u.real_name actor,n.opinion,i.stage flowStatus,
                i.decision_amount FROM activity_fund_application f JOIN activity_fund_approval_instance i ON i.fund_id=f.id
                JOIN activity_fund_approval_node n ON n.instance_id=i.id LEFT JOIN sys_user u ON u.id=n.actor_id
                WHERE f.source_application_id=? AND i.kind='INITIAL' ORDER BY i.version DESC,n.seq
                """,id);
            if(!nodes.isEmpty()){
                var first=nodes.get(0);
                data.put("status","NOT_REQUIRED".equals(rows.get(0).get("application_status")) ? "NOT_REQUIRED" : first.get("flowStatus"));
                if(amounts){
                    if("APPROVED".equals(first.get("flowStatus"))) data.put("approved",first.get("decision_amount"));
                    data.put("nodes",nodes);
                }
            }
        }
        return data;
    }
}
