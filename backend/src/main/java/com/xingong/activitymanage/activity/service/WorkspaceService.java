package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.todo.TodoQuery;
import com.xingong.activitymanage.system.todo.TodoService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;

@Service
public class WorkspaceService {
    private final NamedParameterJdbcTemplate db;
    private final OrganizationPermissionService permissions;
    private final TodoService todos;
    private final com.xingong.activitymanage.system.alert.AlertService alerts;

    public WorkspaceService(NamedParameterJdbcTemplate db,OrganizationPermissionService permissions,TodoService todos,
                            com.xingong.activitymanage.system.alert.AlertService alerts){
        this.alerts=alerts;
        this.db=db;
        this.permissions=permissions;
        this.todos=todos;
    }

    private static final String ACTIVITIES="""
        FROM activity a
        LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        LEFT JOIN organization o ON o.id=h.organization_id
        LEFT JOIN activity_execution_record x ON x.activity_id=a.id AND x.revision=(
            SELECT MAX(r.revision) FROM activity_execution_record r WHERE r.activity_id=a.id)
        WHERE a.status<>5 AND
        """;
    static final String PERSONAL="""
        a.creator_id=:uid AND (
          (:ownerHere AND EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_id=:org))
          OR (:legacy AND NOT EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id)))
        """;
    private static final String MANAGER_SCOPE="""
        (:manager AND EXISTS(SELECT 1 FROM organization h LEFT JOIN organization p ON p.id=h.parent_id
            WHERE h.id=f.organizer_org_id AND h.status=1 AND :org IN(h.id,h.parent_id,p.parent_id)))
        """;
    static final String FINANCE_SCOPE=MANAGER_SCOPE+"""
        OR (:approver AND (
            EXISTS(SELECT 1 FROM activity_fund_approval_instance i JOIN activity_fund_approval_node n ON n.instance_id=i.id
                WHERE i.fund_id=f.id AND n.organization_id=:org AND n.stage NOT IN ('WAITING','CANCELLED'))
            OR EXISTS(SELECT 1 FROM activity_expense e JOIN activity_expense_step s ON s.doc=e.id
                WHERE e.fund_id=f.id AND s.org_id=:org AND s.stage NOT IN ('WAITING','CANCELLED'))))
        """;

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> load(){
        var ctx=permissions.current();
        var org=ctx.currentOrganizationId();
        boolean admin=org!=null && permissions.hasCurrentRole("ADMIN");
        boolean owner=SecurityUtils.hasRole("ACTIVITY_OWNER");
        boolean approver=org!=null && permissions.hasCurrentRole("FINANCE_APPROVER");
        boolean manager=org!=null && permissions.hasCurrentRole("FINANCE_MANAGER");
        if(SecurityUtils.hasRole("STUDENT") || !(admin||owner||approver||manager))
            throw new BusinessException(403,"无工作台访问权限");

        var args=new HashMap<String,Object>();
        args.put("uid",SecurityUtils.getUserId());
        args.put("org",org);
        args.put("ownerHere",org!=null && permissions.hasCurrentRole("ACTIVITY_OWNER"));
        args.put("legacy",!admin);
        args.put("manager",manager);
        args.put("approver",approver);
        if(admin){
            var scope=permissions.dataRange().organizationIds();
            if(scope.isEmpty())throw new BusinessException(403,"当前管理范围为空");
            args.put("scope",scope);
        }
        var result=new LinkedHashMap<String,Object>();
        var modules=new ArrayList<String>();
        result.put("availableModules",modules);
        result.put("currentRoles",ctx.currentRoles());
        var selected=ctx.organizations().stream().filter(o->o.organizationId().equals(org)).findFirst();
        selected.ifPresent(o->result.put("currentOrganization",o));
        var inbox=todos.list(new TodoQuery(null,null,null,null,null,null,null,1,5));
        result.put("todoStatistics",inbox.get("statistics"));
        result.put("todos",inbox.get("rows"));
        result.put("exceptions",alerts.list(null));
        if(admin){
            modules.add("ORGANIZATION");
            String scope="h.organization_id IN (:scope)";
            result.put("overview",overview(scope,"p.host_organization_id IN (:scope)",args));
            result.put("activityStatistics",db.queryForList("SELECT a.status,COUNT(*) value "+ACTIVITIES+scope+" GROUP BY a.status",args));
            boolean school=selected.map(o->"SCHOOL".equals(o.orgType())).orElse(false);
            result.put("organizationStatistics",distribution(scope,school,args));
            result.put("recentActivities",recent(scope,args));
        }
        if(admin && selected.map(o->"SCHOOL".equals(o.orgType())).orElse(false)){
            result.put("venueStatistics",db.queryForList("""
                SELECT c.id,c.name,COUNT(DISTINCT v.id) venues,
                    COUNT(IF(b.booking_status='CONFIRMED',1,NULL)) confirmed,
                    COUNT(IF(b.booking_status='COMPLETED',1,NULL)) completed,
                    ROUND(COALESCE(SUM(IF(b.booking_status='COMPLETED',
                        TIMESTAMPDIFF(MINUTE,b.start_time,b.end_time),0)),0)/60,1) hours
                FROM campus c LEFT JOIN venue v ON v.campus_id=c.id
                LEFT JOIN venue_booking b ON b.venue_id=v.id AND b.booking_status IN ('CONFIRMED','COMPLETED')
                AND b.organizer_org_id IN (:scope)
                  AND (b.activity_id IS NULL OR EXISTS(SELECT 1 FROM activity a WHERE a.id=b.activity_id AND a.status<>5))
                GROUP BY c.id,c.name,c.sort_order ORDER BY c.sort_order,c.id
                """,args));
        }
        if(owner){
            modules.add("OWNER");
            String personal=admin?"("+PERSONAL+") AND EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_id IN (:scope))":PERSONAL;
            var mine=overview(personal,"p.creator_id=:uid AND :ownerHere AND p.host_organization_id=:org",args);
            mine.putAll(db.queryForMap("""
                SELECT COUNT(IF(e.kind='PURCHASE' AND e.stage IN ('APPROVED','IN_PROGRESS'),1,NULL)) purchases,
                    COUNT(IF(e.kind='CLAIM' AND e.stage IN ('PENDING','APPROVED','RETURNED')
                      AND NOT EXISTS(SELECT 1 FROM activity_expense newer WHERE newer.previous_id=e.id),1,NULL)) claims
                FROM activity_expense e JOIN activity_fund_application f ON f.id=e.fund_id
                JOIN activity a ON a.id=f.activity_id
                WHERE a.status NOT IN (5,6) AND :ownerHere AND NOT EXISTS(
                    SELECT 1 FROM activity_expense c WHERE c.closed_fund=f.id) AND
                """+personal,args));
            result.put("personal",mine);
            if(!admin)result.put("recentActivities",recent(personal,args));
            else result.put("personalActivities",recent(personal,args));
        }
        if(manager||approver){
            if(manager)modules.add("FINANCE_MANAGER");
            if(approver)modules.add("FINANCE_APPROVER");
            var financial=finance(FINANCE_SCOPE,args);
            if(approver)financial.put("pending",todos.financePending());
            if(manager)financial.put("payable",db.queryForMap("""
                SELECT COUNT(*) taskCount,CAST(COALESCE(SUM(e.approved-e.actual),0.00) AS CHAR) amount
                FROM activity_expense e JOIN activity_fund_application f ON f.id=e.fund_id
                JOIN activity a ON a.id=f.activity_id
                WHERE e.kind='CLAIM' AND e.stage='APPROVED' AND e.actual<e.approved
                AND a.status NOT IN (5,6) AND f.application_status='APPROVED'
                AND NOT EXISTS(SELECT 1 FROM activity_expense c WHERE c.closed_fund=f.id) AND
                """+MANAGER_SCOPE,args));
            result.put("financeStatistics",financial);
        }
        return result;
    }

