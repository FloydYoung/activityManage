package com.xingong.activitymanage.system.health;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.nio.file.*;
import java.util.*;

@RestController
@RequestMapping("/api/system/health")
public class HealthController {
    private final NamedParameterJdbcTemplate db;
    private final OrganizationPermissionService permissions;
    private final RedisConnectionFactory redis;
    private final String fileRoot;
    public HealthController(NamedParameterJdbcTemplate db, OrganizationPermissionService permissions,
            RedisConnectionFactory redis, @Value("${file.base-dir:upload}") String fileRoot) {
        this.db=db; this.permissions=permissions; this.redis=redis; this.fileRoot=fileRoot;
    }
    private static Map<String,Object> issue(String category,String level,String code,String title,String detail,String route,Object id){
        return new LinkedHashMap<>(Map.of("category",category,"level",level,"code",code,"title",title,"detail",detail,"route",route,"recordId",id==null?"":id));
    }
    private void add(List<Map<String,Object>> out,String sql,Map<String,Object> args,String category,String level,String code,String title,String route){
        for(var r:db.queryForList(sql,args)) out.add(issue(category,level,code,title,String.valueOf(r.get("detail")),route,r.get("id")));
    }
    @GetMapping("/overview")
    @RequiresRole("ADMIN")
    public Result<?> overview(){
        var counts=db.queryForMap("""
            SELECT (SELECT COUNT(*) FROM sys_user) users,
                   (SELECT COUNT(*) FROM organization WHERE status=1) organizations,
                   (SELECT COUNT(*) FROM role_directory WHERE base_id IS NOT NULL AND deleted=0) roles,
                   (SELECT COUNT(*) FROM org_builtin_assignment WHERE status=1 AND (expires_at IS NULL OR expires_at>NOW())) grantsCount,
                   (SELECT COUNT(*) FROM activity_approval_rule) approvalRules
            """,Map.of());
        try(var connection=redis.getConnection()){
            counts.put("redisReady","PONG".equalsIgnoreCase(connection.ping()));
        }catch(Exception unavailable){counts.put("redisReady",false);}
        var path=Paths.get(fileRoot);
        counts.put("storageReady",Files.isDirectory(path)&&Files.isWritable(path));
        return Result.success(counts);
    }

