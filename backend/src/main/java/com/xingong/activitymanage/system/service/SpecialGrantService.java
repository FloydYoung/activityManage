package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.notice.service.NoticeService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.scheduling.annotation.Scheduled;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SpecialGrantService {
    private final JdbcTemplate db;
    private final OrganizationPermissionService permissions;
    private final NoticeService notices;
    public SpecialGrantService(JdbcTemplate db,OrganizationPermissionService permissions,NoticeService notices){
        this.db=db;this.permissions=permissions;this.notices=notices;
    }
    public record Request(String kind,long target,long recipient,LocalDateTime starts,LocalDateTime ends,String reason){}
    private static final String MEMBERS="""
        SELECT u.id FROM sys_user u JOIN sys_user_organization m ON m.user_id=u.id AND m.status=1
        JOIN org_builtin_assignment r ON r.organization_id=m.organization_id AND r.user_id=u.id AND r.status=1 AND (r.expires_at IS NULL OR r.expires_at>NOW())
        JOIN builtin_org_role s ON s.id=r.role_id AND s.role_code='ADMIN'
        JOIN organization o ON o.id=m.organization_id AND o.status=1
        WHERE u.status=1 AND m.organization_id=? AND NOT EXISTS(SELECT 1 FROM global_builtin_assignment ur
        JOIN builtin_global_role sr ON sr.id=ur.role_id WHERE ur.user_id=u.id AND sr.role_code='STUDENT')
        """;
    private static final String TARGETS="""
        SELECT 'ACTIVITY' category,a.id target,a.activity_name title,h.organization_id issuer,a.id activity
        FROM activity a JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        WHERE a.status IN (2,3,4)
        UNION ALL SELECT 'APPROVAL_HANDLE',n.id,CONCAT(p.title,' · ',n.node_name),n.organization_id,NULL
        FROM activity_approval_node n JOIN activity_approval_instance i ON i.id=n.instance_id
        JOIN activity_application p ON p.id=i.application_id AND p.revision=i.application_version
        WHERE n.node_sequence=i.current_step AND n.node_status='PENDING'
        AND i.approval_status='PENDING_APPROVAL' AND p.application_status='PENDING_APPROVAL'
        UNION ALL SELECT 'ACCEPTANCE_HANDLE',e.id,CONCAT(a.activity_name,' · 验收 V',e.revision),e.reviewer_org,a.id
        FROM activity_execution_record e JOIN activity a ON a.id=e.activity_id AND a.status=4
        WHERE e.stage='PENDING' AND NOT EXISTS(SELECT 1 FROM activity_execution_record x
        WHERE x.activity_id=e.activity_id AND x.revision>e.revision)
        """;
    private static void check(boolean ok,String text){if(!ok)throw new BusinessException(text);}
    private static void deny(){throw new BusinessException(403,"无有效专项授权或工作组织不匹配");}
    private static long uid(){return SecurityUtils.getUserId();}
    private static boolean global(){return SecurityUtils.hasRole("ADMIN");}
    private static void system(){if(!global())deny();}
    private long recipient(){
        Long org=permissions.current().currentOrganizationId();
        if(!permissions.hasCurrentRole("ADMIN")||org==null||db.queryForList(MEMBERS+" AND u.id=?",Long.class,org,uid()).isEmpty())deny();
        return org;
    }
    public Object options(){
        system();
        return Map.of("targets",db.queryForList("SELECT t.*,o.org_name FROM ("+TARGETS+") t JOIN organization o ON o.id=t.issuer AND o.status=1"),
            "organizations",db.queryForList("SELECT id,org_name FROM organization WHERE status=1"));
    }
    public List<Map<String,Object>> list(Long activity){
        long org=global()?0:recipient();
        return db.queryForList("""
            SELECT g.*,s.org_name issuerName,d.org_name recipientName,COALESCE(a.activity_name,p.title) title,
             n.node_name nodeName,i.application_id applicationId,COALESCE(g.activity_id,p.activity_id) relatedActivity,u.real_name issuerUser,v.real_name revokedUser,
             CASE WHEN g.revoked IS NOT NULL THEN '已撤销' WHEN g.ends<=NOW() THEN '已到期'
             WHEN g.starts>NOW() THEN '未生效' WHEN live.id IS NULL THEN '业务失效' ELSE '有效' END state
            FROM special_grant g JOIN organization s ON s.id=g.issuer_org JOIN organization d ON d.id=g.recipient_org
            JOIN sys_user u ON u.id=g.issued_by LEFT JOIN sys_user v ON v.id=g.revoked_by
            LEFT JOIN activity a ON a.id=g.activity_id LEFT JOIN activity_approval_node n ON n.id=g.approval_node
            LEFT JOIN activity_approval_instance i ON i.id=n.instance_id LEFT JOIN activity_application p ON p.id=i.application_id
            LEFT JOIN special_grant_active live ON live.id=g.id
            WHERE (?=0 OR (g.recipient_org=? AND live.id IS NOT NULL) OR g.issuer_org=?)
              AND (? IS NULL OR COALESCE(g.activity_id,p.activity_id)=?)
            ORDER BY g.id DESC
            """,org,org,org,activity,activity);
    }
    private void log(long id,String action){
        db.update("INSERT INTO special_grant_log(grant_id,actor,operation,starts,ends) SELECT id,?,?,starts,ends FROM special_grant WHERE id=?",uid(),action,id);
    }
    private void notifyOrg(long id,long org,String title){
        var people=db.queryForList(MEMBERS,Long.class,org);
        if(!people.isEmpty())notices.sendAfterCommit(people,"SPECIAL_GRANT",title,"专项授权 #"+id+"，请在专项授权中心查看。","SPECIAL_GRANT",id);
    }
    private void period(Request r){
        check(r.starts()!=null&&r.ends()!=null&&r.starts().isBefore(r.ends())&&r.ends().isAfter(LocalDateTime.now()),"请填写有效授权时段");
    }
    @Transactional
    public void create(Request r){
        system();period(r);
        check(r.reason()!=null&&!r.reason().isBlank()&&r.reason().length()<=500,"请填写授权原因（最多500字）");
        String category=switch(r.kind()){
            case "APPROVAL_HANDLE","ACCEPTANCE_HANDLE" -> r.kind();
            case "ACTIVITY_VIEW","ACTIVITY_COLLABORATE","EXECUTION_MANAGE" -> "ACTIVITY";
            default -> throw new BusinessException("无效专项类型");
        };
        var people=db.queryForList(MEMBERS+" FOR UPDATE",Long.class,r.recipient());
        check(!people.isEmpty(),"接收组织没有有效管理员");
        var targets=db.queryForList("SELECT t.* FROM ("+TARGETS+") t JOIN organization o ON o.id=t.issuer AND o.status=1 WHERE category=? AND target=?",category,r.target());
        check(targets.size()==1,"业务已变化或无有效授权组织");
        var t=targets.get(0);
        long issuer=((Number)t.get("issuer")).longValue();
        check(issuer!=r.recipient(),"请选择其他组织");
        if("ACTIVITY_COLLABORATE".equals(r.kind()))check(!db.queryForList("SELECT id FROM activity_organization WHERE activity_id=? AND organization_id=? AND organization_role='UNDERTAKING'",r.target(),r.recipient()).isEmpty(),"仅可选择联合承办组织");
        Object node="APPROVAL_HANDLE".equals(category)?r.target():null;
        Object record="ACCEPTANCE_HANDLE".equals(category)?r.target():null;
        check(db.queryForList("""
            SELECT id FROM special_grant WHERE recipient_org=? AND kind=? AND activity_id<=>?
            AND approval_node<=>? AND acceptance_record<=>? AND revoked IS NULL AND starts<? AND ends>? FOR UPDATE
            """,r.recipient(),r.kind(),t.get("activity"),node,record,r.ends(),r.starts()).isEmpty(),"该业务已有重叠授权");
        db.update("""
            INSERT INTO special_grant(issuer_org,recipient_org,kind,activity_id,approval_node,acceptance_record,starts,ends,reason,issued_by)
            VALUES(?,?,?,?,?,?,?,?,?,?)
            """,issuer,r.recipient(),r.kind(),t.get("activity"),node,record,r.starts(),r.ends(),r.reason(),uid());
        long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        log(id,"签发");notifyOrg(id,r.recipient(),"收到跨组织专项授权");
    }
    @Transactional
    public void change(long id,Request period){
        system();
        var rows=db.queryForList("SELECT recipient_org FROM special_grant WHERE id=? AND revoked IS NULL AND ends>NOW() FOR UPDATE",Long.class,id);
        check(!rows.isEmpty(),"授权已失效");
        if(period==null){
            db.update("UPDATE special_grant SET revoked=NOW(),revoked_by=? WHERE id=?",uid(),id);
            log(id,"撤销");notifyOrg(id,rows.get(0),"专项授权已撤销");
        }else{
            period(period);
            check(db.queryForList("SELECT id FROM special_grant_log WHERE grant_id=? AND operation NOT IN ('签发','调整期限') FOR UPDATE",id).isEmpty(),"已使用的授权只能撤销后重新签发");
            check(db.queryForList("""
                SELECT x.id FROM special_grant x JOIN special_grant g ON g.id=? AND x.id<>g.id
                AND x.recipient_org=g.recipient_org AND x.kind=g.kind AND x.activity_id<=>g.activity_id
                AND x.approval_node<=>g.approval_node AND x.acceptance_record<=>g.acceptance_record
                WHERE x.revoked IS NULL AND x.starts<? AND x.ends>? FOR UPDATE
                """,id,period.ends(),period.starts()).isEmpty(),"授权时间重叠");
            db.update("UPDATE special_grant SET starts=?,ends=?,reminded=0 WHERE id=?",period.starts(),period.ends(),id);
            log(id,"调整期限");notifyOrg(id,rows.get(0),"专项授权期限调整");
        }
    }
    public Object history(long id){
        long org=global()?0:recipient();
        return db.queryForList("""
            SELECT l.*,u.real_name FROM special_grant_log l JOIN sys_user u ON u.id=l.actor
            JOIN special_grant g ON g.id=l.grant_id LEFT JOIN special_grant_active v ON v.id=g.id
            WHERE g.id=? AND (?=0 OR g.issuer_org=? OR v.recipient_org=?) ORDER BY l.id DESC
            """,id,org,org,org);
    }
    @Scheduled(fixedDelay=3600000)
    @Transactional
    public void remind(){
        for(var r:db.queryForList("SELECT id,recipient_org FROM special_grant_active WHERE reminded=0 AND ends<=NOW()+INTERVAL 24 HOUR")){
            long id=((Number)r.get("id")).longValue();
            if(db.update("UPDATE special_grant SET reminded=1 WHERE id=? AND revoked IS NULL AND reminded=0 AND ends>NOW() AND ends<=NOW()+INTERVAL 24 HOUR",id)==1)
                notifyOrg(id,((Number)r.get("recipient_org")).longValue(),"专项授权将在24小时内到期");
        }
    }


    public boolean approval(long node,boolean use,String operation){
        if(!permissions.hasCurrentRole("ADMIN"))return false;
        var ids=db.queryForList("SELECT id FROM special_grant_active WHERE approval_node=? AND recipient_org=?"+(use?" FOR UPDATE":""),Long.class,node,recipient());
        if(ids.isEmpty())return false;
        if(use)log(ids.get(0),"立项审批 "+operation);
        return true;
    }

    public long use(long id,long activity,String action){
        var rows=db.queryForList("""
            SELECT g.kind,g.acceptance_record,g.recipient_org FROM special_grant_active g
            WHERE g.id=? AND g.activity_id=? AND g.recipient_org=? FOR UPDATE
            """,id,activity,recipient());
        if(rows.isEmpty())deny();
        var row=rows.get(0);
        if(!allowed(row.get("kind").toString(),action))deny();
        log(id,action);
        return ((Number)row.get("recipient_org")).longValue();
    }
    static boolean allowed(String kind,String action){
        return switch(action){
            case "查看" -> Set.of("ACTIVITY_VIEW","ACTIVITY_COLLABORATE","EXECUTION_MANAGE","ACCEPTANCE_HANDLE").contains(kind);
            case "EXECUTE" -> Set.of("ACTIVITY_COLLABORATE","EXECUTION_MANAGE").contains(kind);
            case "PASS","RETURN","FAIL","ESCALATE" -> "ACCEPTANCE_HANDLE".equals(kind);
            default -> false;
        };
    }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Object brief(long id,long activity){
        long org=use(id,activity,"查看");
        var row=db.queryForMap("""
            SELECT a.activity_name,a.start_time,a.end_time,a.location,a.description,a.creator_id,
              JSON_UNQUOTE(JSON_EXTRACT(h.snapshot,'$.form.implementationPlan')) plan,
              COALESCE(e.revision,0) revision,COALESCE(e.stage,'OPEN') stage
            FROM activity a LEFT JOIN activity_application p ON p.activity_id=a.id
            LEFT JOIN activity_application_history h ON h.application_id=p.id AND h.revision=p.revision
            LEFT JOIN activity_execution_record e ON e.activity_id=a.id AND e.revision=(
             SELECT MAX(x.revision) FROM activity_execution_record x WHERE x.activity_id=a.id)
            WHERE a.id=?
            """,activity);
        row.put("records",db.queryForList("""
            SELECT e.revision,e.action,e.created,JSON_UNQUOTE(JSON_EXTRACT(e.payload,'$.form.content')) content,
            JSON_UNQUOTE(JSON_EXTRACT(e.payload,'$.form.opinion')) opinion,
            JSON_UNQUOTE(JSON_EXTRACT(e.payload,'$.form.outcomes')) outcomes
            FROM activity_execution_record e JOIN special_grant g ON g.id=?
            WHERE e.activity_id=? AND (e.action IN ('PASS','RETURN','FAIL','ESCALATE')
            OR g.kind='ACCEPTANCE_HANDLE' OR JSON_EXTRACT(e.payload,'$.organization')=?)
            ORDER BY e.revision DESC
            """,id,activity,org));
        if(!db.queryForList("SELECT id FROM special_grant_active WHERE id=? AND kind='ACCEPTANCE_HANDLE'",id).isEmpty()){
            row.put("evidence",db.queryForList("""
                SELECT e.file_id,s.original_name,e.revision FROM activity_execution_record e JOIN sys_file s ON s.id=e.file_id
                WHERE e.activity_id=? AND e.action IN ('SUMMARY','RESUBMIT')
                UNION ALL SELECT r.file_id,s.original_name,NULL FROM activity_result r JOIN sys_file s ON s.id=r.file_id
                WHERE r.activity_id=?
                """,activity,activity));
            row.put("summary",db.queryForList("""
                SELECT revision,JSON_UNQUOTE(JSON_EXTRACT(payload,'$.form.count')) participants,
                  JSON_UNQUOTE(JSON_EXTRACT(payload,'$.form.effect')) effect,
                  JSON_UNQUOTE(JSON_EXTRACT(payload,'$.form.problem')) problem,
                  JSON_UNQUOTE(JSON_EXTRACT(payload,'$.form.improvement')) improvement,
                  JSON_UNQUOTE(JSON_EXTRACT(payload,'$.form.rectification')) supplement
                FROM activity_execution_record WHERE activity_id=? AND action IN ('SUMMARY','RESUBMIT') ORDER BY revision DESC
                """,activity));
        }
        return row;
    }
}
