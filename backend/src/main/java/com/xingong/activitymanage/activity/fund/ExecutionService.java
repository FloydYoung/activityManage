package com.xingong.activitymanage.activity.fund;
import com.xingong.activitymanage.common.security.DynamicAccess;

import com.xingong.activitymanage.activity.application.*;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;
import static com.xingong.activitymanage.activity.fund.FundModels.*;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.system.file.FileAccessService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDateTime;
import static com.xingong.activitymanage.activity.fund.FundService.id;
import static com.xingong.activitymanage.activity.fund.ExpenseService.field;

@Service
@org.springframework.scheduling.annotation.EnableScheduling
public class ExecutionService {
    private final JdbcTemplate db;
    private final OrganizationPermissionService permissions;
    private final ActivityMapper activities;
    private final ActivityOrganizationService owners;
    private final ApplicationFiles files;
    private final FileAccessService access;
    private final ExpenseService expenses;
    private final ObjectMapper json;
    private final NoticeService notices;
    private final com.xingong.activitymanage.system.service.SpecialGrantService grants;
    public ExecutionService(JdbcTemplate db,OrganizationPermissionService permissions,ActivityMapper activities,
            ActivityOrganizationService owners,ApplicationFiles files,FileAccessService access,ExpenseService expenses,
            ObjectMapper json,NoticeService notices,com.xingong.activitymanage.system.service.SpecialGrantService grants){
        this.grants=grants;
        this.db=db;this.permissions=permissions;this.activities=activities;this.owners=owners;this.files=files;
        this.access=access;this.expenses=expenses;this.json=json;this.notices=notices;
    }
    private String encode(Object value){
        try{return json.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException(e);}
    }
    private JsonNode parse(Object value){
        try{return json.readTree(value.toString());}catch(Exception e){throw new IllegalStateException(e);}
    }
    private Map<String,Object> first(String sql,Object... args){
        var rows=db.queryForList(sql,args);
        return rows.isEmpty()?new LinkedHashMap<>():rows.get(0);
    }
    private Long user(){return SecurityUtils.getUserId();}
    private boolean school(){return local() && "SCHOOL".equals(SecurityUtils.getLoginUser().activeWorkspace);}
    private boolean global(){return SecurityUtils.hasRole("ADMIN");}
    private Long current(){return permissions.current().currentOrganizationId();}
    private boolean local(){return permissions.hasCurrentRole("ADMIN");}
    private static final String HEAD="""
        SELECT a.id,a.activity_name,a.creator_id,a.status,a.type_id,t.type_name,u.real_name owner_name,
          h.organization_id host,o.org_name,COALESCE(e.revision,0) revision,
          IF(a.status=6,'ARCHIVED',COALESCE(e.stage,'OPEN')) stage,e.reviewer_org,e.assignee,e.deadline,e.route
        FROM activity a JOIN sys_user u ON u.id=a.creator_id LEFT JOIN activity_type t ON t.id=a.type_id
        LEFT JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        LEFT JOIN organization o ON o.id=h.organization_id
        LEFT JOIN activity_execution_record e ON e.activity_id=a.id AND e.revision=(
          SELECT MAX(x.revision) FROM activity_execution_record x WHERE x.activity_id=a.id)
        WHERE a.status IN(2,3,4,6)
        """;
    private boolean visible(Map<String,Object> row){
        return visible(row,local()&&permissions.canManageOrganization((Long)row.get("host")));
    }
    private boolean visible(Map<String,Object> row,boolean manage){
        if(SecurityUtils.hasRole("STUDENT") || global()) return false;
        long key=id(row,"id");
        boolean owner=user()==id(row,"creator_id") && owners.isAuthorizedOwner(activities.selectById(key));

        boolean assigned=manage&&local()&&current()!=null&&current().equals(row.get("reviewer_org"));
        boolean review="PENDING".equals(row.get("stage")) && (assigned || manage&&school()&&row.get("reviewer_org")==null)
            && independent(row);
        row.put("owner",owner);row.put("review",review);row.put("manage",manage && !"DEPARTMENT".equals(SecurityUtils.getLoginUser().activeWorkspace));
        return manage||owner;
    }
    private boolean independent(Map<String,Object> row){
        long key=id(row,"id");
        return user()!=id(row,"creator_id") && first("""
             SELECT id FROM activity_execution_record WHERE activity_id=? AND actor=? AND action IN ('SUMMARY','RESUBMIT')
             UNION SELECT id FROM activity_application WHERE activity_id=? AND creator_id=?
             """,key,user(),key,user()).isEmpty();
    }
    boolean canRead(long key){
        var row=first(HEAD+" AND a.id=?",key);
        return !row.isEmpty()&&visible(row);
    }
    private Map<String,Object> head(long key){
        var row=first(HEAD+" AND a.id=?",key);
        if(row.isEmpty() || !visible(row)) throw new BusinessException(403,"无权查看活动执行资料");
        return row;
    }
    public List<Map<String,Object>> list(){
        if(SecurityUtils.hasRole("STUDENT") || global() || (!local() && !SecurityUtils.hasRole("ACTIVITY_OWNER")))
            throw new BusinessException(403,"无权查看活动总结");
        if(local() && !global()){
            var ids=permissions.dataRange().organizationIds();
            if(ids.isEmpty())return List.of();
            String placeholders=String.join(",",Collections.nCopies(ids.size(),"?"));
            var scoped=db.queryForList(HEAD+" AND h.organization_id IN ("+placeholders+") ORDER BY a.id DESC",ids.toArray());
            scoped.forEach(r->visible(r,true));
            return scoped;
        }
        var rows=db.queryForList(HEAD+" ORDER BY a.id DESC");
        rows.removeIf(r->!visible(r));
        return rows;
    }
    public record Rule(long typeId,boolean school,Long extra,boolean finance,boolean delegate){}
    public Map<String,Object> rules(){
        check(global(),"仅全局管理员可配置");
        return Map.of("types",db.queryForList("SELECT t.id,t.type_name,r.* FROM activity_type t LEFT JOIN activity_acceptance_rule r ON r.type_id=t.id"),
                "orgs",db.queryForList("SELECT id,org_name FROM organization WHERE status=1"));
    }
    public void save(Rule r){
        check(global(),"仅全局管理员可配置");
        if(r.extra()!=null)check(!first("SELECT id FROM organization WHERE id=? AND status=1",r.extra()).isEmpty(),"额外验收组织不可用");
        db.update("""
            INSERT INTO activity_acceptance_rule VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE
            school_review=VALUES(school_review),extra_org=VALUES(extra_org),require_close=VALUES(require_close),org_archive=VALUES(org_archive)
            """,r.typeId(),r.school(),r.extra(),r.finance(),r.delegate());
    }
    private Map<String,Object> rule(long type){
        return first("SELECT * FROM activity_acceptance_rule WHERE type_id=?",type);
    }
    private static boolean flag(Map<String,Object> rule,String key){
        return Boolean.TRUE.equals(rule.get(key))||"1".equals(String.valueOf(rule.get(key)));
    }
    private Map<String,Object> finance(long key){
        var f=first("""
            SELECT f.*,approved_amount-used_amount-awaiting_amount available FROM activity_fund_application f WHERE activity_id=?
            """,key);
        if(f.isEmpty() || (!Set.of("APPROVED","PENDING","ADJUSTING").contains(f.get("application_status"))
                && new java.math.BigDecimal(Objects.toString(f.get("approved_amount"),"0")).signum()==0))
            return Map.of("state","无需报销","open",0,"closed",true);
        long fund=id(f,"id");
        var result=new LinkedHashMap<String,Object>(expenses.totals(fund,f));
        boolean closed=!first("SELECT id FROM activity_expense WHERE closed_fund=?",fund).isEmpty();
        var open=db.queryForList("SELECT id,kind,stage FROM activity_expense WHERE fund_id=? AND stage IN ('PENDING','APPROVED','IN_PROGRESS')",fund);
        result.put("state",closed?"已结算":"未结算");result.put("closed",closed);
        result.put("pending",open);result.put("fundId",fund);
        result.put("open",open.size()+(Set.of("PENDING","ADJUSTING").contains(f.get("application_status"))?1:0));
        return result;
    }
    private Map<String,Object> materials(long key){
        var m=new LinkedHashMap<String,Object>();
        m.put("activity",first("SELECT * FROM activity WHERE id=?",key));
        m.put("orgs",db.queryForList("SELECT h.*,o.org_name FROM activity_organization h JOIN organization o ON o.id=h.organization_id WHERE activity_id=?",key));
        m.put("results",db.queryForList("SELECT r.*,s.original_name,s.content_type FROM activity_result r JOIN sys_file s ON s.id=r.file_id WHERE activity_id=?",key));
        m.put("stats",first(com.xingong.activitymanage.activity.service.AttendanceSessionService.SUMMARY_SQL,key));
        var p=first("SELECT * FROM activity_application WHERE activity_id=?",key);
        m.put("plan",p);
        if(!p.isEmpty()){
            var h=first("SELECT snapshot FROM activity_application_history WHERE application_id=? AND revision=?",p.get("id"),p.get("revision"));
            if(!h.isEmpty())m.put("form",parse(h.get("snapshot")).path("form").deepCopy());
            m.put("approvals",db.queryForList("""
                SELECT i.application_version,n.node_name,n.organization_name,r.* FROM activity_approval_instance i
                JOIN activity_approval_node n ON n.instance_id=i.id JOIN activity_approval_record r ON r.node_id=n.id
                WHERE i.application_id=? ORDER BY r.id
                """,p.get("id")));
        }
        m.put("changes",db.queryForList("SELECT * FROM activity_change_log WHERE activity_id=? ORDER BY id",key));
        m.put("audit",db.queryForList("SELECT * FROM activity_audit WHERE activity_id=?",key));
        m.put("finance",finance(key));
        var ai=first("SELECT analysis FROM activity_feedback_snapshot WHERE activity_id=?",key);
        if(!ai.isEmpty())m.put("feedback",parse(ai.get("analysis")));
        return m;
    }
    // Sanitize response copies only. Persisted summary and archive snapshots stay intact.
    static void hideFinance(JsonNode snapshot){
        if (!(snapshot instanceof ObjectNode m)) return;
        m.remove(List.of("payments","documents"));
        if(m.get("finance") instanceof ObjectNode f) f.retain("state","closed","open");
        if(m.get("plan") instanceof ObjectNode plan) plan.remove("total_budget");
        if(m.get("form") instanceof ObjectNode form) form.remove(List.of("budget","budgets","totalBudget"));
    }
    public Map<String,Object> detail(long key){
        var row=head(key);
        var archive=first("SELECT snapshot,created,operator_id FROM activity_archive WHERE activity_id=?",key);
        row.put("archive",archive);
        var materials=materials(key);
        var history=db.queryForList("""
            SELECT e.*,u.real_name operator_name,o.org_name,s.original_name FROM activity_execution_record e
            JOIN sys_user u ON u.id=e.actor LEFT JOIN organization o ON o.id=e.reviewer_org
            LEFT JOIN sys_file s ON s.id=e.file_id WHERE e.activity_id=? ORDER BY e.revision DESC
            """,key);
        row.put("history",history);
        row.put("materials",materials);
        if(!Boolean.TRUE.equals(row.get("owner")) || !permissions.hasCurrentRole("ACTIVITY_OWNER")){
            JsonNode view=json.valueToTree(materials);
            hideFinance(view);
            row.put("materials",view);
            if(archive.get("snapshot")!=null){
                var saved=parse(archive.get("snapshot"));
                hideFinance(saved);
                archive.put("snapshot",encode(saved));
            }
            for(var event:history) if(event.get("payload")!=null){
                var body=parse(event.get("payload"));
                hideFinance(body.path("snapshot"));
                event.put("payload",encode(body));
            }
        }
        row.put("canArchive",Boolean.TRUE.equals(row.get("manage"))&&(school()||flag(rule(id(row,"type_id")),"org_archive")));
        row.put("userId",user());
        return row;
    }
    public String result(long key,long file){
        head(key);
        check(!first("SELECT id FROM activity_result WHERE activity_id=? AND file_id=?",key,file).isEmpty(),"成果不存在");
        return access.signedUrl(file);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public String resultForReview(long key,long file,long grant){
        requireReviewGrant(key,grant);
        check(!first("SELECT id FROM activity_result WHERE activity_id=? AND file_id=?",key,file).isEmpty(),"成果不存在");
        return access.signedUrl(file);
    }
    private void requireReviewGrant(long key,long grant){
        grants.use(grant,key,"查看");
        check(!first("SELECT id FROM special_grant_active WHERE id=? AND activity_id=? AND kind='ACCEPTANCE_HANDLE'",
                grant,key).isEmpty(),"无权访问该验收材料");
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public FileAccessService.AuthorizedFile evidence(long key,long file,long grant){
        requireReviewGrant(key,grant);
        check(!first("SELECT id FROM activity_execution_record WHERE activity_id=? AND file_id=? AND action IN ('SUMMARY','RESUBMIT')",
                key,file).isEmpty(),"无权访问该验收材料");
        return files.load(file);
    }
    public FileAccessService.AuthorizedFile download(long key,long file){
        head(key);
        check(!first("SELECT id FROM activity_execution_record WHERE activity_id=? AND file_id=?",key,file).isEmpty(),"附件不存在");
        return files.load(file);
    }
    public void protectSubmittedResult(long key,long file){
        check(first("""
            SELECT id FROM activity_execution_record WHERE activity_id=? AND action IN ('SUMMARY','RESUBMIT')
              AND JSON_CONTAINS(payload,JSON_OBJECT('file_id',CAST(? AS UNSIGNED)),'$.snapshot.results')
            LIMIT 1 FOR UPDATE
            """,key,file).isEmpty(),"该照片已关联历史总结，请追加补充材料，不能删除原件");
    }

    public void requireMutable(long key){
        var last=first("SELECT stage FROM activity_execution_record WHERE activity_id=? ORDER BY revision DESC LIMIT 1 FOR UPDATE",key);
        check(last.isEmpty()||!Set.of("PENDING","PASSED").contains(last.get("stage")),"总结已提交，仅退回补充期间可追加成果");
    }
    @Transactional
    public void remember(long key,Object analysis){
        var a=activities.selectByIdForUpdate(key);
        if(a!=null&&a.getStatus()!=6)db.update("""
            INSERT INTO activity_feedback_snapshot(activity_id,analysis) VALUES(?,?)
            ON DUPLICATE KEY UPDATE analysis=VALUES(analysis),generated_at=NOW()
            """,key,encode(analysis));
    }

    private List<Long> admins(Long org,long key){
        if(org==null)org=db.queryForObject("SELECT id FROM organization WHERE org_type='SCHOOL' AND status=1",Long.class);
        String sql=
            """
            SELECT g.user_id FROM org_builtin_assignment g JOIN builtin_org_role r ON r.id=g.role_id
            JOIN sys_user_organization m ON m.user_id=g.user_id AND m.organization_id=g.organization_id
            JOIN organization o ON o.id=m.organization_id JOIN sys_user u ON u.id=g.user_id
            WHERE r.role_code='ADMIN' AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW()) AND m.status=1 AND o.status=1 AND u.status=1 AND g.organization_id=?
            """;
        sql+=" AND g.user_id NOT IN (SELECT creator_id FROM activity WHERE id=? UNION SELECT creator_id FROM activity_application WHERE activity_id=? UNION SELECT actor FROM activity_execution_record WHERE activity_id=? AND action IN ('SUMMARY','RESUBMIT'))";
        return db.queryForList(sql,Long.class,new Object[]{org,key,key,key});
    }
    private ObjectNode route(Map<String,Object> row){
        var cfg=rule(id(row,"type_id"));
        var result=json.createObjectNode();
        var steps=result.putArray("steps");
        Long host=(Long)row.get("host");
        check(host!=null,"请先核实并配置活动主办组织，再提交总结");
        var o=first("SELECT * FROM organization WHERE id=? AND status=1",host);
        check(!o.isEmpty(),"主办组织无效");
        // 首验始终归主办组织，只有配置规则可以增加节点。
        steps.add(host);
        var school=first("SELECT id FROM organization WHERE org_type='SCHOOL' AND status=1");
        if(flag(cfg,"school_review")) check(!school.isEmpty(),"学校组织无效");
        long root=school.isEmpty()?0:id(school,"id");
        result.put("school",root);
        if(cfg.get("extra_org")!=null && id(cfg,"extra_org")!=host)steps.add(id(cfg,"extra_org"));
        if(flag(cfg,"school_review")&&host!=root&&!Objects.equals(cfg.get("extra_org"),root))steps.add(root);
        for(var step:steps) check(!admins(step.asLong(),id(row,"id")).isEmpty(),
                "验收节点缺少有效且无需回避的管理员，请检查组织 #"+step.asLong());
        return result;
    }
    static void validate(JsonNode form){
        try{
            var start=LocalDateTime.parse(field(form,"start"));
            var end=LocalDateTime.parse(field(form,"end"));
            check(start.isBefore(end)&&!end.isAfter(LocalDateTime.now()),"请填写实际发生的时间段");
        }catch(java.time.format.DateTimeParseException e){throw new BusinessException("实际时间无效");}
        check(form.path("count").canConvertToInt()&&form.path("count").isIntegralNumber()&&form.path("count").asInt()>=0,"参与人数无效");
        for(String k:List.of("location","leader","content","difference","problem","solution"))
            check(!form.path(k).asText("").isBlank(),"请填写完整执行情况");
    }
    static void requireEvidence(List<?> results,List<?> previous,MultipartFile file){
        check(!results.isEmpty() || !previous.isEmpty() || (file!=null && !file.isEmpty()),
                "请上传活动现场照片，或随总结附上证明材料");
    }

    static void summaryAllowed(long status,boolean owner,String stage,boolean retry){
        check(status==4&&owner&&(retry?"RECTIFY".equals(stage):"OPEN".equals(stage)),"仅已结束活动的负责人可按当前流程提交总结");
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void act(long key,ObjectNode data,MultipartFile file){
        actWithGrant(key,data,file,null);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void actWithGrant(long key,ObjectNode data,MultipartFile file,Long grantId){
        var a=activities.selectByIdForUpdate(key);
        Long delegate=null;
        Map<String,Object> row;
        check(a!=null,"活动不存在");
        if(DynamicAccess.custom(com.xingong.activitymanage.common.security.SecurityUtils.getLoginUser().activeWorkspace)){
            if(grantId!=null||!"EXECUTE".equals(field(data,"action")))throw DynamicAccess.denied();
            owners.requireCustomOwner(a,"execution:manage");
            row=first(HEAD+" AND a.id=?",key);
            check(!row.isEmpty(),"活动不可操作");
            row.put("owner",true);
        }else if(grantId==null)row=head(key);
        else {
            delegate=grants.use(grantId,key,field(data,"action"));
            row=first(HEAD+" AND a.id=?",key);
            check(!row.isEmpty(),"活动不可操作");
            row.put("owner",false);
            row.put("review","PENDING".equals(row.get("stage")) && independent(row));
        }
        long version=id(row,"revision"),creator=id(row,"creator_id");
        check(version==data.path("revision").asLong(-1),"已有新记录，请刷新");
        boolean owner=Boolean.TRUE.equals(row.get("owner"));
        String op=field(data,"action"),stage=row.get("stage").toString();
        var form=data.withObject("/form");
        for (String keyName:List.of("start","end","deadline")) {
            if (!form.path(keyName).asText("").isBlank()) {
                try {
                    var minute=LocalDateTime.parse(form.get(keyName).asText().replace(' ','T')).withSecond(0).withNano(0);
                    form.put(keyName,minute.toString());
                } catch (java.time.format.DateTimeParseException e) { throw new BusinessException("业务时间格式无效"); }
            }
        }
        var payload=json.createObjectNode();
        payload.set("form",form);
        if(delegate!=null)payload.put("organization",delegate).put("grantId",grantId);
        var path=row.get("route")==null?json.createObjectNode():(ObjectNode)parse(row.get("route"));
        Long target=(Long)row.get("reviewer_org"),assigned=null;
        LocalDateTime due=null;
        switch(op){
            case "EXECUTE" -> {
                check((owner || delegate!=null) && "OPEN".equals(stage),"总结提交后仅可按验收意见补充材料");
                validate(form);field(form,"phase");
                assigned=(Long)row.get("assignee");
                if(row.get("deadline")!=null)due=LocalDateTime.parse(row.get("deadline").toString().replace(' ','T'));
            }
            case "SUMMARY","RESUBMIT" -> {
                boolean retry=op.equals("RESUBMIT");
                summaryAllowed(a.getStatus(),owner,stage,retry);
                validate(form);
                for(String k:List.of("completion","organization","outcomes","effect","improvement"))
                    check(!form.path(k).asText("").isBlank(),"请补全总结");
                if(retry)field(form,"rectification");
                path=route(row);
                path.put("position",0);
                target=path.path("steps").get(0).asLong();
                if(target==0)target=null;
                var snapshot=materials(key);
                var prior=db.queryForList("""
                    SELECT e.revision,e.file_id,s.original_name FROM activity_execution_record e
                    JOIN sys_file s ON s.id=e.file_id WHERE e.activity_id=? AND e.action IN ('SUMMARY','RESUBMIT')
                    ORDER BY e.revision
                    """,key);
                snapshot.put("previousEvidence",prior);
                requireEvidence((List<?>)snapshot.get("results"),prior,file);
                payload.set("snapshot",json.valueToTree(snapshot));
                stage="PENDING";
            }
            case "PASS","ESCALATE","RETURN","FAIL" -> {
                check(a.getStatus()==4 && Boolean.TRUE.equals(row.get("review")),"无权验收或本人须回避");
                check(form.path("opinion").isTextual() && !form.path("opinion").asText().isBlank(),"请填写具体验收意见");
                field(form,"opinion");
                payload.put("reviewedOrg",target);
                if(op.equals("RETURN")||op.equals("FAIL")){
                    form.put("assignee",creator);
                    assigned=creator;
                    if(!form.path("deadline").asText("").isBlank()){
                        due=LocalDateTime.parse(field(form,"deadline"));
                        check(due.isAfter(LocalDateTime.now()),"补充期限须晚于现在");
                    }
                    stage="RECTIFY";
                }else{
                    var steps=path.withArray("steps");
                    int next=path.path("position").asInt()+1;
                    if(op.equals("ESCALATE")){
                        long school=path.path("school").asLong();
                        check(school>0 && next<steps.size() && steps.get(next).asLong()==school,
                                "当前验收规则未指定下一步为学校复核");
                    }
                    path.put("position",next);
                    if(next>=steps.size()){stage="PASSED";target=null;}
                    else target=steps.get(next).asLong();
                }
                String title=switch(stage){
                    case "RECTIFY" -> "请补充活动总结及成果材料";
                    case "PASSED" -> "活动成果验收通过";
                    default -> "活动成果已进入复核";
                };
                notices.sendAfterCommit(creator,"ACCEPTANCE_RESULT",title,a.getActivityName()+" · "+field(form,"opinion"),"EXECUTION",key);
            }
            case "CORRECTION" -> {
                check(school() && Boolean.TRUE.equals(row.get("manage")) && "ARCHIVED".equals(stage),"仅校级管理员可登记归档更正");
                field(form,"reason");field(form,"content");
            }
            default -> throw new BusinessException("无效操作");
        }
        Long attachment=file==null||file.isEmpty()?null:files.save("其他",file);
        db.update("""
            INSERT INTO activity_execution_record(activity_id,revision,action,stage,actor,payload,route,reviewer_org,assignee,deadline,file_id)
            VALUES(?,?,?,?,?,?,?,?,?,?,?)
            """,key,version+1,op,stage,user(),encode(payload),encode(path),target,assigned,due,attachment);
        if(stage.equals("PENDING")){
            var users=admins(target,key);
            check(!users.isEmpty(),"当前节点没有可用的非申请人管理员");
            notices.sendAfterCommit(users,"ACCEPTANCE_PENDING","活动成果待验收",a.getActivityName(),"EXECUTION",key);
        }
    }
    // 整改临期及超期统一由 AlertSchedule 扫描，避免两个定时器重复发送。
    public void requireArchive(Activity a){
        long key=a.getId();
        var cfg=rule(a.getTypeId());
        if(a.getStatus()==4){
            var row=head(key);
            check((school()||flag(cfg,"org_archive"))&&Boolean.TRUE.equals(row.get("manage")),"无正式归档权限");
            check("PASSED".equals(row.get("stage")),"请先完成总结和验收");
        }
        var f=finance(key);
        check(id(f,"open")==0,"存在未处理采购、报销、核销或经费审批");
        check(Boolean.TRUE.equals(f.get("closed")),"请先完成财务结算");
    }
    public void freeze(long key){
        var m=materials(key);
        m.put("execution",db.queryForList("SELECT id,revision,action,file_id FROM activity_execution_record WHERE activity_id=?",key));
        m.put("registrations",db.queryForList("SELECT id,student_id,status FROM registration WHERE activity_id=?",key));
        m.put("attendance",db.queryForList("SELECT t.* FROM attendance t JOIN registration r ON r.id=t.registration_id WHERE r.activity_id=?",key));
        m.put("bookings",db.queryForList("SELECT * FROM venue_booking WHERE activity_id=?",key));
        m.put("versions",db.queryForList("SELECT h.application_id,h.revision FROM activity_application_history h JOIN activity_application p ON p.id=h.application_id WHERE p.activity_id=?",key));
        m.put("documents",db.queryForList("SELECT e.id,e.kind,e.stage,e.file_id FROM activity_expense e JOIN activity_fund_application f ON f.id=e.fund_id WHERE f.activity_id=?",key));
        m.put("payments",db.queryForList("SELECT p.id,p.doc FROM activity_expense_payment p JOIN activity_expense e ON e.id=p.doc JOIN activity_fund_application f ON f.id=e.fund_id WHERE f.activity_id=?",key));
        db.update("INSERT INTO activity_archive(activity_id,operator_id,snapshot) VALUES(?,?,?)",key,user(),encode(m));
    }
}
