package com.xingong.activitymanage.activity.application;

import com.xingong.activitymanage.activity.venue.VenueBookingService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.activity.application.ApplicationMapper.Header;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import static com.xingong.activitymanage.activity.application.ApprovalMapper.*;
import static com.xingong.activitymanage.notice.constant.NoticeType.*;

@Service
public class ApprovalService {
    private final com.xingong.activitymanage.system.service.SpecialGrantService grants;
    private final ParallelApproval parallel;
    private final ApprovalMapper db;
    private final ApplicationMapper applications;
    private final OrganizationPermissionService permissions;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final ActivityService activities;
    private final VenueBookingService bookings;

    public ApprovalService(ApprovalMapper db, ApplicationMapper applications, OrganizationPermissionService permissions,
                           ObjectMapper json, ApplicationEventPublisher events, ActivityService activities, VenueBookingService bookings, com.xingong.activitymanage.system.service.SpecialGrantService grants, ParallelApproval parallel) {
        this.parallel=parallel;
        this.grants=grants;
        this.bookings=bookings;
        this.db=db;
        this.applications=applications;
        this.permissions=permissions;
        this.json=json;
        this.events=events;
        this.activities=activities;
    }

    private static void check(boolean ok,String message) {
        if(!ok) throw new BusinessException(message);
    }
    private static void changed(int rows) {
        check(rows==1,"审批状态已变化，请刷新后重试");
    }
    private Definition unique(List<Definition> rows) {
        check(rows.size()<=1 || rows.get(0).priority()!=rows.get(1).priority()
                || (parse(rows.get(0)).organizationId()==null)!=(parse(rows.get(1)).organizationId()==null)
                || (parse(rows.get(0)).activityTypeId()==null)!=(parse(rows.get(1)).activityTypeId()==null),
                "审批规则存在同优先级冲突，请管理员检查规则适用组织、活动类型和预算范围。");
        return rows.isEmpty()?null:rows.get(0);
    }
    private static Long user() { return SecurityUtils.getUserId(); }
    private static boolean global() { return SecurityUtils.hasRole("ADMIN"); }
    private Long current() {
        return permissions.hasCurrentRole("ADMIN") ? permissions.current().currentOrganizationId() : null;
    }

    private ApprovalRule parse(Definition d) {
        try { return json.readValue(d.definition(),ApprovalRule.class); }
        catch(JsonProcessingException e) { throw new IllegalStateException("审批规则解析失败",e); }
    }
    private boolean scoped(Long org){
        return global() || (org!=null && current()!=null && permissions.canManageOrganization(org));
    }
    private void require(Long org){
        if(!scoped(org)) throw new BusinessException(403,"无权管理该组织的审批配置");
    }
    public Object history(long org){
        check(global(),"仅全局管理员可查看组织授权历史");
        return db.history(org);
    }

    static boolean overlap(ApprovalRule a,ApprovalRule b){
        return a.enabled() && b.enabled() && a.priority()==b.priority()
            && a.type().equals(b.type()) && Objects.equals(a.organizationId(),b.organizationId())
            && Objects.equals(a.activityTypeId(),b.activityTypeId())
            && (a.max()==null || b.min().compareTo(a.max())<0)
            && (b.max()==null || a.min().compareTo(b.max())<0);
    }

