package com.xingong.activitymanage.system.todo;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import com.xingong.activitymanage.activity.fund.ExpenseService;
import java.util.*;
import java.time.LocalDateTime;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class TodoService {
    private final NamedParameterJdbcTemplate db;
    private final OrganizationPermissionService permissions;
    public TodoService(NamedParameterJdbcTemplate db,OrganizationPermissionService permissions){
        this.db=db;this.permissions=permissions;
    }
    private static final String ACTIVITY="""
        FROM activity a LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        """;
    private static final String PROJECT="""
        SELECT 'ACTIVITY_APPLICATION' kind,p.id bid,p.application_no num,p.title activityName,
          p.host_organization_id host,p.creator_id applicant,n.node_name node,p.submit_time created,
          NULL due,CONCAT('/applications?applicationId=',p.id) route
        FROM activity_application p JOIN activity_approval_instance i ON i.application_id=p.id AND i.application_version=p.revision
        JOIN activity_approval_node n ON n.instance_id=i.id AND n.node_sequence=i.current_step
        JOIN organization o ON o.id=n.organization_id AND o.status=1
        WHERE p.application_status='PENDING_APPROVAL' AND i.approval_status='PENDING_APPROVAL'
          AND n.node_status='PENDING' AND p.creator_id<>:uid
          AND (EXISTS(SELECT 1 FROM special_grant_active sg WHERE sg.approval_node=n.id AND sg.recipient_org=:adminOrg) OR (n.organization_id=:adminOrg AND EXISTS(SELECT 1 FROM approval_staff staff
            WHERE staff.user_id=:uid AND staff.organization_id=n.organization_id AND staff.validity='有效'
            AND (p.host_organization_id IN (:scope) OR (o.org_type='FUNCTIONAL_DEPARTMENT' AND staff.special=1)))) OR (:global AND i.allow_global=1 AND EXISTS(
            SELECT 1 FROM global_builtin_assignment ur JOIN builtin_global_role r ON r.id=ur.role_id WHERE ur.user_id=:uid AND r.role_code='ADMIN')))
        """;
    private static final String AUDIT="""
        SELECT 'ACTIVITY_AUDIT' kind,a.id bid,NULL num,a.activity_name activityName,h.organization_id host,
          a.creator_id applicant,'活动审核' node,a.update_time created,NULL due,CONCAT('/activity/detail/',a.id) route
        """+ACTIVITY+" WHERE a.status=1 AND a.creator_id<>:uid AND h.organization_id IN (:scope)";
    private static final String FUND="""
        SELECT IF(i.kind='INITIAL','FUND_APPLICATION','FUND_ADJUSTMENT') kind,f.id bid,f.application_no num,
          COALESCE(a.activity_name,src.title) activityName,f.organizer_org_id host,i.submitter_id applicant,n.step_name node,
          i.submit_time created,NULL due,CONCAT(IF(i.kind='INITIAL','/finance/review?id=','/finance/adjust?id='),f.id) route
        FROM activity_fund_approval_node n JOIN activity_fund_approval_instance i ON i.id=n.instance_id AND i.current_step=n.seq
        JOIN activity_fund_application f ON f.id=i.fund_id AND f.version=i.version
        JOIN activity_application src ON src.id=f.source_application_id
        LEFT JOIN activity a ON a.id=f.activity_id
        WHERE n.organization_id=:org AND n.stage='PENDING' AND i.stage='PENDING'
          AND f.application_status IN ('PENDING','ADJUSTING') AND f.creator_id<>:uid AND i.submitter_id<>:uid
          AND (a.status NOT IN (5,6) OR (f.activity_id IS NULL AND src.application_status='PENDING_APPROVAL' AND i.source_revision=src.revision))
          AND NOT EXISTS(SELECT 1 FROM activity_expense c WHERE c.closed_fund=f.id)
        """;
    private static final String EXPENSE="""
        FROM activity_expense e JOIN activity_fund_application f ON f.id=e.fund_id
        JOIN activity a ON a.id=f.activity_id
        """;
    private static final String OPEN="""
        AND f.application_status='APPROVED' AND a.status NOT IN (5,6)
        AND NOT EXISTS(SELECT 1 FROM activity_expense c WHERE c.closed_fund=f.id)
        """;
    private static final String REVIEW="""
        SELECT IF(e.kind='PURCHASE','PURCHASE','REIMBURSEMENT') kind,e.id bid,CONCAT('#',e.id) num,
          a.activity_name activityName,f.organizer_org_id host,e.creator applicant,s.title node,e.created created,NULL due,
          CONCAT(IF(e.kind='PURCHASE','/finance/purchase?id=','/finance/claim?id='),f.id,'&doc=',e.id) route
        """+EXPENSE+"""
        JOIN activity_expense_step s ON s.doc=e.id AND s.stage='PENDING'
        WHERE e.kind IN ('PURCHASE','CLAIM') AND e.stage='PENDING' AND e.creator<>:uid AND s.org_id=:org
          AND s.id=(SELECT MIN(z.id) FROM activity_expense_step z WHERE z.doc=e.id AND z.stage='PENDING')
        """+OPEN;
    private static final String DISBURSE="""
        SELECT 'FUND_DISBURSEMENT' kind,f.id bid,f.application_no num,a.activity_name activityName,
          f.organizer_org_id host,f.creator_id applicant,'经费拨付' node,f.submit_time created,NULL due,
          CONCAT('/finance/disburse?id=',f.id) route
        FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id
        JOIN organization h ON h.id=f.organizer_org_id AND h.status=1 LEFT JOIN organization p ON p.id=h.parent_id
        WHERE f.funding_mode='ADVANCE' AND f.paid_amount<f.approved_amount AND :org IN(h.id,h.parent_id,p.parent_id)
        """+OPEN;
    private static final String SETTLE="""
        SELECT 'FUND_SETTLEMENT' kind,e.id bid,CONCAT('#',e.id) num,a.activity_name activityName,
          f.organizer_org_id host,e.creator applicant,'报销核销' node,e.created created,NULL due,
          CONCAT('/finance/pay?id=',f.id,'&doc=',e.id) route
        """+EXPENSE+"""
        JOIN organization h ON h.id=f.organizer_org_id AND h.status=1 LEFT JOIN organization p ON p.id=h.parent_id
        WHERE e.kind='CLAIM' AND e.stage='APPROVED' AND e.actual<e.approved AND :org IN(h.id,h.parent_id,p.parent_id)
        """+OPEN;
    private static final String CLOSE="""
        SELECT 'FINANCE_CLOSE' kind,f.id bid,f.application_no num,a.activity_name activityName,
          f.organizer_org_id host,f.creator_id applicant,'财务结算' node,a.end_time created,NULL due,
          CONCAT('/finance/close?id=',f.id) route
        FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id
        JOIN organization h ON h.id=f.organizer_org_id AND h.status=1 LEFT JOIN organization p ON p.id=h.parent_id
        WHERE (a.status=6 OR (a.status=4 AND
        """ + ExpenseService.ACCEPTED_SQL + """
          AND NOT EXISTS(SELECT 1 FROM activity_archive h WHERE h.activity_id=a.id)))
          AND f.application_status='APPROVED'  AND :org IN(h.id,h.parent_id,p.parent_id)
          AND NOT EXISTS(SELECT 1 FROM activity_expense c WHERE c.closed_fund=f.id)
          AND NOT EXISTS(SELECT 1 FROM activity_expense d WHERE d.fund_id=f.id AND d.stage IN ('PENDING','APPROVED','IN_PROGRESS'))
        """;
    private static final String OWNER_SCOPE="""
        AND a.creator_id=:uid AND EXISTS(SELECT 1 FROM activity_organization l
          WHERE l.activity_id=a.id AND l.organization_id=:ownerOrg)
        """;
    private static final String OWNER_DOC="""
        SELECT IF(e.kind='PURCHASE','OWNER_PURCHASE','OWNER_CLAIM') kind,e.id bid,CONCAT('#',e.id) num,
          a.activity_name activityName,f.organizer_org_id host,e.creator applicant,
          CASE e.stage WHEN 'RETURNED' THEN '修改重报' WHEN 'APPROVED' THEN '开始采购' ELSE '完成采购' END node,
          e.created created,NULL due,CONCAT(IF(e.kind='PURCHASE','/owner/purchase?id=','/owner/claim?id='),f.id,'&doc=',e.id) route
        """+EXPENSE+"""
        WHERE ((e.kind='PURCHASE' AND e.stage IN ('APPROVED','IN_PROGRESS'))
          OR (e.kind IN ('PURCHASE','CLAIM') AND e.stage='RETURNED'
            AND NOT EXISTS(SELECT 1 FROM activity_expense x WHERE x.previous_id=e.id)))
        """+OPEN+OWNER_SCOPE;
    private static final String OWNER_FUND="""
        SELECT 'OWNER_FUND' kind,f.id bid,f.application_no num,a.activity_name activityName,
          f.organizer_org_id host,f.creator_id applicant,'经费申请修改重报' node,f.submit_time created,NULL due,
          CONCAT('/owner/funds?id=',f.id) route
        FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id
        JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST' AND h.organization_id=f.organizer_org_id
        WHERE f.application_status='RETURNED' AND a.status NOT IN (5,6)
        """+OWNER_SCOPE;
    private static final String OWNER_PUBLISH="""
        SELECT 'OWNER_PUBLISH' kind,a.id bid,p.application_no num,a.activity_name activityName,
          p.host_organization_id host,p.creator_id applicant,'待确认发布' node,a.create_time created,NULL due,
          CONCAT('/activity/detail/',a.id) route
        FROM activity_application p JOIN activity a ON a.id=p.activity_id
        WHERE p.application_status='APPROVED' AND p.admin_revision IS NOT NULL AND a.status=0
          AND EXISTS(SELECT 1 FROM activity_change_log l WHERE l.activity_id=a.id AND l.change_type='APPLICATION_GENERATED')
        """+OWNER_SCOPE;
    private static final String OWNER_PROJECT="""
        SELECT 'OWNER_PROJECT' kind,p.id bid,p.application_no num,p.title activityName,
          p.host_organization_id host,p.creator_id applicant,'立项退回修改' node,p.update_time created,NULL due,
          CONCAT('/applications?applicationId=',p.id) route
        FROM activity_application p WHERE p.creator_id=:uid AND p.host_organization_id=:ownerOrg
          AND p.application_status='RETURNED'
        """;
    private static final String EXEC="""
        SELECT CASE e.stage WHEN 'PENDING' THEN 'ACTIVITY_ACCEPTANCE' WHEN 'RECTIFY' THEN 'ACTIVITY_RECTIFICATION'
          WHEN 'PASSED' THEN 'ACTIVITY_ARCHIVE' ELSE 'ACTIVITY_SUMMARY' END kind,a.id bid,NULL num,
          a.activity_name activityName,h.organization_id host,a.creator_id applicant,
          CASE e.stage WHEN 'PENDING' THEN CONCAT(COALESCE(ro.org_name,'全校'),'成果验收')
            WHEN 'RECTIFY' THEN '补充总结及成果材料' WHEN 'PASSED' THEN '综合归档' ELSE '提交活动总结及成果' END node,
          CASE WHEN e.stage IS NULL OR e.stage='OPEN' THEN a.end_time ELSE e.created END created,
          IF(e.stage='RECTIFY',e.deadline,NULL) due,
          COALESCE((SELECT CONCAT('/special-grants?grant=',sg.id) FROM special_grant_active sg
            WHERE sg.acceptance_record=e.id AND sg.recipient_org=:adminOrg LIMIT 1),CONCAT('/execution?id=',a.id)) route
        """+ACTIVITY+"""
        LEFT JOIN activity_execution_record e ON e.activity_id=a.id AND e.revision=(
          SELECT MAX(x.revision) FROM activity_execution_record x WHERE x.activity_id=a.id)
        LEFT JOIN organization ro ON ro.id=e.reviewer_org
        LEFT JOIN activity_acceptance_rule cfg ON cfg.type_id=a.type_id
        LEFT JOIN activity_fund_application f ON f.activity_id=a.id
        WHERE a.status=4 AND NOT EXISTS(SELECT 1 FROM activity_archive ar WHERE ar.activity_id=a.id)
        AND (
          (:owner AND a.creator_id=:uid AND (e.stage IS NULL OR e.stage IN ('OPEN','RECTIFY'))
            AND ((:unscoped AND NOT EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id))
              OR EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_id=:ownerOrg)))
          OR (e.stage='PENDING' AND (EXISTS(SELECT 1 FROM special_grant_active sg WHERE sg.acceptance_record=e.id AND sg.recipient_org=:adminOrg)
            OR (e.reviewer_org=:adminOrg AND h.organization_id IN (:scope)) OR (:schoolAdmin AND h.organization_id IN (:scope) AND e.reviewer_org IS NULL))
            AND a.creator_id<>:uid AND NOT EXISTS(SELECT 1 FROM activity_execution_record x WHERE x.activity_id=a.id
               AND x.actor=:uid AND x.action IN ('SUMMARY','RESUBMIT'))
            AND NOT EXISTS(SELECT 1 FROM activity_application x WHERE x.activity_id=a.id AND x.creator_id=:uid))
          OR (e.stage='PASSED' AND ((:schoolAdmin OR (cfg.org_archive=1 AND :archiveAdmin)) AND h.organization_id IN (:scope))
            AND (f.id IS NULL OR (f.application_status NOT IN ('PENDING','ADJUSTING')
              AND NOT EXISTS(SELECT 1 FROM activity_expense x WHERE x.fund_id=f.id AND x.stage IN ('PENDING','APPROVED','IN_PROGRESS'))
              AND ((f.application_status<>'APPROVED' AND COALESCE(f.approved_amount,0)=0) OR EXISTS(SELECT 1 FROM activity_expense x WHERE x.closed_fund=f.id)))))
        )
        """;

    private record Query(String source,Map<String,Object> args){}
    private Query query(TodoQuery q){
        Long uid=SecurityUtils.getUserId();
        if(uid==null||SecurityUtils.hasRole("STUDENT"))throw new BusinessException(403,"学生无权使用管理待办");
        boolean global=SecurityUtils.hasRole("ADMIN"),owner=SecurityUtils.hasRole("ACTIVITY_OWNER");
        var ctx=permissions.current();
        Long org=ctx.currentOrganizationId();
        boolean admin=org!=null&&permissions.hasCurrentRole("ADMIN");
        var parts=new ArrayList<String>();
        if(owner && org!=null && permissions.hasCurrentRole("ACTIVITY_OWNER"))
            parts.addAll(List.of(OWNER_PUBLISH,OWNER_PROJECT,OWNER_FUND,OWNER_DOC));
        String amendment="""
            c.activity_id bid,NULL num,a.activity_name activityName,h.organization_id host,c.applicant,
            IF(c.stage='RETURNED','退回修改','变更审批') node,c.submitted created,NULL due,CONCAT('/amendments?id=',c.id) route
            FROM activity_amendment c JOIN activity a ON a.id=c.activity_id
            JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST' WHERE a.creator_id=c.applicant AND
            """;
        if(admin||global)parts.add("SELECT 'AMENDMENT' kind,"+amendment+com.xingong.activitymanage.activity.application.AmendmentController.ACCESS);
        if(owner)parts.add("SELECT 'AMEND_RETURN' kind,"+amendment+" c.applicant=:uid AND c.stage='RETURNED' AND a.status IN(2,3) AND a.end_time>NOW() AND EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_id=:ownerOrg)");
        if(admin||global)parts.add(PROJECT);
        if(admin)parts.add(AUDIT);
        if(admin||owner)parts.add(EXEC);
        if(org!=null&&permissions.hasCurrentRole("FINANCE_APPROVER")){parts.add(FUND);parts.add(REVIEW);}
        if(org!=null&&permissions.hasCurrentRole("FINANCE_MANAGER"))parts.addAll(List.of(SETTLE,DISBURSE,CLOSE));
        if(parts.isEmpty())throw new BusinessException(403,"没有办理权限");
        var args=new HashMap<String,Object>();
        args.put("uid",uid);args.put("org",org);args.put("global",global);args.put("owner",owner);
        args.put("adminOrg",admin?org:null);
        args.put("schoolAdmin",admin && "SCHOOL".equals(SecurityUtils.getLoginUser().activeWorkspace));
        args.put("archiveAdmin",admin && !"DEPARTMENT".equals(SecurityUtils.getLoginUser().activeWorkspace));
        args.put("ownerOrg",!global&&permissions.hasCurrentRole("ACTIVITY_OWNER")?org:null);
        args.put("unscoped",global||!admin);
        var scope=admin&&!global?permissions.dataRange().organizationIds():Set.<Long>of();
        args.put("scope",scope.isEmpty()?List.of(-1L):scope);
        args.put("now",LocalDateTime.now());
        // 历史表与增量迁移表的排序规则不同，仅统一投影，不影响原表索引。
        parts.replaceAll(part -> """
            SELECT src.kind kind,src.bid,
              src.num num,
              src.activityName activityName,src.host,src.applicant,
              src.node node,src.created,CAST(src.due AS DATETIME) due,
              src.route route
            FROM (
            """+part+") src");
        String sql="""
            FROM (SELECT t.*,o.org_name org_name,u.real_name real_name,
              IF(kind IN ('OWNER_PUBLISH','AMEND_RETURN','OWNER_PROJECT','OWNER_FUND','OWNER_PURCHASE','OWNER_CLAIM','FINANCE_CLOSE','FUND_DISBURSEMENT','FUND_SETTLEMENT','ACTIVITY_SUMMARY','ACTIVITY_RECTIFICATION','ACTIVITY_ARCHIVE'),'PROCESS','APPROVAL') category,
              CASE WHEN due<:now THEN 'URGENT' WHEN due IS NOT NULL THEN 'IMPORTANT' ELSE 'NORMAL' END urgency
            FROM (
            """+String.join("\n UNION ALL \n",parts)+"""
            ) t LEFT JOIN organization o ON o.id=t.host JOIN sys_user u ON u.id=t.applicant
            ) todo WHERE 1=1
            """;
        if(present(q.businessType())){sql+=" AND kind=:type";args.put("type",q.businessType());}
        if(present(q.todoCategory())){sql+=" AND category=:category";args.put("category",q.todoCategory());}
        if(present(q.priority())){sql+=" AND urgency=:priority";args.put("priority",q.priority());}
        if(q.overdue()!=null)sql+=q.overdue()?" AND urgency='URGENT'":" AND urgency<>'URGENT'";
        if(q.fromDate()!=null){sql+=" AND created>=:start";args.put("start",q.fromDate());}
        if(q.toDate()!=null){sql+=" AND created<:end";args.put("end",q.toDate().plusDays(1));}
        if(q.keyword()!=null&&!q.keyword().isBlank()){
            sql+=" AND LOCATE(:kw,CONCAT_WS(' ',activityName,num,node,org_name,real_name,bid))>0";
            args.put("kw",q.keyword().strip());
        }
        return new Query(sql,args);
    }
    private static boolean present(String v){return v!=null&&!v.isBlank()&&!"ALL".equals(v);}
    public record Statistics(long totalCount,long approvalCount,long processCount,long overdueCount,Map<String,Long> businessCounts){}
    private Statistics counts(Query q){
        var types=new LinkedHashMap<String,Long>();
        long total=0,approval=0,late=0;
        for(var row:db.queryForList("SELECT kind,category,COUNT(*) cnt,SUM(urgency='URGENT') late "+q.source+" GROUP BY kind,category",q.args)){
            long n=((Number)row.get("cnt")).longValue();
            types.put(row.get("kind").toString(),n);
            total+=n;
            if("APPROVAL".equals(row.get("category")))approval+=n;
            late+=((Number)row.get("late")).longValue();
        }
        return new Statistics(total,approval,total-approval,late,types);
    }
    // 沿用待办的有效节点和回避条件。预算调整显示本次增减额，不累计调整后的总预算。
    public List<Map<String,Object>> financePending(){
        Long org=permissions.current().currentOrganizationId();
        if(org==null || !permissions.hasCurrentRole("FINANCE_APPROVER") || SecurityUtils.hasRole("STUDENT"))
            return List.of();
        String sql="""
            SELECT kind,COUNT(*) taskCount,CAST(SUM(valueAmount) AS CHAR) amount FROM (
              SELECT task.kind,IF(i.kind='INITIAL',i.target_amount,i.change_amount) valueAmount
              FROM (
            """+FUND+"""
              ) task JOIN activity_fund_application f ON f.id=task.bid
              JOIN activity_fund_approval_instance i ON i.fund_id=f.id AND i.version=f.version
              UNION ALL
              SELECT task.kind,e.requested FROM (
            """+REVIEW+"""
              ) task JOIN activity_expense e ON e.id=task.bid
            ) pending GROUP BY kind
            """;
        return db.queryForList(sql,Map.of("uid",SecurityUtils.getUserId(),"org",org));
    }

    public Statistics statistics(TodoQuery filter){return counts(query(filter));}
    public Map<String,Object> list(TodoQuery filter){
        var q=query(filter);
        var stats=counts(q);
        q.args.put("size",filter.size());q.args.put("offset",(long)(filter.page()-1)*filter.size());
        var rows=db.query("""
            SELECT todo.*,CASE
              WHEN kind IN ('ACTIVITY_APPLICATION','OWNER_PROJECT') THEN (SELECT p.activity_id FROM activity_application p WHERE p.id=todo.bid)
              WHEN kind IN ('OWNER_FUND','FINANCE_CLOSE','FUND_DISBURSEMENT','FUND_APPLICATION','FUND_ADJUSTMENT') THEN (SELECT f.activity_id FROM activity_fund_application f WHERE f.id=todo.bid)
              WHEN kind IN ('OWNER_PURCHASE','OWNER_CLAIM','PURCHASE','REIMBURSEMENT','FUND_SETTLEMENT') THEN (SELECT f.activity_id FROM activity_expense e JOIN activity_fund_application f ON f.id=e.fund_id WHERE e.id=todo.bid)
              ELSE bid END activityId
            """+q.source+" "+"""
            ORDER BY FIELD(urgency,'URGENT','IMPORTANT','NORMAL'),due,created DESC,kind,bid DESC LIMIT :size OFFSET :offset
            """,q.args,(r,i)->{
                String type=r.getString("kind"),title=r.getString("activityName"),node=r.getString("node"),priority=r.getString("urgency");
                long id=r.getLong("bid");
                return new TodoVO(type+"-"+id,type,id,r.getString("num"),node+" · "+title,title,node,
                    r.getObject("host",Long.class),r.getString("org_name"),r.getString("real_name"),node,
                    priority,r.getString("category"),r.getObject("created",LocalDateTime.class),
                    r.getObject("due",LocalDateTime.class),"URGENT".equals(priority),r.getString("route"),r.getObject("activityId",Long.class));
            });
        return Map.of("rows",rows,"total",stats.totalCount(),"statistics",stats);
    }
}