    private Map<String,Object> overview(String scope,String projects,Map<String,Object> args){
        var row=db.queryForMap("""
            SELECT COUNT(*) total,COUNT(IF(a.status=3,1,NULL)) ongoing,
              COUNT(IF(a.status=2 AND a.start_time BETWEEN NOW() AND NOW()+INTERVAL 7 DAY,1,NULL)) upcoming,
              COUNT(IF(a.status=1,1,NULL)) audit,COUNT(IF(a.status=6,1,NULL)) archived,
              COUNT(IF(a.status=4 AND COALESCE(x.stage,'OPEN')='OPEN',1,NULL)) summaries,
              COUNT(IF(a.status=4 AND x.stage='PENDING',1,NULL)) acceptance,
              COUNT(IF(a.status=4 AND x.stage='RECTIFY',1,NULL)) rectify,
              COUNT(IF(a.status=4 AND x.stage='PASSED',1,NULL)) archiveReady
            """+ACTIVITIES+scope,args);
        row.putAll(db.queryForMap("""
            SELECT COUNT(*) projects,COUNT(IF(p.application_status='PENDING_APPROVAL',1,NULL)) pendingProjects
            FROM activity_application p LEFT JOIN activity a ON a.id=p.activity_id
            WHERE (a.id IS NULL OR a.status<>5) AND
            """+projects,args));
        return row;
    }