    @GetMapping @RequiresRole(value="ADMIN",activityAdmin=true,finance=true)
    public Result<?> inspect(@RequestParam(required=false) Long organizationId){
        var ctx=permissions.current();
        boolean global=SecurityUtils.hasRole("ADMIN");
        boolean localAdmin=permissions.hasCurrentRole("ADMIN");
        boolean finance=permissions.hasCurrentRole("FINANCE_APPROVER")||permissions.hasCurrentRole("FINANCE_MANAGER");
        if(!global&&!localAdmin&&!finance) throw new BusinessException(403,"无配置健康检查权限");
        var args=new HashMap<String,Object>(); var scope=permissions.dataRange().organizationIds();
        if(!global&&(localAdmin||finance)){
            if(finance&&!localAdmin){
                Long org=ctx.currentOrganizationId();
                if(org==null||organizationId!=null&&!organizationId.equals(org))throw new BusinessException(403,"组织超出当前权限范围");
                args.put("scope",Set.of(org)); args.put("filter",Set.of(org)); args.put("org",org);
            }else {
            if(scope.isEmpty())throw new BusinessException(403,"当前组织范围为空");
            args.put("scope",scope); args.put("filter",organizationId==null?scope:Set.of(organizationId));
            if(organizationId!=null&&!scope.contains(organizationId))throw new BusinessException(403,"组织超出当前权限范围");
            }
        } else {args.put("scope",organizationId==null?Set.of(-1L):Set.of(organizationId));args.put("filter",organizationId==null?Set.of(-1L):Set.of(organizationId));}
        args.put("global",global);
        var issues=new ArrayList<Map<String,Object>>();
        if(localAdmin||global){
        String orgScope=global?(organizationId==null?"1=1":"o.id IN (:filter)"):"o.id IN (:filter)";
        add(issues,"SELECT o.id,CONCAT(o.org_name,'：根组织或父级类型不匹配') detail FROM organization o LEFT JOIN organization p ON p.id=o.parent_id WHERE "+orgScope+" AND ((o.org_type='SCHOOL' AND o.parent_id IS NOT NULL) OR (o.org_type<>'SCHOOL' AND (p.id IS NULL OR p.status=0)))",args,"组织","ERROR","ORG_TREE","组织层级异常","/system/organization");
        add(issues,"SELECT m.id,CONCAT(m.major_name,'：未分配行政组织') detail FROM major m WHERE m.organization_id IS NULL"+(global?(organizationId==null?"":" AND EXISTS(SELECT 1 FROM grade g JOIN student_class c ON c.grade_id=g.id JOIN student s ON s.class_id=c.id WHERE g.major_id=m.id AND EXISTS(SELECT 1 FROM major mx WHERE mx.id=m.id))"):" AND m.id IN (SELECT mx.id FROM major mx WHERE mx.organization_id IN (:scope))"),args,"组织","WARNING","MAJOR_UNASSIGNED","专业未分配组织","/system/major");
        add(issues,"SELECT o.id,CONCAT(o.org_name,'：存在活动主办关联') detail FROM organization o JOIN activity_organization l ON l.organization_id=o.id AND l.organization_role='HOST' WHERE o.status=0 AND "+orgScope,args,"组织","ERROR","ORG_DISABLED_REF","停用组织仍被活动引用","/system/organization");
        add(issues,"SELECT o.id,CONCAT(o.org_name,'：未配置有效组织管理员') detail FROM organization o WHERE o.status=1 AND NOT EXISTS(SELECT 1 FROM sys_user_organization m JOIN org_builtin_assignment g ON g.user_id=m.user_id AND g.organization_id=m.organization_id JOIN builtin_org_role r ON r.id=g.role_id AND r.role_code='ADMIN' JOIN sys_user u ON u.id=m.user_id AND u.status=1 WHERE m.organization_id=o.id AND m.status=1 AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW())) AND "+orgScope,args,"权限","WARNING","ORG_ADMIN_MISSING","组织缺少管理员","/system/user");
        String activityScope=global?(organizationId==null?"1=1":"EXISTS(SELECT 1 FROM activity_organization z WHERE z.activity_id=a.id AND z.organization_id IN (:filter))"):
            "EXISTS(SELECT 1 FROM activity_organization z WHERE z.activity_id=a.id AND z.organization_role='HOST' AND z.organization_id IN (:filter))";
        add(issues,"SELECT a.id,CONCAT('活动 #',a.id,'：缺少主办组织') detail FROM activity a WHERE a.status NOT IN (0,5) AND NOT EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_role='HOST') AND ("+activityScope+")",args,"活动","ERROR","ACTIVITY_NO_HOST","活动未分配主办组织","/activity");
        add(issues,"SELECT b.id,CONCAT('预约 #',b.id,'：活动已取消仍有有效预约') detail FROM venue_booking b JOIN activity a ON a.id=b.activity_id WHERE a.status=5 AND b.booking_status IN ('PENDING','CONFIRMED') AND ("+activityScope+")",args,"场地","ERROR","CANCELLED_BOOKING","已取消活动仍占用场地","/venues");
        add(issues,"SELECT a.id,CONCAT('活动 #',a.id,'：有效预约时间与活动时间不一致') detail FROM activity a JOIN venue_booking b ON b.activity_id=a.id AND b.booking_status IN ('PENDING','CONFIRMED') WHERE (a.start_time<>b.start_time OR a.end_time<>b.end_time) AND ("+activityScope+")",args,"场地","WARNING","BOOKING_TIME_MISMATCH","预约时间与活动时间不一致","/venues");
        add(issues,"SELECT a.id,CONCAT('活动 #',a.id,'：活动已结束但未提交总结') detail FROM activity a WHERE a.status=4 AND NOT EXISTS(SELECT 1 FROM activity_execution_record e WHERE e.activity_id=a.id AND e.action IN ('SUMMARY','RESUBMIT')) AND ("+activityScope+")",args,"执行归档","WARNING","SUMMARY_MISSING","已结束活动缺少总结","/execution");
        String hostScope=global?(organizationId==null?"1=1":"ap.host_organization_id IN (:filter)"):"ap.host_organization_id IN (:scope)";
        String ruleOrgScope=global?(organizationId==null?"1=1":"o.id IN (:filter)"):"o.id IN (:scope)";
        add(issues,"SELECT o.id,CONCAT(o.org_name,'：未配置适用的启用立项审批规则') detail FROM organization o WHERE o.status=1 AND NOT EXISTS(SELECT 1 FROM activity_approval_rule r WHERE r.enabled=1 AND r.organization_type=o.org_type AND (JSON_EXTRACT(r.definition,'$.organizationId') IS NULL OR JSON_EXTRACT(r.definition,'$.organizationId')=o.id)) AND "+ruleOrgScope,args,"审批配置","WARNING","APPROVAL_RULE_MISSING","组织缺少审批规则","/system/approval-rules");
        add(issues,"SELECT MIN(o.id) id,CONCAT(o.org_name,'：存在同优先级且适用条件重叠的启用规则（',r1.rule_name,' / ',r2.rule_name,'）') detail FROM activity_approval_rule r1 JOIN activity_approval_rule r2 ON r1.id<r2.id AND r1.enabled=1 AND r2.enabled=1 AND r1.organization_type=r2.organization_type AND r1.sort_order=r2.sort_order AND (r1.activity_type_id IS NULL OR r2.activity_type_id IS NULL OR r1.activity_type_id=r2.activity_type_id) AND r1.min_budget<COALESCE(r2.max_budget,999999999999999999.99) AND r2.min_budget<COALESCE(r1.max_budget,999999999999999999.99) JOIN organization o ON o.status=1 AND o.org_type=r1.organization_type AND (JSON_EXTRACT(r1.definition,'$.organizationId') IS NULL OR JSON_EXTRACT(r1.definition,'$.organizationId')=o.id) AND (JSON_EXTRACT(r2.definition,'$.organizationId') IS NULL OR JSON_EXTRACT(r2.definition,'$.organizationId')=o.id) WHERE "+ruleOrgScope+" GROUP BY o.id,r1.id,r2.id",args,"审批配置","ERROR","APPROVAL_RULE_CONFLICT","立项审批规则冲突","/system/approval-rules");
        add(issues,"SELECT n.id,CONCAT(n.organization_name,' · ',n.node_name,'：当前审批节点没有有效审批人员') detail FROM activity_approval_node n JOIN activity_approval_instance i ON i.id=n.instance_id JOIN activity_application ap ON ap.id=i.application_id JOIN organization o ON o.id=n.organization_id WHERE i.approval_status='PENDING_APPROVAL' AND n.node_status='PENDING' AND NOT EXISTS(SELECT 1 FROM approval_staff s WHERE s.organization_id=n.organization_id AND s.user_id<>ap.creator_id AND s.validity='有效' AND (o.org_type<>'FUNCTIONAL_DEPARTMENT' OR s.special=1)) AND NOT (i.allow_global=1 AND EXISTS(SELECT 1 FROM global_builtin_assignment ur JOIN builtin_global_role r ON r.id=ur.role_id JOIN sys_user u ON u.id=ur.user_id AND u.status=1 WHERE r.role_code='ADMIN' AND u.id<>ap.creator_id)) AND "+hostScope,args,"审批配置","ERROR","APPROVAL_STAFF_MISSING","审批节点缺少审批人员","/system/approval-staff");
        String grantOrgScope=global?(organizationId==null?"1=1":"o.id IN (:filter)"):"o.id IN (:scope)";
        add(issues,"SELECT g.id,CONCAT(COALESCE(u.real_name,u.username),'：组织角色授权与有效组织归属、用户或组织状态不一致') detail FROM org_builtin_assignment g JOIN sys_user u ON u.id=g.user_id JOIN organization o ON o.id=g.organization_id LEFT JOIN sys_user_organization m ON m.user_id=g.user_id AND m.organization_id=g.organization_id WHERE g.status=1 AND (u.status<>1 OR o.status<>1 OR COALESCE(m.status,0)<>1) AND "+grantOrgScope,args,"权限","ERROR","ORG_GRANT_INCONSISTENT","组织授权状态不一致","/system/user-organization");
        }
        if(finance){
            String financeScope=(permissions.hasCurrentRole("FINANCE_MANAGER")?"f.organizer_org_id=:org":"EXISTS(SELECT 1 FROM activity_fund_approval_instance i JOIN activity_fund_approval_node n ON n.instance_id=i.id WHERE i.fund_id=f.id AND n.organization_id=:org AND n.stage NOT IN ('WAITING','CANCELLED'))");
            add(issues,"SELECT f.id,CONCAT('经费申请 #',f.id,'：已用与预占金额超过批准金额') detail FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id WHERE f.application_status='APPROVED' AND f.used_amount+f.awaiting_amount>f.approved_amount AND ("+financeScope+")",args,"财务","ERROR","FUND_OVERCOMMIT","预算占用超过批准金额","/funds");
            add(issues,"SELECT f.id,CONCAT('经费申请 #',f.id,'：台账拨付金额与拨付明细合计不一致') detail FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id LEFT JOIN (SELECT fund_id,SUM(amount) total FROM activity_fund_disbursement GROUP BY fund_id) d ON d.fund_id=f.id WHERE f.paid_amount<>COALESCE(d.total,0) AND ("+financeScope+")",args,"财务","ERROR","FUND_DISBURSEMENT_MISMATCH","拨付台账不一致","/funds");
            add(issues,"SELECT f.id,CONCAT('经费申请 #',f.id,'：已用金额与报销单实际核销合计不一致') detail FROM activity_fund_application f JOIN activity a ON a.id=f.activity_id LEFT JOIN (SELECT fund_id,SUM(actual) total FROM activity_expense WHERE kind='CLAIM' GROUP BY fund_id) c ON c.fund_id=f.id WHERE f.used_amount<>COALESCE(c.total,0) AND ("+financeScope+")",args,"财务","ERROR","FUND_SETTLEMENT_MISMATCH","经费核销台账不一致","/finance/reconciliation");
            add(issues,"SELECT e.id,CONCAT('报销单 #',e.id,'：报销核销金额与关联发票核销分配不一致') detail FROM activity_expense e JOIN activity_fund_application f ON f.id=e.fund_id JOIN activity a ON a.id=f.activity_id JOIN (SELECT claim_id,SUM(settled) total FROM activity_invoice_link GROUP BY claim_id) l ON l.claim_id=e.id WHERE e.kind='CLAIM' AND e.actual<>l.total AND ("+financeScope+")",args,"财务","ERROR","CLAIM_LINK_SETTLEMENT_MISMATCH","报销发票勾稽异常","/finance/reconciliation");
        }
        if(global){
        try(var c=redis.getConnection()){c.ping();}catch(Exception e){issues.add(issue("运行状态","WARNING","REDIS_DOWN","Redis 暂不可用","Redis 连接检查失败","/system/health",null));}
        Path root=Paths.get(fileRoot).toAbsolutePath().normalize();
        if(!Files.isDirectory(root)||!Files.isWritable(root))issues.add(issue("运行状态","WARNING","FILE_STORAGE","文件存储目录不可写",root.toString(),"/system/health",null));
        }
        long errors=issues.stream().filter(i->"ERROR".equals(i.get("level"))).count(), warnings=issues.stream().filter(i->"WARNING".equals(i.get("level"))).count();
        return Result.success(Map.of("checkedAt",java.time.LocalDateTime.now().withNano(0),"status",errors>0?"ERROR":warnings>0?"WARNING":"OK","errors",errors,"warnings",warnings,"reminders",0,"issues",issues));
    }
}