    public Object initialization(){
        check(global(),"仅全局管理员可查看全校初始化情况");
        Map<Long,Org> orgs=new LinkedHashMap<>();
        for(var o:permissions.manageableOrganizations())
            orgs.put(o.id(),new Org(o.id(),o.parentId(),o.orgName(),o.orgType()));
        var staff=db.allStaff().stream().collect(java.util.stream.Collectors.groupingBy(
            r->((Number)r.get("organization_id")).longValue()));
        var rules=db.rules().stream().map(this::parse).filter(ApprovalRule::enabled).toList();
        List<Object> result=new ArrayList<>();
        Map<Long,Boolean> globals=new HashMap<>();
        for(var host:orgs.values()){
            var members=staff.getOrDefault(host.id(),List.of());
            var admins=members.stream().filter(r->Set.of("有效","授权过期","已撤销").contains(r.get("validity"))).count();
            var reviewers=members.stream().filter(r->"有效".equals(r.get("validity"))).count();
            var applicable=rules.stream().filter(r->host.type().equals(r.type())
                && (r.organizationId()==null || host.id().equals(r.organizationId()))).toList();
            Set<String> issues=new LinkedHashSet<>();
            Map<Long,String> missing=new LinkedHashMap<>();
            for(int i=0;i<applicable.size();i++){
                var rule=applicable.get(i);
                for(int j=0;j<i;j++)if(overlap(rule,applicable.get(j)))
                    issues.add("条件冲突："+applicable.get(j).name()+" / "+rule.name());
                try{
                    for(var node:route(host,rule,orgs::get)){
                        boolean special="FUNCTIONAL_DEPARTMENT".equals(node.type())&&!host.id().equals(node.id());
                        boolean local=staff.getOrDefault(node.id(),List.of()).stream().anyMatch(r->
                            "有效".equals(r.get("validity")) && (!special || "1".equals(String.valueOf(r.get("special")))));
                        if(!local && !(rule.allowGlobal() && globals.computeIfAbsent(node.id(),
                            id->db.actors(id,-1L,true).stream().anyMatch(Actor::globalAdmin))))
                            missing.put(node.id(),node.name()+(special?"（专项）":""));
                    }
                }catch(BusinessException e){issues.add(rule.name()+" · "+e.getMessage());}
            }
            if(applicable.isEmpty())issues.add("缺少启用规则");
            result.add(Map.of("org",host,"admins",admins,"reviewers",reviewers,"rules",applicable.size(),
                "issues",issues,"missing",missing,"ready",admins>0 && reviewers>0 && issues.isEmpty() && missing.isEmpty()));
        }
        return result;
    }

    public Object scope(){
        return permissions.manageableOrganizations().stream().map(o->o.id()).toList();
    }
    public Object staff(long org){require(org);return db.staff(org);}
    public record Person(long org,long person,boolean enabled,boolean special,java.time.LocalDateTime expires){}
    @Transactional
    public void configure(Person v){
        check(global(),"仅平台管理员可配置审批人员");
        require(v.org());
        check(global() || user()!=v.person(),"组织管理员不能调整本人审批资格");
        check(!v.enabled() || v.expires()==null || v.expires().isAfter(java.time.LocalDateTime.now()),"失效时间必须晚于现在");
        check(db.staff(v.org()).stream().anyMatch(r->((Number)r.get("user_id")).longValue()==v.person()
            && Set.of("有效","已撤销","授权过期").contains(r.get("validity"))),"请先配置有效组织管理员");
        db.configure(v.org(),v.person(),v.enabled(),v.special(),v.expires(),user());
    }
    record Review(Long org,String name,String step,boolean allowGlobal,boolean specialist,long rule){}
    List<Review> amendmentRoute(Long hostId,Long type,java.math.BigDecimal budget,long applicant){
        var host=db.org(hostId);
        check(host!=null,"主办组织不可用");
        var d=unique(db.lockCandidates(host.type(),hostId,type,budget));
        check(d!=null,"主办组织没有匹配审批规则："+host.name());
        var rule=parse(d);
        var nodes=route(host,rule);
        List<Review> result=new ArrayList<>();
        for(int i=0;i<nodes.size();i++){
            var n=nodes.get(i);
            check(!eligible(n,hostId,applicant,rule.allowGlobal()).isEmpty(),n.name()+"缺少非申请人审批人员");
            result.add(new Review(n.id(),n.name(),rule.steps().get(i).name(),rule.allowGlobal(),
                "FUNCTIONAL_DEPARTMENT".equals(n.type())&&!hostId.equals(n.id()),d.id()));
        }
        return result;
    }

