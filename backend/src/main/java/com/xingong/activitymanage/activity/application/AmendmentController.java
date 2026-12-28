package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.databind.*;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.*;
import com.xingong.activitymanage.activity.service.*;
import com.xingong.activitymanage.activity.venue.VenueBookingService;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import static com.xingong.activitymanage.activity.application.ApprovalService.Review;
import static com.xingong.activitymanage.activity.application.ApplicationForm.Target;

@RestController
@RequestMapping("/api/amendments")
public class AmendmentController {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final ActivityMapper activities;
    private final ActivityOrganizationService owners;
    private final ActivityOrganizationMapper orgs;
    private final ApprovalService approvals;
    private final ApprovalMapper actors;
    private final ApplicationMapper apps;
    private final OrganizationPermissionService permissions;
    private final RegistrationService registrations;
    private final VenueBookingService venues;
    private final NoticeService notices;
    private final ActivityUpdates updates;
    public AmendmentController(JdbcTemplate db,ObjectMapper json,ActivityMapper activities,ActivityOrganizationService owners,
        ActivityOrganizationMapper orgs,ApprovalService approvals,ApprovalMapper actors,ApplicationMapper apps,
        OrganizationPermissionService permissions,RegistrationService registrations,VenueBookingService venues,NoticeService notices,ActivityUpdates updates){
        this.updates=updates;
        this.db=db;this.json=json;this.activities=activities;this.owners=owners;this.orgs=orgs;this.approvals=approvals;
        this.actors=actors;this.apps=apps;this.permissions=permissions;this.registrations=registrations;this.venues=venues;this.notices=notices;
    }
    record Form(String title,String description,String contact,String material,String plan,String location,
        LocalDateTime start,LocalDateTime end,LocalDateTime signupStart,LocalDateTime signupEnd,int capacity,
        Long host,List<Long> partners,List<Long> rooms,boolean forced,List<Target> targets,@com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING) BigDecimal budget){}
    record Command(long id,int revision,String operation,String reason,Form form,Form baseline,boolean requireAck){}
    private long uid(){return SecurityUtils.getUserId();}
    private boolean global(){return SecurityUtils.hasRole("ADMIN");}
    private Long org(){return permissions.hasCurrentRole("ADMIN")?permissions.current().currentOrganizationId():null;}
    private static void check(boolean ok,String msg){if(!ok)throw new BusinessException(msg);}
    private String encode(Object data){
        try{return json.writeValueAsString(data);}catch(Exception e){throw new IllegalStateException(e);}
    }
    private <T>T read(Object data,Class<T> type){
        try{return json.readValue(data.toString(),type);}catch(Exception e){throw new IllegalStateException(e);}
    }
    private boolean mine(Activity a){return SecurityUtils.hasRole("ACTIVITY_OWNER") && owners.isAuthorizedOwner(a);}
    private List<Long> recipients(Review n,long applicant){
        var special=n.specialist()?actors.specialists(n.org()):List.<Long>of();
        return actors.actors(n.org(),applicant,n.allowGlobal()).stream()
            .filter(x->x.globalAdmin()&&n.allowGlobal() || x.localAdmin()&&(!n.specialist()||special.contains(x.id())))
            .map(ApprovalMapper.Actor::id).toList();
    }
    private Form current(Activity a){
        long id=a.getId();
        var links=orgs.links(List.of(id));
        Long host=links.stream().filter(x->x.organizationRole().equals("HOST")).map(ActivityOrganizationMapper.Link::organizationId)
            .findFirst().orElseThrow(()->new BusinessException("请先补录主办组织"));
        var partners=links.stream().filter(x->x.organizationRole().equals("UNDERTAKING")).map(ActivityOrganizationMapper.Link::organizationId).sorted().toList();
        var rooms=db.queryForList("SELECT venue_id FROM venue_booking WHERE activity_id=? AND booking_status='CONFIRMED' ORDER BY id",Long.class,id);
        var targets=db.query("SELECT * FROM activity_participation_scope WHERE activity_id=? ORDER BY id",
            (r,i)->new Target(r.getString("scope_type"),r.getLong("organization_id"),(Long)r.getObject("class_id"),r.getString("organization_name_snapshot")),id);
        var previous=db.queryForList("SELECT proposed FROM activity_amendment WHERE activity_id=? AND stage='APPROVED' ORDER BY id DESC LIMIT 1",String.class,id);
        var old=previous.isEmpty()?null:read(previous.get(0),Form.class);
        var info=db.queryForMap("""
            SELECT COALESCE(f.approved_amount,p.total_budget,0) budget,
            JSON_UNQUOTE(JSON_EXTRACT(h.snapshot,'$.form.implementationPlan')) plan
            FROM activity a LEFT JOIN activity_application p ON p.activity_id=a.id
            LEFT JOIN activity_application_history h ON h.application_id=p.id AND h.revision=p.revision
            LEFT JOIN activity_fund_application f ON f.activity_id=a.id WHERE a.id=?
            """,id);
        return new Form(a.getActivityName(),a.getDescription(),old==null?"":old.contact,old==null?"":old.material,
            old==null?(String)info.get("plan"):old.plan,a.getLocation(),a.getStartTime(),a.getEndTime(),a.getSignupStartTime(),
            a.getSignupEndTime(),a.getMaxParticipants(),host,partners,rooms,a.isForceParticipation(),targets,
            new BigDecimal(info.get("budget").toString()));
    }
    static String classify(Form x,Form y){
        check(y.budget!=null && x.budget.compareTo(y.budget)==0,"预算只能通过财务预算调整申请变更");
        return Objects.equals(x.title,y.title)&&Objects.equals(x.plan,y.plan)&&Objects.equals(x.start,y.start)
            && Objects.equals(x.end,y.end)&&Objects.equals(x.signupStart,y.signupStart)&&Objects.equals(x.signupEnd,y.signupEnd)
            && Objects.equals(x.location,y.location)&&x.capacity==y.capacity&&Objects.equals(x.rooms,y.rooms)
            && Objects.equals(x.host,y.host)&&Objects.equals(x.partners,y.partners)&&x.forced==y.forced
            && Objects.equals(x.targets,y.targets)?"GENERAL":"MAJOR";
    }
    private Form validate(Activity a,Form x,Form y,String reason,boolean apply){
        check(y!=null && y.title!=null&&!y.title.isBlank()&&y.title.length()<=200&&y.capacity>=0&&y.host!=null,"请检查活动名称、人数和主办组织");
        classify(x,y);
        check(y.start!=null&&y.end!=null&&y.start.isBefore(y.end)&&y.signupEnd!=null&&!y.signupEnd.isAfter(y.start)
            &&(y.signupStart==null||y.signupStart.isBefore(y.signupEnd)),"活动时间或报名时间无效");
        check(y.end.isAfter(LocalDateTime.now()),"活动已结束");
        boolean started=!x.start.isAfter(LocalDateTime.now())||a.getStatus()==3;
        check(started?x.start.equals(y.start)&&Objects.equals(x.signupStart,y.signupStart)&&x.signupEnd.equals(y.signupEnd)
            :y.start.isAfter(LocalDateTime.now()),"活动开始后不能修改开始及报名时间，也不能回溯开始时间");
        var ids=new HashSet<>(y.partners);
        check(ids.size()==y.partners.size()&&ids.add(y.host),"主承办组织重复");
        var valid=orgs.lockEnabled(ids);
        check(valid.size()==ids.size()&&valid.stream().noneMatch(o->"SCHOOL".equals(o.orgType())&&!o.id().equals(y.host)),"组织已停用或类型错误");
        var ownerGrants=orgs.lockOwnerGrants(a.getCreatorId(),ids);
        check(!ownerGrants.isEmpty()&&(x.host.equals(y.host)||ownerGrants.contains(y.host)),"负责人没有目标组织授权");
        var targets=new ArrayList<Target>();
        if(y.forced){
            check(y.targets!=null&&!y.targets.isEmpty(),"请选择强制参与范围");
            if(x.host.equals(y.host)&&x.targets.equals(y.targets))targets.addAll(x.targets);
            else {
                check(ownerGrants.contains(y.host),"仅主办组织负责人可以调整参与范围");
                var allowed=new HashMap<String,Target>();
                for(var t:apps.targets(y.host,false))allowed.put(t.key(),t);
                for(var t:y.targets){
                    var target=allowed.remove(t.key());
                    check(target!=null&&(!"SCHOOL".equals(target.scopeType())||y.targets.size()==1),"范围越权、重复或全校混选");
                    targets.add(target);
                }
            }
        }
        long id=a.getId();
        check(y.capacity==0||db.queryForObject("SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1",Long.class,id)<=y.capacity,"名额低于已有报名人数");
        if(!x.start.equals(y.start)||!x.end.equals(y.end)){
            check(db.queryForList("""
                SELECT r.id FROM registration r JOIN registration s ON s.student_id=r.student_id AND s.activity_id<>r.activity_id
                JOIN activity b ON b.id=s.activity_id WHERE r.activity_id=? AND r.status IN (1,2) AND s.status IN (1,2)
                AND b.status IN (2,3) AND b.start_time<? AND b.end_time>? LIMIT 1
                """,id,y.end,y.start).isEmpty(),"已有报名学生存在其他活动冲突，请调整时间");
        }
        String place=y.location;
        if(!x.rooms.equals(y.rooms)||!x.start.equals(y.start)||!x.end.equals(y.end)||x.capacity!=y.capacity)
            place=venues.amend(a,y.start,y.end,y.capacity,place,y.rooms,reason,apply);
        else check(x.rooms.isEmpty()||Objects.equals(place,x.location),"关联场地须通过预约选择调整");
        check(place!=null&&!place.isBlank()&&place.length()<=200,"活动地点无效");
        return new Form(y.title,y.description,y.contact,y.material,y.plan,place,y.start,y.end,y.signupStart,y.signupEnd,
            y.capacity,y.host,y.partners.stream().sorted().toList(),y.rooms,y.forced,targets,x.budget);
    }
    private void apply(Activity a,Form x,Form y,String reason){
        long id=a.getId();
        check(validate(a,x,y,reason,true).equals(y),"审批期间场地或组织信息发生变化");
        if(!x.host.equals(y.host)||!x.partners.equals(y.partners)){
            orgs.remove(id);orgs.insert(id,y.host,y.partners);
        }
        check(db.update("""
            UPDATE activity SET activity_name=?,description=?,location=?,start_time=?,end_time=?,signup_start_time=?,
            signup_end_time=?,max_participants=?,force_participation=?,update_time=NOW() WHERE id=? AND status IN (2,3) AND end_time>NOW()
            """,y.title,y.description,y.location,y.start,y.end,y.signupStart,y.signupEnd,y.capacity,y.forced,id)==1,"活动已结束或状态已变化");
        if(x.forced!=y.forced||!x.targets.equals(y.targets)){
            db.update("DELETE FROM activity_participation_scope WHERE activity_id=?",id);
            if(y.forced){
                check(apps.publishScopes(id,y.targets)==y.targets.size(),"参与范围写入不完整");
                a.setForceParticipation(true);a.setMaxParticipants(y.capacity);a.setEndTime(y.end);
                registrations.enrollAmendment(a);
            }
        }
        check(y.end.isAfter(LocalDateTime.now()),"活动已结束，变更已回滚");

    }

    public static final String ACCESS="""
        (c.applicant<>:uid AND c.stage='PENDING' AND a.status IN (2,3) AND a.end_time>NOW()
        AND EXISTS(SELECT 1 FROM organization o WHERE o.id=c.reviewer AND o.status=1)
        AND ((:global AND c.allow_global=1) OR (c.reviewer=:adminOrg AND EXISTS(
          SELECT 1 FROM approval_staff s WHERE s.organization_id=c.reviewer AND s.user_id=:uid
          AND s.validity='有效' AND (c.specialist=0 OR s.special=1)))))
        """;
    static boolean finalApproval(String stage,String action,int position,int size){
        return "PENDING".equals(stage) && "APPROVE".equals(action) && position>=0 && position+1==size;
    }
    static boolean independent(long applicant,long actor){return applicant!=actor;}
    private boolean reviewer(Map<String,Object> row,Review n){
        long applicant=((Number)row.get("applicant")).longValue();
        if(!independent(applicant,uid())) return false;
        boolean platform=global();
        if(platform ? !n.allowGlobal() : !n.org().equals(org())) return false;
        if(!platform && n.specialist() && !actors.specialists(n.org()).contains(uid())) return false;
        return actors.actors(n.org(),applicant,platform).stream().anyMatch(actor ->
                actor.id().equals(uid()) && (platform ? actor.globalAdmin() : actor.localAdmin()));
    }
    @GetMapping
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> list(){
        var args=new HashMap<String,Object>();
        args.put("uid",uid());args.put("global",global());args.put("adminOrg",org());
        args.put("owner",SecurityUtils.hasRole("ACTIVITY_OWNER")&&permissions.hasCurrentRole("ACTIVITY_OWNER")?permissions.current().currentOrganizationId():null);
        var sql=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(db);
        var rows=sql.queryForList("""
            SELECT c.id,c.activity_id,c.revision,c.kind,c.stage,c.created,c.submitted,a.activity_name,u.real_name,
            """+ACCESS+"""
            AS actionable FROM activity_amendment c JOIN activity a ON a.id=c.activity_id JOIN sys_user u ON u.id=c.applicant
            WHERE (c.applicant=:uid AND a.creator_id=:uid AND EXISTS(SELECT 1 FROM activity_organization l
            WHERE l.activity_id=a.id AND l.organization_id=:owner)) OR
            """+ACCESS+" ORDER BY c.id DESC",args);
        var options=sql.queryForList("""
            SELECT a.id,a.activity_name FROM activity a JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
            WHERE a.creator_id=:uid AND a.status IN(2,3) AND a.end_time>NOW()
            AND EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_id=:owner)
            AND NOT EXISTS(SELECT 1 FROM activity_amendment c WHERE c.open_activity=a.id)
            """,args);
        return Result.success(Map.of("rows",rows,"activities",options));
    }
    @GetMapping("/{activity}")
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true)
    public Result<?> detail(@PathVariable long activity,@RequestParam(defaultValue="0") long id){
        var a=activities.selectById(activity);
        check(a!=null,"活动不存在");
        var result=new LinkedHashMap<String,Object>();
        if(id==0){
            check(mine(a),"没有申请权限");
            result.put("original",current(a));
        }else{
            var row=db.queryForMap("SELECT * FROM activity_amendment WHERE id=? AND activity_id=?",id,activity);
            boolean pending="PENDING".equals(row.get("stage"));
            boolean can=pending&&reviewer(row,read(row.get("route"),Review[].class)[(int)row.get("position_no")]);
            check(can||mine(a)&&Objects.equals(uid(),row.get("applicant")),"无权查看申请");
            result.putAll(row);
            for(String k:List.of("original","proposed","route"))if(row.get(k)!=null)result.put(k,read(row.get(k),JsonNode.class));
            result.put("can",can);
            result.put("events",events(id));
        }
        if(mine(a))result.put("baseline",current(a));
        result.put("registered",db.queryForObject("SELECT COUNT(*) FROM registration WHERE activity_id=? AND status=1",Long.class,activity));
        result.put("organizations",orgs.enabled());
        result.put("venues",db.queryForList("SELECT id,name FROM venue WHERE status='ENABLED'"));
        return Result.success(result);
    }
    private Object events(long id){
        var rows=db.queryForList("""
            SELECT e.*,u.real_name FROM activity_amendment_event e JOIN sys_user u ON u.id=e.actor
            WHERE e.amendment_id=? ORDER BY e.revision
            """,id);
        rows.forEach(r->r.put("snapshot",read(r.get("snapshot"),JsonNode.class)));
        return rows;
    }
    @GetMapping("/{activity}/targets")
    @RequiresRole("ACTIVITY_OWNER")
    public Result<?> targets(@PathVariable long activity,@RequestParam Long host){
        check(mine(activities.selectById(activity))&&!orgs.lockOwnerGrants(uid(),List.of(host)).isEmpty(),"没有目标主办组织授权");
        return Result.success(apps.targets(host,false));
    }

    @PostMapping("/{activity}")
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true)
    @Transactional(isolation=Isolation.READ_COMMITTED,rollbackFor=Exception.class)
    public Result<?> act(@PathVariable long activity,@RequestBody Command cmd){
        check(cmd.id>0 || Set.of("SAVE","SUBMIT").contains(cmd.operation),"请先创建变更申请");
        var a=activities.selectByIdForUpdate(activity);
        check(a!=null&&Set.of(2,3).contains(a.getStatus())&&a.getEndTime().isAfter(LocalDateTime.now()),"仅未结束的已发布或进行中活动可变更");
        long id=cmd.id;
        Map<String,Object> row=id==0?Map.of():db.queryForMap("SELECT * FROM activity_amendment WHERE id=? AND activity_id=? FOR UPDATE",id,activity);
        check(cmd.revision==(int)row.getOrDefault("revision",0),"版本已变化，请刷新");
        String stage=(String)row.getOrDefault("stage","DRAFT"),op=cmd.operation;
        long applicant=(long)row.getOrDefault("applicant",uid());
        check(a.getCreatorId()==applicant,"活动负责人已变更");
        // 锁顺序与财务及预约模块一致，审批期间禁止基准预算、预约和参与范围漂移。
        db.queryForList("SELECT id FROM activity_fund_application WHERE activity_id=? FOR SHARE",activity);
        db.queryForList("SELECT id FROM venue_booking WHERE activity_id=? ORDER BY id FOR UPDATE",activity);
        db.queryForList("SELECT id FROM activity_participation_scope WHERE activity_id=? ORDER BY id FOR UPDATE",activity);
        var x=current(a);
        boolean edit=Set.of("SAVE","SUBMIT").contains(op);
        String reason=edit?cmd.reason:(String)row.get("reason");
        Form y=edit?cmd.form:read(row.get("proposed"),Form.class);
        var route=new ArrayList<Review>();
        int pos=0;
        if(!edit && "PENDING".equals(stage) && !"WITHDRAW".equals(op)){
            check(uid()!=applicant && (global() || Objects.equals(row.get("reviewer"),org())), "不可自审或无当前节点权限");
        }
        if(edit){
            check(mine(a)&&Set.of("DRAFT","RETURNED","WITHDRAWN").contains(stage),"仅本人可编辑草稿或退回申请");
            check(x.equals(cmd.baseline),"活动已变化，请重新打开申请核对原内容");
            check(reason!=null&&!reason.isBlank()&&reason.length()<=500,"请填写变更原因（最多500字）");
            y=validate(a,x,y,reason,false);
            check(!x.equals(y),"没有变化");
            stage="DRAFT";
            if("SUBMIT".equals(op)){
                if("GENERAL".equals(classify(x,y))){
                    check(!actors.actors(x.host,applicant,false).isEmpty(),"主办组织没有可用审批人");
                    route.add(new Review(x.host,actors.org(x.host).name(),"一般变更审核",false,false,0));
                }else{
                    route.addAll(approvals.amendmentRoute(x.host,a.getTypeId(),x.budget,applicant));
                    if(!x.host.equals(y.host))route.addAll(approvals.amendmentRoute(y.host,a.getTypeId(),x.budget,applicant));
                }
                stage="PENDING";
            }
        }else{
            check(id>0&&"PENDING".equals(stage),"申请不在审批中");
            route.addAll(Arrays.asList(read(row.get("route"),Review[].class)));
            pos=(int)row.get("position_no");
            check(pos>=0 && pos<route.size() && Objects.equals(route.get(pos).org(),row.get("reviewer")),"审批节点已变化");
            if("WITHDRAW".equals(op)){
                check(mine(a),"仅申请人可撤回");stage="WITHDRAWN";
            }else{
                check(reviewer(row,route.get(pos)),"不可自审或无当前节点权限");
                check(cmd.reason!=null&&!cmd.reason.isBlank()&&cmd.reason.length()<=1000,"请填写审批意见");
                switch(op){
                    case "REJECT" -> stage="REJECTED";
                    case "RETURN" -> stage="RETURNED";
                    case "APPROVE" -> {
                        check(read(row.get("original"),Form.class).equals(x),"原活动或预算已变化，请退回后重新申请");
                        if(finalApproval(stage,op,pos,route.size())){
                            apply(a,x,y,reason);
                            stage="APPROVED";
                            updates.approved(a,id,cmd.revision+1,x,y,reason,cmd.requireAck);
                        }
                        pos++;
                    }
                    default -> throw new BusinessException("无效操作");
                }
                if(!"APPROVED".equals(stage))notices.sendAfterCommit(applicant,"AMENDMENT","活动变更审批进度",a.getActivityName()+" · "+cmd.reason,"ACTIVITY",activity);
            }
        }
        Review next="PENDING".equals(stage)?route.get(pos):null;
        if(id==0){
            check(db.queryForList("SELECT id FROM activity_amendment WHERE open_activity=?",activity).isEmpty(),"已有未完成变更");
            check(db.update("INSERT INTO activity_amendment(activity_id,applicant,original,proposed,reason,kind,revision) VALUES(?,?,?,?,?,?,0)",
                activity,uid(),encode(x),encode(y),reason,classify(x,y))==1,"申请创建失败");
            id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        }
        check(db.update("""
            UPDATE activity_amendment SET original=IF(?,CAST(? AS JSON),original),proposed=?,reason=?,kind=?,stage=?,revision=?,
            route=?,position_no=?,reviewer=?,allow_global=?,specialist=?,submitted=IF(?,NOW(),submitted)
            WHERE id=? AND activity_id=? AND revision=? AND stage=? AND position_no=? AND reviewer<=>?
            """,edit,encode(x),encode(y),reason,edit?classify(x,y):row.get("kind"),stage,cmd.revision+1,encode(route),pos,
            next==null?null:next.org(),next!=null&&next.allowGlobal(),next!=null&&next.specialist(),"SUBMIT".equals(op),id,activity,
            cmd.revision,row.getOrDefault("stage","DRAFT"),row.getOrDefault("position_no",0),row.get("reviewer"))==1,
            "该版本或节点已处理，请刷新");
        check(db.update("""
            INSERT INTO activity_amendment_event(amendment_id,revision,actor,operation,opinion,snapshot)
            SELECT id,revision,?,?,?,JSON_OBJECT('original',original,'proposed',proposed,'route',route,'stage',stage,'position',position_no,'reason',reason)
            FROM activity_amendment WHERE id=?
            """,uid(),op,cmd.reason,id)==1,"审批记录写入失败");
        if(next!=null){
            var users=recipients(next,applicant);
            check(!users.isEmpty(),"下一节点暂无有效审批人员");
            notices.sendAfterCommit(users,"AMENDMENT","活动变更待审批",a.getActivityName()+" · "+next.step(),"ACTIVITY",activity);
        }
        return Result.success(id);
    }
}