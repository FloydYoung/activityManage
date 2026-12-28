package com.xingong.activitymanage.activity.fund;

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

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class FundService {
    private final JdbcTemplate db;
    private final OrganizationPermissionService permissions;
    private final ActivityMapper activities;
    private final ActivityOrganizationService owners;
    private final ApplicationFiles files;
    private final ObjectMapper json;
    private final org.springframework.context.ApplicationEventPublisher events;
    static final String APPROVER="FINANCE_APPROVER", MANAGER="FINANCE_MANAGER";

    public FundService(JdbcTemplate db,OrganizationPermissionService permissions,ActivityMapper activities,
                       ActivityOrganizationService owners,ApplicationFiles files,ObjectMapper json,
                       org.springframework.context.ApplicationEventPublisher events) {
        this.db=db; this.permissions=permissions; this.activities=activities; this.owners=owners;
        this.files=files; this.json=json; this.events=events;
    }

    Long uid(){ return SecurityUtils.getUserId(); }
    Long org(){ return permissions.current().currentOrganizationId(); }
    boolean admin(){ return SecurityUtils.hasRole("ADMIN"); }
    String encode(Object data){
        try { return json.writeValueAsString(data); }
        catch(Exception e){ throw new IllegalStateException(e); }
    }
    private ApprovalRule decode(String data){
        try { return json.readValue(data,ApprovalRule.class); }
        catch(Exception e){ throw new IllegalStateException(e); }
    }
    Map<String,Object> one(String sql,Object... args){
        var rows=db.queryForList(sql,args);
        check(rows.size()==1,"记录不存在或状态不符合要求");
        return rows.get(0);
    }
    void update(String sql,Object... args){
        check(db.update(sql,args)==1,"数据已变化，请刷新后重试");
    }
    Long lastId(){ return db.queryForObject("SELECT LAST_INSERT_ID()",Long.class); }
    static long id(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    static BigDecimal amount(Map<String,Object> row,String key){return (BigDecimal)row.get(key);}
    private static void limit(Map<String,Object> f,BigDecimal value){
        floor(value,amount(f,"paid_amount"),amount(f,"used_amount").add(amount(f,"awaiting_amount")));
    }
    private static final String GRANT_SQL="""
        SELECT g.user_id FROM org_builtin_assignment g JOIN builtin_org_role r ON r.id=g.role_id
        JOIN sys_user_organization m ON m.organization_id=g.organization_id AND m.user_id=g.user_id
        JOIN sys_user u ON u.id=g.user_id JOIN organization o ON o.id=g.organization_id
        WHERE m.status=1 AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW()) AND u.status=1 AND o.status=1 AND g.organization_id=? AND r.role_code=?
        """;
    boolean has(String role){
        return "FINANCE".equals(SecurityUtils.getLoginUser().activeWorkspace) && org()!=null && permissions.hasCurrentRole(role)
                && !db.queryForList(GRANT_SQL+" AND g.user_id=?",org(),role,uid()).isEmpty();
    }
    List<Long> recipients(long organization,long creator,long submitter){
        var ids=db.queryForList(GRANT_SQL+" AND g.user_id NOT IN (?,?)",Long.class,organization,APPROVER,creator,submitter);
        check(!ids.isEmpty(),"节点缺少有效且无需回避的财务审批人员，请联系管理员");
        return ids;
    }
    void notice(long fund,List<Long> users,String type,String title){
        events.publishEvent(new FundNotification.Message(fund,users,"FUND_"+type,title,"经费台账 #"+fund+" · "+title));
    }
    public record RuleRow(long id,ApprovalRule rule) {}
    private List<RuleRow> definitions(){
        return db.query("SELECT id,definition FROM activity_fund_approval_rule ORDER BY id",
                (r,i)->new RuleRow(r.getLong(1),decode(r.getString(2))));
    }
    public List<RuleRow> rules(){
        check(admin(),"仅全局管理员可配置财务规则");
        return definitions();
    }
    public void save(ApprovalRule r){
        check(admin() && !r.allowGlobal() && !r.allowWithdraw(),"财务审批必须按组织授权办理");
        check(r.max()==null || r.max().compareTo(r.min())>0,"上限必须大于下限");
        if(r.activityTypeId()!=null) one("SELECT id FROM activity_type WHERE id=?",r.activityTypeId());
        for(var s:r.steps()) if(s.organizationId()!=null)
            one("SELECT id FROM organization WHERE id=? AND org_type=? AND status=1",s.organizationId(),s.type());
        if(r.id()==null) update("INSERT INTO activity_fund_approval_rule(definition) VALUES(?)",encode(r));
        else update("UPDATE activity_fund_approval_rule SET definition=? WHERE id=?",encode(r),r.id());
    }
    RuleRow choose(String type,long activityType,BigDecimal target){
        return definitions().stream().filter(row->{
            var r=row.rule();
            return r.enabled() && type.equals(r.type()) && (r.activityTypeId()==null || r.activityTypeId()==activityType)
                    && target.compareTo(r.min())>=0 && (r.max()==null || target.compareTo(r.max())<0);
        }).min(Comparator.comparingInt((RuleRow row)->row.rule().priority())
                .thenComparing(row->row.rule().activityTypeId()==null).thenComparingLong(RuleRow::id))
                .orElseThrow(()->new BusinessException("没有匹配的财务审批规则"));
    }

    private static final String SOURCE="""
        SELECT a.id,a.activity_name,a.type_id,p.id source_id,p.revision,p.total_budget,o.id host_id,o.org_type,o.org_name
        FROM activity a JOIN activity_application p ON p.activity_id=a.id
        JOIN activity_approval_instance i ON i.application_id=p.id AND i.application_version=COALESCE(p.admin_revision,p.revision)
        JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
        JOIN organization o ON o.id=h.organization_id AND o.status=1
        WHERE p.application_status='APPROVED' AND i.approval_status='APPROVED' AND a.status NOT IN (5,6)
        AND a.creator_id=?
        """;
    private List<Map<String,Object>> original(long source){
        return stringify(db.queryForList("""
            SELECT budget_item item,quantity,unit,unit_price unitPrice,amount,purpose,remark
            FROM activity_application_budget WHERE application_id=? ORDER BY id
            """,source));
    }
    boolean responsible(com.xingong.activitymanage.activity.entity.Activity activity){
        if(activity==null || !SecurityUtils.hasRole("ACTIVITY_OWNER") || !permissions.hasCurrentRole("ACTIVITY_OWNER")) return false;
        return owners.isAuthorizedOwner(activity);
    }
    public List<Map<String,Object>> sources(){
        var rows=db.queryForList(SOURCE+" AND p.admin_revision IS NULL AND NOT EXISTS(SELECT 1 FROM activity_fund_application f WHERE f.activity_id=a.id)",uid());
        rows.removeIf(r->!responsible(activities.selectById(id(r,"id"))));
        for(var row:rows) row.put("items",original(id(row,"source_id")));
        return stringify(rows);
    }
    private void lockActivity(long activity){
        check(activities.selectByIdForUpdate(activity)!=null,"活动不存在");
    }
    public long submit(Form data,MultipartFile file){
        long activity=data.activityId();
        var a=activities.selectByIdForUpdate(activity);
        check(responsible(a),"仅当前活动负责人可申请");
        var source=one(SOURCE+" AND a.id=?",uid(),activity);
        long host=id(source,"host_id");
        boolean initial=data.kind().equals("INITIAL");
        var change=data.total();
        var rows=db.queryForList("SELECT * FROM activity_fund_application WHERE activity_id=? FOR UPDATE",activity);
        if(rows.isEmpty()){
            check(one("SELECT admin_revision FROM activity_application WHERE id=?",source.get("source_id")).get("admin_revision")==null,"新立项请在立项申请中填写初始经费");
            check(initial && data.version()==0,"请先申请经费");
            update("""
                INSERT INTO activity_fund_application(application_no,activity_id,source_application_id,organizer_org_id,
                creator_id,original_amount,requested_amount,funding_mode,application_status) VALUES(?,?,?,?,?,?,?,?,'NEW')
                ""","JF"+UUID.randomUUID().toString().replace("-",""),activity,source.get("source_id"),host,uid(),
                    source.get("total_budget"),change,data.mode());
        }
        var f=one("SELECT * FROM activity_fund_application WHERE activity_id=? FOR UPDATE",activity);
        check(!closed(id(f,"id")),"活动财务已结算");
        long fund=id(f,"id"),creator=id(f,"creator_id");
        check(id(f,"version")==data.version() && host==id(f,"organizer_org_id")
                && id(f,"source_application_id")==id(source,"source_id"),"申请版本或主办组织已变化");
        check(initial ? Set.of("NEW","RETURNED","REJECTED").contains(f.get("application_status"))
                : "APPROVED".equals(f.get("application_status")) && data.mode().equals(f.get("funding_mode")),
                "当前状态不允许申请或调整");
        var before=amount(f,"approved_amount");
        var target=money(before.add("DECREASE".equals(data.kind())?change.negate():change),false);
        limit(f,target);
        var rule=choose((String)source.get("org_type"),id(source,"type_id"),target);
        int version=data.version()+1;
        update("""
            UPDATE activity_fund_application SET version=?,application_status=?,funding_mode=?,requested_amount=?,
              submit_time=IF(?,CURRENT_TIMESTAMP,submit_time) WHERE id=? AND version=?
            """,version,initial?"PENDING":"ADJUSTING",data.mode(),initial?target:f.get("requested_amount"),initial,fund,data.version());
        Long attachment=file==null?null:files.save("预算说明",file);
        update("""
            INSERT INTO activity_fund_approval_instance(fund_id,version,kind,submitter_id,before_amount,change_amount,
             target_amount,decision_amount,form_snapshot,rule_snapshot,source_revision,file_id)
             VALUES(?,?,?,?,?,?,?,?,?,?,?,?)
            """,fund,version,data.kind(),uid(),before,change,target,target,encode(data),encode(rule),source.get("revision"),attachment);
        long flow=lastId();
        route(rule,host,creator,fund,flow);
        notice(fund,List.of(uid()),initial?"APPLICATION_SUBMITTED":"ADJUSTMENT_SUBMITTED",initial?"经费申请已提交":"预算调整已提交");
        return fund;
    }

    private List<String> route(RuleRow rule,long host,long creator,long fund,Long flow){
        return resolve(rule,host,creator,fund,flow,null);
    }

    private List<String> resolve(RuleRow rule,long host,long creator,long fund,Long flow,List<Long> compare){
        int seq=0;
        List<String> labels=new ArrayList<>();
        for(var step:rule.rule().steps()){
            Long cursor=step.organizationId()==null?host:step.organizationId();
            Map<String,Object> node=null;
            for(int depth=0;cursor!=null && depth<3;depth++){
                var org=one("SELECT * FROM organization WHERE id=? AND status=1",cursor);
                if(step.type().equals(org.get("org_type"))){node=org;break;}
                if(step.organizationId()!=null) break;
                cursor=(Long)org.get("parent_id");
            }
            check(node!=null,"无法匹配财务审批组织："+step.name());
            if(compare!=null){
                compare.add(cursor);
                labels.add(step.name());
                continue;
            }
            var users=recipients(cursor,creator,uid());
            labels.add(node.get("org_name")+" · "+step.name());
            if(flow==null) continue;
            update("""
                INSERT INTO activity_fund_approval_node(instance_id,seq,step_name,organization_id,org_name,stage)
                VALUES(?,?,?,?,?,?)
                """,flow,++seq,step.name(),cursor,node.get("org_name"),seq==1?"PENDING":"WAITING");
            if(seq==1) notice(fund,users,"APPROVAL_PENDING","有待办财务审批");
        }
        check(!labels.isEmpty(),"财务审批路线为空");
        return labels;
    }

    @org.springframework.beans.factory.annotation.Autowired
    @org.springframework.context.annotation.Lazy
    private ParallelApproval parallel;

    @Transactional(propagation=Propagation.MANDATORY)
    public List<String> initial(ApplicationMapper.Header h,ApplicationForm form,
            List<ApplicationMapper.Attachment> attachments,boolean preview){
        check(uid().equals(h.creatorId) && hasOwner(h.hostOrganizationId),"仅申请人可提交经费");
        var total=money(form.total(),true);
        var rule=choose(h.hostType,form.activityTypeId(),total);
        var materials=attachments.stream().filter(x->"预算说明".equals(x.category())).toList();
        var payload=Map.of("items",form.budgets(),"mode",form.fundingMode(),"purpose",form.purpose(),
                "reason",form.background(),"materials",materials,"title",form.title(),"activityType",form.activityTypeId());
        long host=h.hostOrganizationId;
        var previous=db.queryForList("""
            SELECT f.id,f.version FROM activity_fund_application f JOIN activity_fund_approval_instance i
            ON i.fund_id=f.id AND i.version=f.version WHERE f.source_application_id=? AND f.activity_id IS NULL
            AND f.application_status='APPROVED' AND i.stage='APPROVED' AND f.organizer_org_id=?
            AND i.form_snapshot=CAST(? AS JSON) AND i.rule_snapshot=CAST(? AS JSON)
            """,h.id,host,encode(payload),encode(rule));
        if(!previous.isEmpty()){
            // 组织树变化可能改变同一规则的实际审批路线。
            var prior=previous.get(0);
            var frozen=db.queryForList("""
                SELECT n.organization_id FROM activity_fund_approval_node n
                JOIN activity_fund_approval_instance i ON i.id=n.instance_id
                WHERE i.fund_id=? AND i.version=? ORDER BY n.seq
                """,Long.class,prior.get("id"),prior.get("version"));
            var current=new ArrayList<Long>();
            resolve(rule,host,uid(),0,null,current);
            if(frozen.equals(current)) return List.of("沿用已核定预算");
        }
        if(preview) return route(rule,host,uid(),0,null);
        var rows=db.queryForList("SELECT * FROM activity_fund_application WHERE source_application_id=? FOR UPDATE",h.id);
        if(rows.isEmpty()){
            update("""
                INSERT INTO activity_fund_application(application_no,source_application_id,organizer_org_id,
                creator_id,original_amount,requested_amount,funding_mode,application_status,version,submit_time)
                VALUES(?,?,?,?,?,?,?,'PENDING',1,NOW())
                ""","JF"+UUID.randomUUID().toString().replace("-",""),h.id,host,uid(),total,total,form.fundingMode());
        }else{
            update("""
                UPDATE activity_fund_application SET original_amount=?,requested_amount=?,funding_mode=?,approved_amount=0,
                approve_time=NULL,application_status='PENDING',version=version+1,submit_time=NOW()
                WHERE source_application_id=? AND activity_id IS NULL AND application_status<>'PENDING'
                """,total,total,form.fundingMode(),h.id);
        }
        var ledger=one("SELECT id,version FROM activity_fund_application WHERE source_application_id=?",h.id);
        long fund=id(ledger,"id");
        update("""
            INSERT INTO activity_fund_approval_instance(fund_id,version,kind,submitter_id,before_amount,change_amount,
              target_amount,decision_amount,form_snapshot,rule_snapshot,source_revision)
            VALUES(?,?,'INITIAL',?,0,?,?,?,?,?,?)
            """,fund,ledger.get("version"),uid(),total,total,total,encode(payload),encode(rule),h.revision);
        return route(rule,host,uid(),fund,lastId());
    }

    private boolean hasOwner(Long host){
        return SecurityUtils.hasRole("ACTIVITY_OWNER") && permissions.hasCurrentRole("ACTIVITY_OWNER") && host.equals(org());
    }

    // 所有经费写入统一按活动、台账、实例、节点加锁。
    Map<String,Object> lock(long fund,int version){
        var ref=one("SELECT activity_id,source_application_id FROM activity_fund_application WHERE id=?",fund);
        if(ref.get("activity_id")==null)
            one("SELECT id FROM activity_application WHERE id=? AND application_status='PENDING_APPROVAL' FOR UPDATE",ref.get("source_application_id"));
        else lockActivity(id(ref,"activity_id"));
        var f=one("SELECT * FROM activity_fund_application WHERE id=? AND version=? FOR UPDATE",fund,version);
        check(!closed(fund),"活动财务已结算");
        return f;
    }
    boolean closed(long fund){
        return !db.queryForList("SELECT id FROM activity_expense WHERE closed_fund=?",fund).isEmpty();
    }
    public void decide(long fund,Decision d){
        var f=lock(fund,d.version());
        check(Set.of("PENDING","ADJUSTING").contains(f.get("application_status")),"申请已处理");
        var i=one("SELECT * FROM activity_fund_approval_instance WHERE fund_id=? AND version=? AND stage='PENDING' FOR UPDATE",fund,d.version());
        long flow=id(i,"id"),seq=id(i,"current_step"),applicant=id(i,"submitter_id");
        var n=one("SELECT * FROM activity_fund_approval_node WHERE instance_id=? AND seq=? AND id=? AND stage='PENDING' FOR UPDATE",flow,seq,d.nodeId());
        check(has(APPROVER) && org()==id(n,"organization_id") && uid()!=applicant && uid()!=id(f,"creator_id"),"无审批权限或申请人须回避");
        String stage=switch(d.action()){
            case "APPROVE" -> "APPROVED";
            case "RETURN" -> "RETURNED";
            case "REJECT" -> "REJECTED";
            default -> throw new BusinessException("无效审批动作");
        };
        boolean agree="APPROVED".equals(stage), initial="INITIAL".equals(i.get("kind"));
        var current=amount(i,"decision_amount");
        var value=agree?money(d.amount(),false):current;
        check(value.compareTo(amount(i,"target_amount"))<=0,"核定预算不得超过申请总额");
        check(agree && value.compareTo(current)==0 || d.opinion()!=null && !d.opinion().isBlank(),"请填写核定理由或处理意见");
        if(agree){
            limit(f,value);
            check(!"INCREASE".equals(i.get("kind")) || value.compareTo(amount(i,"before_amount"))>=0,"追加不得调减预算");
        }
        update("""
            UPDATE activity_fund_approval_node SET stage=?,actor_id=?,opinion=?,decision_amount=?,handled_at=NOW()
            WHERE id=? AND stage='PENDING'
            """,stage,uid(),d.opinion(),agree?value:null,d.nodeId());
        var next=db.queryForList("SELECT * FROM activity_fund_approval_node WHERE instance_id=? AND seq=? FOR UPDATE",flow,seq+1);
        if(agree && !next.isEmpty()){
            var users=recipients(id(next.get(0),"organization_id"),id(f,"creator_id"),applicant);
            update("UPDATE activity_fund_approval_node SET stage='PENDING' WHERE id=? AND stage='WAITING'",next.get(0).get("id"));
            update("UPDATE activity_fund_approval_instance SET current_step=current_step+1,decision_amount=? WHERE id=? AND stage='PENDING'",value,flow);
            notice(fund,users,"APPROVAL_PENDING","有待办财务审批");
            return;
        }
        if(!agree) db.update("UPDATE activity_fund_approval_node SET stage='CANCELLED' WHERE instance_id=? AND stage='WAITING'",flow);
        update("UPDATE activity_fund_approval_instance SET stage=?,decision_amount=?,finish_time=NOW() WHERE id=? AND stage='PENDING'",stage,value,flow);
        update("""
            UPDATE activity_fund_application SET application_status=?,approved_amount=?,approve_time=IF(?,NOW(),approve_time)
            WHERE id=? AND version=? AND application_status IN ('PENDING','ADJUSTING')
            """,initial?stage:"APPROVED",agree?value:f.get("approved_amount"),agree,fund,d.version());
        if(initial && f.get("activity_id")==null) parallel.finish(id(f,"source_application_id"),stage,true);
        notice(fund,List.of(applicant),(!initial && agree?"ADJUSTMENT_":"APPLICATION_")+stage,
                (initial?"经费申请":"预算调整")+(agree?"已批准":stage.equals("RETURNED")?"已退回":"已驳回"));
    }

    private static final String MANAGED="""
        EXISTS(SELECT 1 FROM organization h LEFT JOIN organization p ON p.id=h.parent_id
          WHERE h.id=f.organizer_org_id AND h.status=1 AND ? IN(h.id,h.parent_id,p.parent_id))
        """;
    public void pay(long fund,Payment p){
        var f=lock(fund,p.version());
        check(f.get("activity_id")!=null && has(MANAGER) && db.queryForObject("SELECT COUNT(*) FROM activity_fund_application f WHERE f.id=? AND "+MANAGED,
                Integer.class,fund,org())==1,"没有该主办组织的拨付权限");
        check("APPROVED".equals(f.get("application_status")) && "ADVANCE".equals(f.get("funding_mode")),"仅可登记已批准且无在审调整的预拨");
        var value=money(p.amount(),true);
        check(amount(f,"paid_amount").add(value).compareTo(amount(f,"approved_amount"))<=0,"超过剩余可拨付金额");
        int batch=db.queryForObject("SELECT COALESCE(MAX(batch_no),0)+1 FROM activity_fund_disbursement WHERE fund_id=?",Integer.class,fund);
        update("UPDATE activity_fund_application SET paid_amount=paid_amount+? WHERE id=? AND version=? AND paid_amount+?<=approved_amount",
                value,fund,p.version(),value);
        try{
            update("""
                INSERT INTO activity_fund_disbursement(fund_id,version,batch_no,amount,paid_date,method,payee,operator_id,voucher,remark)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """,fund,p.version(),batch,value,p.date(),p.method(),p.payee(),uid(),p.voucher().strip(),p.remark());
        } catch(org.springframework.dao.DuplicateKeyException ex){ throw new BusinessException("拨付凭证已登记"); }
        notice(fund,List.of(id(f,"creator_id")),"DISBURSEMENT_COMPLETED","第"+batch+"批经费拨付已登记："+value+"元");
    }

    static List<Map<String,Object>> stringify(List<Map<String,Object>> rows){
        for(var row:rows) row.replaceAll((k,v)->v instanceof BigDecimal d?d.toPlainString():v);
        return rows;
    }
    // 仅主办组织链上的经办人、已到达节点的审批组织及当前授权负责人可见。
    private static final String LEDGER="""
        SELECT f.*,COALESCE(a.activity_name,src.title) activity_name,t.type_name,o.org_name,
          IF(o.org_type='DEPARTMENT',p.org_name,o.org_name) college,
          YEAR(f.submit_time) fiscal_year,f.original_amount-f.approved_amount variance_amount,
          IF(f.funding_mode='ADVANCE',f.approved_amount-f.paid_amount,0) remaining_payable,
          f.approved_amount-f.used_amount-f.awaiting_amount available,
          i.kind,i.stage latest_stage,i.target_amount,i.decision_amount,n.id node_id,
          (? AND n.organization_id=? AND n.stage='PENDING' AND i.submitter_id<>? AND f.creator_id<>?) can_decide,
          EXISTS(SELECT 1 FROM activity_fund_approval_instance x JOIN activity_fund_approval_node y ON y.instance_id=x.id
                 WHERE x.fund_id=f.id AND y.actor_id=? AND y.organization_id=? AND ?) handled,
          (? AND
        """+MANAGED+"""
          ) can_manage
        FROM activity_fund_application f JOIN activity_application src ON src.id=f.source_application_id
        LEFT JOIN activity a ON a.id=f.activity_id
        JOIN activity_type t ON t.id=COALESCE(a.type_id,src.activity_type_id) JOIN organization o ON o.id=f.organizer_org_id
        LEFT JOIN organization p ON p.id=o.parent_id
        JOIN activity_fund_approval_instance i ON i.fund_id=f.id AND i.version=f.version
        JOIN activity_fund_approval_node n ON n.instance_id=i.id AND n.seq=i.current_step
        WHERE (a.id IS NOT NULL OR (src.application_status='PENDING_APPROVAL' AND f.application_status='PENDING'
                AND i.source_revision=src.revision AND n.stage='PENDING')) AND ((? AND a.creator_id=? AND EXISTS(SELECT 1 FROM activity_organization ao
                 WHERE ao.activity_id=a.id AND ao.organization_id=?))
          OR (? AND
        """+MANAGED+"""
          ) OR (? AND EXISTS(SELECT 1 FROM activity_fund_approval_instance x JOIN activity_fund_approval_node y
                 ON y.instance_id=x.id WHERE x.fund_id=f.id AND y.organization_id=? AND y.stage NOT IN ('WAITING','CANCELLED'))) OR (? AND EXISTS(SELECT 1 FROM activity_expense e JOIN activity_expense_step s ON s.doc=e.id WHERE e.fund_id=f.id AND s.org_id=? AND s.stage NOT IN ('WAITING','CANCELLED'))))
        """;
    List<Map<String,Object>> ledger(Long fund){
        boolean approve=has(APPROVER),manage=has(MANAGER);
        boolean owner=SecurityUtils.hasRole("ACTIVITY_OWNER") && permissions.hasCurrentRole("ACTIVITY_OWNER");
        var rows=db.queryForList(LEDGER+" AND (? IS NULL OR f.id=?) ORDER BY f.id DESC",
                approve,org(),uid(),uid(),uid(),org(),approve,manage,org(),owner,uid(),org(),manage,org(),approve,org(),approve,org(),fund,fund);
        for(var r:rows) for(String k:List.of("can_decide","can_manage","handled"))
            r.put(k,"1".equals(String.valueOf(r.get(k))) || Boolean.TRUE.equals(r.get(k)));
        return rows;
    }
    public Map<String,Object> dashboard(){
        var rows=ledger(null);
        Map<String,Map<String,BigDecimal[]>> stats=new LinkedHashMap<>();
        for(String key:List.of("college","type_name","fiscal_year")){
            Map<String,BigDecimal[]> group=new TreeMap<>();
            stats.put(key,group);
            for(var r:rows){
                var totals=group.computeIfAbsent(String.valueOf(r.get(key)),k->new BigDecimal[]{BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO});
                int j=0;
                for(String name:List.of("original_amount","requested_amount","approved_amount","paid_amount","variance_amount")){
                    totals[j]=totals[j].add(amount(r,name)); j++;
                }
            }
        }
        var summary=new ArrayList<Map<String,Object>>();
        stats.forEach((key,groups)->groups.forEach((name,values)->summary.add(Map.of("group",key,"name",name,
                "values",Arrays.stream(values).map(BigDecimal::toPlainString).toList()))));
        return Map.of("rows",stringify(rows),"stats",summary,"finance",has(APPROVER));
    }
    private static final String REACHED="""
        AND EXISTS(SELECT 1 FROM activity_fund_approval_node reached WHERE reached.instance_id=i.id
           AND reached.organization_id=? AND reached.stage NOT IN ('WAITING','CANCELLED'))
        """;
    private boolean fullAccess(Map<String,Object> row){
        return Boolean.TRUE.equals(row.get("can_manage")) || SecurityUtils.hasRole("ACTIVITY_OWNER")
                && permissions.hasCurrentRole("ACTIVITY_OWNER");
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> detail(long fund){
        var rows=ledger(fund);
        check(!rows.isEmpty(),"无权访问此经费申请");
        var row=rows.get(0);
        row.put("can_apply",row.get("activity_id")!=null && responsible(activities.selectById(id(row,"activity_id")))
                && !db.queryForList(SOURCE+" AND a.id=? AND o.id=?",uid(),row.get("activity_id"),row.get("organizer_org_id")).isEmpty());
        boolean full=fullAccess(row);
        Object[] params=full?new Object[]{fund}:new Object[]{fund,org()};
        String restriction=full?"":REACHED;
        row.put("versions",stringify(db.queryForList("""
            SELECT i.*,u.real_name submitter,s.original_name filename FROM activity_fund_approval_instance i
            JOIN sys_user u ON u.id=i.submitter_id LEFT JOIN sys_file s ON s.id=i.file_id
            WHERE i.fund_id=?
            """+restriction+" ORDER BY i.version DESC",params)));
        if(row.get("activity_id")!=null && !((List<?>)row.get("versions")).isEmpty()) row.put("original",original(id(row,"source_application_id")));
        row.put("nodes",stringify(db.queryForList("""
            SELECT n.*,u.real_name actor FROM activity_fund_approval_node n
            JOIN activity_fund_approval_instance i ON i.id=n.instance_id LEFT JOIN sys_user u ON u.id=n.actor_id
            WHERE i.fund_id=?
            """+restriction+" ORDER BY i.version DESC,n.seq",params)));
        row.put("payments",!full?List.of():stringify(db.queryForList("""
            SELECT d.*,u.real_name operator_name FROM activity_fund_disbursement d JOIN sys_user u ON u.id=d.operator_id
            WHERE d.fund_id=? ORDER BY d.batch_no
            """,fund)));
        return stringify(rows).get(0);
    }
    public com.xingong.activitymanage.system.file.FileAccessService.AuthorizedFile download(long fund,long file){
        var rows=ledger(fund);
        check(!rows.isEmpty(),"无权访问附件");
        boolean full=fullAccess(rows.get(0));
        one("SELECT i.id FROM activity_fund_approval_instance i WHERE i.fund_id=? AND (i.file_id=? OR JSON_CONTAINS(i.form_snapshot,JSON_OBJECT('fileId',CAST(? AS UNSIGNED)),'$.materials')) "+(full?"":REACHED)+" LIMIT 1",
                full?new Object[]{fund,file,file}:new Object[]{fund,file,file,org()});
        return files.load(file);
    }
}