    private List<Actor> eligible(Org org,Long host,long creator,boolean includeGlobal){
        var actors=db.actors(org.id(),creator,includeGlobal);
        if(!"FUNCTIONAL_DEPARTMENT".equals(org.type()) || org.id().equals(host))return actors;
        var ids=db.specialists(org.id());
        return actors.stream().filter(a->ids.contains(a.id()) || includeGlobal && a.globalAdmin()).toList();
    }
    public Object inspect(long org,long type,java.math.BigDecimal amount){
        require(org);
        var issues=new ArrayList<String>();
        var host=db.org(org);
        check(host!=null,"组织不可用");
        for(var d:db.rules()){
            var r=parse(d);
            if(!r.enabled() || !host.type().equals(r.type()) || r.organizationId()!=null && !r.organizationId().equals(org)) continue;
            try { route(host,r); }
            catch(BusinessException e){issues.add(d.name()+" · "+e.getMessage());}
        }
        for(var row:db.staff(org))
            if(!"有效".equals(row.get("validity"))) issues.add(row.get("displayName")+" · "+row.get("validity"));
        var result=new LinkedHashMap<String,Object>();
        result.put("issues",issues);
        try{ result.put("route",preview(org,type,amount)); }
        catch(BusinessException e){issues.add(e.getMessage());}
        return result;
    }
    public Object preview(long org,long type,java.math.BigDecimal amount){
        require(org);
        check(amount.signum()>=0 && amount.scale()<=2,"预算须非负且最多两位小数");
        var host=db.org(org);
        check(host!=null,"主办组织不可用");
        var d=unique(db.candidates(host.type(),org,type,amount));
        check(d!=null,"没有匹配的启用规则");
        var rule=parse(d);
        var nodes=route(host,rule);
        List<Object> result=new ArrayList<>();
        for(int i=0;i<nodes.size();i++){
            var n=nodes.get(i);
            var people=eligible(n,org,-1,rule.allowGlobal());
            result.add(Map.of("org",n.id(),"name",n.name(),"step",rule.steps().get(i).name(),"count",people.size()));
        }
        return Map.of("name",d.name(),"nodes",result);
    }
    public List<Map<String,Object>> rules() {
        check(global(),"无审批配置权限");
        return db.rules().stream().filter(d->scoped(parse(d).organizationId())).map(d->Map.<String,Object>of("id",d.id(),"rule",parse(d))).toList();
    }

    @Transactional
    public void save(ApprovalRule rule) {
        check(global(),"仅平台管理员可配置规则");
        require(rule.organizationId());
        check(rule.max()==null || rule.max().compareTo(rule.min())>0,"预算上限必须大于下限");
        if(rule.enabled()) {
            if(rule.organizationId()!=null) {
                Org host=db.org(rule.organizationId());
                check(host!=null && rule.type().equals(host.type()),"规则适用组织不存在、已停用或类型不符");
                route(host,rule);
            }
            for(var step:rule.steps()) {
                if(step.organizationId()!=null) {
                    Org org=db.org(step.organizationId());
                    check(org!=null && step.type().equals(org.type()),"指定的额外审批组织不可用或类型不符");
                }
            }
        }
        try {
            String text=json.writeValueAsString(rule);
            if(rule.id()==null) db.addRule(rule,text);
            else changed(db.updateRule(rule,text));
        } catch(JsonProcessingException e) { throw new IllegalStateException(e); }
    }

    // 未指定固定组织的节点沿主办组织的实际父链解析，层级、数量和顺序均由规则决定。
    List<Org> route(Org host,ApprovalRule rule) {
        return route(host,rule,db::org);
    }
    private List<Org> route(Org host,ApprovalRule rule,java.util.function.Function<Long,Org> lookup) {
        Map<String,Org> chain=new HashMap<>();
        for(Org org=host;org!=null;) {
            check(chain.put(org.type(),org)==null,"主办组织层级异常");
            if(org.parentId()==null) break;
            org=lookup.apply(org.parentId());
            check(org!=null,"上级组织不存在或已停用");
        }
        if(rule.organizationId()!=null)
            check(rule.organizationId().equals(host.id()),"该规则不适用于当前主办组织");
        List<Org> chainRows=new ArrayList<>(chain.values());
        for(ApprovalRule.Step step:rule.steps()) if(step.organizationId()!=null) {
            Long fixed=step.organizationId();
            check("FUNCTIONAL_DEPARTMENT".equals(step.type()) || chainRows.stream().anyMatch(o->o.id().equals(fixed)),
                    "审批节点「"+step.name()+"」必须位于主办组织的上级路线内");
        }
        check(!rule.steps().isEmpty(),"审批规则没有节点");
        return rule.steps().stream().map(step->{
            Org org=step.organizationId()==null ? chain.get(step.type()) : lookup.apply(step.organizationId());
            check(org!=null && step.type().equals(org.type()),"无法解析审批节点："+step.name());
            return org;
        }).toList();
    }