    private List<Map<String,Object>> recent(String scope,Map<String,Object> args){
        return db.queryForList("""
            SELECT a.id,a.activity_name name,a.start_time startTime,a.status,o.org_name host
            """+ACTIVITIES+scope+"""
             ORDER BY CASE WHEN a.status=3 THEN 0 WHEN a.start_time>=NOW() THEN 1 ELSE 2 END,
               ABS(TIMESTAMPDIFF(SECOND,NOW(),a.start_time)),a.id DESC LIMIT 6
            """,args);
    }

    private List<Map<String,Object>> distribution(String scope,boolean school,Map<String,Object> args){
        String group=school?"IF(o.org_type='DEPARTMENT',o.parent_id,o.id)":"o.id";
        return db.queryForList("SELECT g.id,COALESCE(g.org_name,'未分配组织') name,d.value FROM (SELECT "+group+
                " orgId,COUNT(*) value "+ACTIVITIES+scope+" GROUP BY "+group+
                ") d LEFT JOIN organization g ON g.id=d.orgId ORDER BY d.value DESC,g.id",args);
    }

    // 先按台账汇总报销，避免多张单据、多个核销批次放大批准预算与拨付。
    private Map<String,Object> finance(String scope,Map<String,Object> args){
        var row=db.queryForMap("""
            WITH authorized AS (
              SELECT f.id,f.requested_amount,f.approved_amount,f.paid_amount,f.used_amount,f.awaiting_amount
              FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id WHERE a.status<>5 AND (
            """+scope+"""
              )
            ), claims AS (
              SELECT e.fund_id,SUM(IF(e.kind='CLAIM',e.actual,0)) reimbursed,
                SUM(IF(e.kind='CLAIM' AND e.stage='APPROVED',e.approved-e.actual,0)) unsettled,
                MAX(e.kind='CLOSE') closed
              FROM activity_expense e JOIN authorized f ON f.id=e.fund_id
              WHERE e.kind IN ('CLAIM','CLOSE') GROUP BY e.fund_id
            )
            SELECT COALESCE(SUM(f.requested_amount),0.00) requested, COALESCE(SUM(f.approved_amount),0.00) approved,
              COALESCE(SUM(f.paid_amount),0.00) paid,COALESCE(SUM(f.used_amount),0.00) spent,
              COALESCE(SUM(f.awaiting_amount),0.00) reservedAmount,COALESCE(SUM(c.reimbursed),0.00) reimbursed,
              COALESCE(SUM(c.unsettled),0.00) unsettled,CAST(COALESCE(SUM(c.closed),0) AS SIGNED) settledCount
            FROM authorized f LEFT JOIN claims c ON c.fund_id=f.id
            """,args);
        row.replaceAll((k,v)->v instanceof BigDecimal d?d.toPlainString():v);
        return row;
    }
}
