package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.fund.FundService;
import com.xingong.activitymanage.common.annotation.RequiresPermission;
import com.xingong.activitymanage.common.security.DynamicAccess;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import java.math.*;
import java.util.*;

@RestController
@RequestMapping("/api/activity-quality")
public class QualityController {
    private final NamedParameterJdbcTemplate db;
    private final OrganizationPermissionService permissions;
    public QualityController(NamedParameterJdbcTemplate db,OrganizationPermissionService permissions){
        this.db=db;this.permissions=permissions;
    }
    private static final String METRICS="""
WITH base AS (
 SELECT a.id,a.attendance_mode attendanceMode,a.activity_name title,a.status,YEAR(a.start_time) yr,a.type_id typeId,t.type_name category,
 o.id hostId,o.org_name host,IF(o.org_type='DEPARTMENT',p.org_name,IF(o.org_type='COLLEGE',o.org_name,NULL)) college,
 IF(o.org_type='DEPARTMENT',o.org_name,NULL) department,
 IFNULL(NULLIF(ap.expected_participant_count,0),NULLIF(a.max_participants,0)) planned,
 IF(ap.expected_participant_count>0,'立项预计人数','活动名额') planSource,
 ap.id applicationId
 FROM activity a JOIN activity_type t ON t.id=a.type_id
 LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
 LEFT JOIN organization o ON o.id=h.organization_id LEFT JOIN organization p ON p.id=o.parent_id
 LEFT JOIN activity_application ap ON ap.activity_id=a.id
 WHERE (/*scope*/) AND (:year IS NULL OR YEAR(a.start_time)=:year)
 AND (:type IS NULL OR a.type_id=:type) AND (:host IS NULL OR o.id=:host)
 AND (:status IS NULL OR a.status=:status) AND (:id IS NULL OR a.id=:id)
), participation AS (
 SELECT r.activity_id,COUNT(*) registered,COUNT(att.id) attended,COUNT(att.checkout_time) checkedOut,COUNT(IF(/*effective*/,1,NULL)) effective,SUM(r.source_type='FORCED') forced,
 COUNT(e.id) ratings,ROUND(AVG(e.rating),2) averageRating,SUM(e.rating>=4) satisfied,
 SUM(e.rating=1) star1,SUM(e.rating=2) star2,SUM(e.rating=3) star3,SUM(e.rating=4) star4,SUM(e.rating=5) star5
 FROM registration r JOIN base b ON b.id=r.activity_id JOIN activity act ON act.id=r.activity_id
 LEFT JOIN attendance att ON att.registration_id=r.id LEFT JOIN evaluation e ON e.registration_id=r.id AND act.status IN (4,6) AND act.end_time<=NOW() AND /*effective*/
 WHERE r.status=1 GROUP BY r.activity_id
), phases AS (
 SELECT b.id,COUNT(DISTINCT j.phase) plannedStages,COUNT(DISTINCT IF(x.id IS NULL,NULL,j.phase)) completedStages
 FROM base b JOIN activity_application ap ON ap.id=b.applicationId
 JOIN activity_application_history ah ON ah.application_id=ap.id AND ah.revision=ap.revision
 JOIN JSON_TABLE(ah.snapshot,'$.form.schedules[*]' COLUMNS(phase VARCHAR(100) PATH '$.name')) j
 LEFT JOIN activity_execution_record x ON x.activity_id=b.id AND x.action='EXECUTE'
 AND TRIM(x.payload->>'$.form.phase')=TRIM(j.phase) COLLATE utf8mb4_bin AND x.payload->>'$.form.end' IS NOT NULL
 WHERE j.phase<>'' GROUP BY b.id
), records AS (
 SELECT e.*,MIN(IF(action='RESUBMIT',created,NULL)) OVER(PARTITION BY activity_id ORDER BY revision ROWS BETWEEN 1 FOLLOWING AND UNBOUNDED FOLLOWING) resubmitted
 FROM activity_execution_record e JOIN base b ON e.activity_id=b.id
), execution AS (
 SELECT activity_id,MAX(revision) latest,MAX(IF(action IN ('SUMMARY','RESUBMIT'),revision,NULL)) summaryRev,
 SUM(action IN ('RETURN','FAIL')) corrections,
 SUM(action IN ('RETURN','FAIL') AND deadline<COALESCE(resubmitted,NOW())) overdue
 FROM records GROUP BY activity_id
), amendments AS (
 SELECT c.activity_id,SUM(c.kind='MAJOR') majorChanges,SUM(c.proposed->>'$.start'>c.original->>'$.start') delays
 FROM activity_amendment c JOIN base b ON b.id=c.activity_id WHERE c.stage='APPROVED' GROUP BY c.activity_id
)
SELECT b.*,COALESCE(r.checkedOut,0) checkedOut,COALESCE(r.effective,0) effective,COALESCE(r.registered,0) registered,COALESCE(r.attended,0) attended,COALESCE(r.forced,0) forced,
 COALESCE(r.registered-r.forced,0) voluntary,COALESCE(r.ratings,0) ratings,r.averageRating,r.satisfied,
 r.star1,r.star2,r.star3,r.star4,r.star5,ph.plannedStages,ph.completedStages,
 ex.summaryRev,IF(:id IS NULL,NULL,s.payload->>'$.form.difference') deviation,
 IF(:id IS NULL OR COALESCE(r.ratings,0)=0,NULL,ai.analysis->>'$.analysis.overallSummary') feedback,
 COALESCE(ex.corrections,0) corrections,COALESCE(ex.overdue,0) overdue,lastRec.stage acceptance,
 COALESCE(m.majorChanges,0) majorChanges,COALESCE(m.delays,0)+COALESCE(l.delays,0) delays,
 COALESCE(z.exceptions,0) exceptions,COALESCE(z.unresolved,0) unresolved,COALESCE(res.materials,0) materials,
 ar.created archivedAt,JSON_CONTAINS_PATH(ar.snapshot,'all','$.execution','$.registrations','$.attendance','$.bookings','$.versions','$.documents','$.payments') complete
 FROM base b LEFT JOIN participation r ON b.id=r.activity_id LEFT JOIN phases ph ON ph.id=b.id
 LEFT JOIN execution ex ON ex.activity_id=b.id
 LEFT JOIN activity_execution_record lastRec ON lastRec.activity_id=b.id AND lastRec.revision=ex.latest
 LEFT JOIN activity_execution_record s ON s.activity_id=b.id AND s.revision=ex.summaryRev
 LEFT JOIN activity_feedback_snapshot ai ON ai.activity_id=b.id
 LEFT JOIN activity_archive ar ON ar.activity_id=b.id LEFT JOIN amendments m ON m.activity_id=b.id
 LEFT JOIN (SELECT activity_id,COUNT(DISTINCT batch_no) delays FROM activity_change_log WHERE change_type='POSTPONE' GROUP BY activity_id) l ON l.activity_id=b.id
 LEFT JOIN (SELECT activity_id,COUNT(*) exceptions,SUM(status IN ('PENDING','PROCESSING')) unresolved FROM business_exception GROUP BY activity_id) z ON z.activity_id=b.id
 LEFT JOIN (SELECT activity_id,COUNT(*) materials FROM activity_result GROUP BY activity_id) res ON res.activity_id=b.id
 ORDER BY b.yr DESC,b.id DESC
        """;
    private static final String MONEY="""
        SELECT f.activity_id id,f.approved_amount approved,f.used_amount spent,
          """ + FundService.AVAILABLE_SQL + " AS available," + """
          COALESCE(pay.writtenOff,0) writtenOff
        FROM activity_fund_application f LEFT JOIN (
          SELECT e.fund_id,SUM(p.amount) writtenOff FROM activity_expense_payment p
          JOIN activity_expense e ON e.id=p.doc WHERE e.kind='CLAIM' GROUP BY e.fund_id
        ) pay ON pay.fund_id=f.id
        WHERE f.activity_id IN (:ids) AND (f.approve_time IS NOT NULL OR f.approved_amount>0) AND
        """;
    private static final String NA="数据不足",OK="正常",GOOD="优秀",WARN="需关注",BAD="存在问题";
    private static int n(Map<String,Object> r,String k){
        return r.get(k) instanceof Number v?v.intValue():0;
    }
    static BigDecimal rate(Object value,Object base){
        if(value==null||base==null||new BigDecimal(base.toString()).signum()<=0)return null;
        return new BigDecimal(value.toString()).movePointRight(2).divide(new BigDecimal(base.toString()),2,RoundingMode.HALF_UP);
    }
    private static String grade(BigDecimal pct){
        if(pct==null)return NA;
        return pct.intValue()>=90?GOOD:pct.intValue()>=75?OK:pct.intValue()>=60?WARN:BAD;
    }
    static void evaluate(Map<String,Object> r,Map<String,Object> fund,boolean financeOnly){
        Map<String,String> states=new LinkedHashMap<>();
        if(!financeOnly){
            int status=n(r,"status");
            boolean finished=status==4||status==6;
            r.put("signupRate",rate(r.get("registered"),r.get("planned")));
            var attendance=rate(r.get("attended"),r.get("registered"));
            r.put("attendanceRate",attendance);
            var effective=rate(r.get("effective"),r.get("registered"));
            r.put("effectiveRate",effective);
            if ("CHECK_IN_OUT".equals(r.get("attendanceMode"))) {
                r.put("checkoutRate",rate(r.get("checkedOut"),r.get("attended")));
                r.put("notOut",n(r,"attended")-n(r,"checkedOut"));
            } else r.remove("checkedOut");
            states.put("参与质量",finished?grade(effective):NA);
            var completion=rate(r.get("completedStages"),r.get("plannedStages"));
            r.put("completion",completion);
            states.put("活动完成",finished?grade(completion):NA);
            var satisfaction=rate(r.get("satisfied"),r.get("ratings"));
            r.put("satisfaction",satisfaction);
            states.put("学生满意度",grade(satisfaction));
            boolean passed="PASSED".equals(r.get("acceptance"));
            boolean archived=r.get("archivedAt")!=null;
            states.put("组织管理",n(r,"overdue")>0||"RECTIFY".equals(r.get("acceptance"))?BAD:
                status==5||n(r,"unresolved")>0||n(r,"delays")>0||n(r,"majorChanges")>0?WARN:
                passed&&n(r,"corrections")==0?GOOD:status>=2?OK:NA);
            states.put("活动成果",!finished?NA:archived&&n(r,"complete")==0?BAD:
                n(r,"materials")==0||r.get("summaryRev")==null?WARN:passed&&archived?GOOD:OK);
        }
        if(fund!=null){
            var pct=rate(fund.get("spent"),fund.get("approved"));
            boolean over=((BigDecimal)fund.get("spent")).compareTo((BigDecimal)fund.get("approved"))>0;
            fund.put("executionRate",pct);fund.put("over",over);
            r.put("fund",fund);
            states.put("经费执行",over?BAD:pct==null?NA:OK);
        }else if(financeOnly||Boolean.TRUE.equals(r.get("financialAccess")))states.put("经费执行",NA);
        r.put("states",states);
        r.put("quality",states.containsValue(BAD)?BAD:states.containsValue(WARN)?WARN:
            states.containsValue(OK)?OK:states.containsValue(GOOD)?GOOD:NA);
    }