    private List<Long> recipients(Org org,Header h,boolean global) {
        var ids=eligible(org,h.hostOrganizationId,h.creatorId,global).stream().map(Actor::id).toList();
        check(!ids.isEmpty(),org.name()+"尚未配置有效的立项审批人员（组织 ADMIN），请联系管理员配置。");
        return ids;
    }

    private void notify(Header h,List<Long> ids,String type,String title,String message) {
        events.publishEvent(new ApprovalNotification.Message(h.id,ids,type,title,"《"+h.title+"》"+message));
    }

    boolean missingRule(Header h) {
        return "DRAFT".equals(h.applicationStatus) && h.activityTypeId!=null
                && unique(db.candidates(h.hostType,h.hostOrganizationId,h.activityTypeId,h.totalBudget))==null;
    }

    void start(Header h,ApplicationForm form) { start(h,form,false); }

    List<String> start(Header h,ApplicationForm form,boolean preview) {
        Org host=db.org(h.hostOrganizationId);
        check(host!=null,"主办组织不可用");
        Definition d=unique(db.lockCandidates(host.type(),host.id(),form.activityTypeId(),h.totalBudget));
        check(d!=null,"没有匹配主办组织「"+host.name()+"」的启用立项审批规则，请管理员配置。");
        ApprovalRule r=parse(d);
        var orgs=route(host,r);
        var labels=java.util.stream.IntStream.range(0,orgs.size()).mapToObj(i->orgs.get(i).name()+" · "+r.steps().get(i).name()).toList();
        if(parallel.prepare(h,d,orgs,preview)) return List.of("沿用已通过的行政审批");
        var recipients=orgs.stream().map(o->recipients(o,h,r.allowGlobal())).toList();
        if(preview) return labels;
        Flow flow=new Flow();
        db.start(h,d,r,flow);
        changed(db.submitted(flow.id,h.creatorId,h.id));
        for(int i=0;i<orgs.size();i++) db.node(flow.id,orgs.get(i),r.steps().get(i).name(),i+1);
        notify(h,recipients.get(0),APPROVAL_PENDING,"立项待审批","待处理："+r.steps().get(0).name());
        notify(h,List.of(h.creatorId),APPLICATION_SUBMITTED,"立项已提交","已提交，当前节点："+r.steps().get(0).name());
        return labels;
    }

    private boolean permitted(Header h,Flow flow,Node node,String operation) {
        if(node==null || !"PENDING".equals(node.nodeStatus()) || user().equals(h.creatorId)) return false;
        boolean same=!global() && node.organizationId().equals(current());
        boolean external=same && !permissions.canManageOrganization(h.hostOrganizationId);
        Org extra=external?db.org(node.organizationId()):null;
        boolean local=same && (!external || (extra!=null
            && "FUNCTIONAL_DEPARTMENT".equals(extra.type())
            && db.specialists(node.organizationId()).contains(user())));
        if(!local && !(global() && flow.allowGlobal))
            return !global() && current()!=null && grants.approval(node.id(),operation!=null,operation);
        return db.actors(node.organizationId(),h.creatorId,flow.allowGlobal).stream().anyMatch(a->
                user().equals(a.id()) && ((local && a.localAdmin()) || (global() && a.globalAdmin())));
    }

    Long task(Header h) {
        if(!"PENDING_APPROVAL".equals(h.applicationStatus) || user().equals(h.creatorId)) return null;
        Flow flow=db.active(h.id);
        if(flow==null || flow.applicationVersion!=h.revision) return null;
        Node n=db.step(flow.id,flow.currentStep);
        return permitted(h,flow,n,null) ? n.id() : null;
    }

    public List<Header> inbox(Long org,Long type,LocalDate fromDate,LocalDate toDate) {
        check(global() || current()!=null,"无审批授权");
        return db.inbox(user(),global(),current(),org,type,fromDate,toDate).stream()
                .filter(h->task(h)!=null).toList();
    }

    List<Map<String,Object>> progress(Long id) { return db.progress(id); }

    boolean withdrawable(Header h) {
        Flow flow=db.active(h.id);
        return parallel.approvedAdmin(h.id) || flow!=null && flow.applicationVersion==h.revision && (flow.currentStep==1 || flow.allowWithdraw);
    }

    private Flow locked(Header h) {
        Flow flow=db.lock(h.id);
        check("PENDING_APPROVAL".equals(h.applicationStatus) && flow!=null && flow.applicationVersion==h.revision,
                "当前申请版本没有有效审批流程");
        return flow;
    }

    void withdraw(Header h) {
        parallel.stopFund(h.id);
        if(parallel.approvedAdmin(h.id)) return;
        Flow f=locked(h);
        check(f.currentStep==1 || f.allowWithdraw,"当前流程已有审批决定，规则不允许撤回");
        Node n=db.step(f.id,f.currentStep);
        changed(db.decide(n.id(),"WITHDRAWN"));
        changed(db.log(n.id(),user(),"WITHDRAW","撤回申请"));
        db.cancel(f.id);
        changed(db.finish(f.id,"WITHDRAWN"));
        notify(h,List.of(h.creatorId),APPROVAL_COMPLETED,"立项已撤回","已撤回");
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void decide(Long id,int version,Long nodeId,String action,String opinion) {
        check(opinion!=null && !opinion.isBlank() && opinion.length()<=1000,"请填写审批意见，最多1000字");
        String status=switch(action) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            case "RETURN" -> "RETURNED";
            default -> throw new BusinessException("无效审批操作");
        };
        check(applications.lock(id)!=null,"申请不存在");
        Header h=applications.find(id);
        check(version==h.revision,"申请版本已变化");
        Flow f=locked(h);
        Node n=db.step(f.id,f.currentStep);
        check(n!=null && n.id().equals(nodeId),"该节点不是当前审批节点");
        if(!permitted(h,f,n,action)) throw new BusinessException(403,"无权审批此节点或申请人不能自审");
        changed(db.decide(nodeId,status));
        changed(db.log(nodeId,user(),action,opinion.strip()));
        Node next="APPROVED".equals(status) ? db.step(f.id,f.currentStep+1) : null;
        if(next!=null) {
            var ids=recipients(new Org(next.organizationId(),null,next.organizationName(),null),h,f.allowGlobal);
            changed(db.activate(next.id()));
            changed(db.next(f.id,f.currentStep));
            notify(h,ids,APPROVAL_PENDING,"立项待审批","待处理："+next.nodeName());
            notify(h,List.of(h.creatorId),APPROVAL_COMPLETED,"立项审批进度",n.nodeName()+"已通过，下一步："+next.nodeName());
        } else {
            db.cancel(f.id);
            changed(db.finish(f.id,status));
            parallel.finish(id,status,false);
        }
        notify(h,List.of(user()),APPROVAL_COMPLETED,"审批已办理",n.nodeName()+"已办理");
    }

    Long convert(Header h,ApplicationForm f) {
        check("APPROVED".equals(h.applicationStatus) && user().equals(h.creatorId),"仅申请人可转换已通过的立项");
        check(h.activityId==null,"该申请已生成正式活动");
        var dto=approvedForm(h,f,bookings);
        Long activity=activities.create(dto);
        changed(db.linkActivity(h.id,activity));
        parallel.bind(h.id,activity);
        bookings.link(h.id,activity,f.venues().size());
        return activity;
    }

    static ActivityCreateDTO approvedForm(Header h, ApplicationForm f, VenueBookingService bookings) {
        ActivityCreateDTO dto=new ActivityCreateDTO();
        dto.setActivityName(f.title());
        dto.setAttendanceMode(f.attendanceMode());
        dto.setForceParticipation(f.forceParticipation());
        dto.setTypeId(f.activityTypeId());
        dto.setLocation(f.venues().isEmpty()?f.location():bookings.prepare(h,f));
        dto.setDescription(f.content());
        dto.setMaxParticipants(f.participants());
        dto.setStartTime(f.startTime());
        dto.setEndTime(f.endTime());
        dto.setSignupStartTime(f.preparationStart());
        dto.setSignupEndTime(f.startTime());
        dto.setHostOrganizationId(f.hostOrganizationId());
        dto.setUndertakingOrganizationIds(f.undertakingOrganizationIds());
        dto.setOwnerId(h.creatorId);
        return dto;
    }
}