    @GetMapping
    @RequiresPermission("quality:view")
    @RequiresRole(value={"ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Result<?> query(@RequestParam(required=false) Integer year,@RequestParam(required=false) Long host,
            @RequestParam(required=false) Long type,@RequestParam(required=false) Integer status,
            @RequestParam(required=false) Long id,@RequestParam(required=false) String quality,
            @RequestParam(defaultValue="1") int page){
        var ctx=permissions.current();
        var args=new HashMap<String,Object>();
        args.put("uid",SecurityUtils.getUserId());args.put("org",ctx.currentOrganizationId());
        args.put("ownerHere",ctx.currentOrganizationId()!=null&&permissions.hasCurrentRole("ACTIVITY_OWNER"));
        args.put("legacy",true);
        args.put("approver",permissions.hasCurrentRole("FINANCE_APPROVER"));
        args.put("manager",permissions.hasCurrentRole("FINANCE_MANAGER"));
        args.put("year",year);args.put("type",type);args.put("status",status);args.put("host",host);args.put("id",id);
        boolean finance="FINANCE".equals(SecurityUtils.getLoginUser().activeWorkspace);
        String scope;
        if(SecurityUtils.hasRole("STUDENT"))throw new BusinessException(403,"无质量分析权限");
        boolean custom=DynamicAccess.custom(SecurityUtils.getLoginUser().activeWorkspace);
        if(custom)scope=DynamicAccess.current().predicate("quality:view","h.organization_id","a.creator_id",args);
        else if(finance)scope="EXISTS(SELECT 1 FROM activity_fund_application f WHERE f.activity_id=a.id AND ("+WorkspaceService.FINANCE_SCOPE+"))";
        else if(SecurityUtils.hasRole("ACTIVITY_OWNER"))scope=WorkspaceService.PERSONAL;
        else if(permissions.hasCurrentRole("ADMIN")){
            var ids=permissions.dataRange().organizationIds();
            args.put("scope",ids.isEmpty()?Set.of(-1L):ids);
            scope="h.organization_id IN (:scope)";
        }else throw new BusinessException(403,"无质量分析权限");
        String sql=METRICS.replace("/*scope*/",scope).replace("/*effective*/",AttendanceSessionService.EFFECTIVE_SQL);
        if(finance)sql=sql.substring(0,sql.indexOf(", participation AS"))+" SELECT id,title,status,yr,typeId,category,hostId,host,college,department FROM base ORDER BY id DESC";
        var rows=db.queryForList(sql,args);
        if(id!=null&&rows.isEmpty())throw new BusinessException(403,"无权查看该活动");
        Map<Long,Map<String,Object>> money=new HashMap<>();
        if((finance)&&!rows.isEmpty()){
            args.put("ids",rows.stream().map(r->r.get("id")).toList());
            db.queryForList(MONEY+"("+WorkspaceService.FINANCE_SCOPE+")",args)
                .forEach(r->money.put((Long)r.get("id"),r));
        }
        for(var row:rows){
            if(custom){row.remove("feedback");row.remove("deviation");row.remove("applicationId");}
            row.put("financialAccess",finance);
            evaluate(row,money.get(row.get("id")),finance);
        }
        Map<Object,Object> hosts=new LinkedHashMap<>(),types=new LinkedHashMap<>();
        var years=new TreeSet<Integer>();
        for(var r:rows){
            if(r.get("hostId")!=null)hosts.put(r.get("hostId"),r.get("host"));
            types.put(r.get("typeId"),r.get("category"));
            years.add(n(r,"yr"));
        }
        if(quality!=null&&!quality.isBlank())rows.removeIf(r->!quality.equals(r.get("quality")));
        Map<String,Map<String,int[]>> groups=new LinkedHashMap<>();
        for(String key:List.of("college","department","category","yr")){
            var grouped=new TreeMap<String,int[]>();
            for(var row:rows){
                if(row.get(key)==null)continue;
                String label=row.get(key).toString();
                if(key.equals("department"))label=row.get("college")+" / "+label;
                int[] counts=grouped.computeIfAbsent(label,k->new int[3]);
                counts[0]++;
                if(Set.of(WARN,BAD).contains(row.get("quality")))counts[1]++;
                if(GOOD.equals(row.get("quality")))counts[2]++;
            }
            groups.put(key,grouped);
        }
        return Result.success(Map.of("hosts",hosts,"types",types,"years",years,"total",rows.size(),"groups",groups,"rows",rows.stream().skip(Math.max(0L,page-1L)*15).limit(15).toList()));
    }
}