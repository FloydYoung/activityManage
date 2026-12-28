package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper;
import com.xingong.activitymanage.activity.mapper.ActivityTypeMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import static com.xingong.activitymanage.activity.application.ApplicationMapper.*;

@Service
@Transactional(readOnly=true)
public class ApplicationService {
    private final ApplicationMapper db;
    private final com.xingong.activitymanage.activity.fund.FundService funds;
    private final ParallelApproval parallel;
    private final ApprovalService approvals;
    private final OrganizationPermissionService permissions;
    private final ActivityOrganizationService organizations;
    private final ActivityOrganizationMapper grants;
    private final ActivityTypeMapper types;
    private final ApplicationFiles storage;
    private final ObjectMapper json;

    public ApplicationService(ApplicationMapper db, OrganizationPermissionService permissions,
            ActivityOrganizationService organizations, ActivityOrganizationMapper grants,
            ActivityTypeMapper types, ApplicationFiles storage, ObjectMapper mapper, ApprovalService approvals,
            com.xingong.activitymanage.activity.fund.FundService funds, ParallelApproval parallel) {
        this.funds=funds; this.parallel=parallel;
        this.approvals=approvals;
        this.db=db;
        this.permissions=permissions;
        this.organizations=organizations;
        this.grants=grants;
        this.types=types;
        this.storage=storage;
        json=mapper.copy().registerModule(new SimpleModule("application-decimals")
                .addSerializer(BigDecimal.class, ToStringSerializer.instance));
    }

    public record Snapshot(ApplicationForm form, List<Attachment> attachments, List<String> undertakingNames,
                           Map<Long,String> people,String hostName) {}

    private Long user() { return SecurityUtils.getUserId(); }

    private static void allow(boolean yes) {
        if (!yes) throw new BusinessException(403,"无权操作该立项申请，请检查工作组织及授权");
    }

    private boolean owner(Long host) {
        return SecurityUtils.hasRole("ACTIVITY_OWNER") && permissions.hasCurrentRole("ACTIVITY_OWNER")
                && host != null && host.equals(permissions.current().currentOrganizationId());
    }

    private Set<Long> validateHost(Long host,List<Long> others) {
        allow(owner(host));
        organizations.plan(host,others,user(),true);
        Set<Long> ids=new LinkedHashSet<>();
        ids.add(host);
        allow(!grants.lockOwnerGrants(user(),ids).isEmpty());
        if (others != null) ids.addAll(others);
        return ids;
    }

    public List<ActivityOwnerCandidateVO> candidates(Long host,List<Long> others,String keyword) {
        return grants.candidates(validateHost(host,others),keyword);
    }

    public List<Header> list(String status,boolean mine,int page) {
        allow(!SecurityUtils.hasRole("ADMIN"));
        var range=permissions.dataRange();
        Set<Long> ids=switch(range.scope()) {
            case GLOBAL -> Set.of();
            case SELF -> owner(range.currentOrganizationId()) ? Set.of(range.currentOrganizationId()) : Set.of();
            default -> range.organizationIds();
        };
        var rows=db.list(mine || range.scope()==Scope.SELF ? user() : null,ids,status,20L*(Math.max(1,page)-1));
        for(var row:rows) if(!user().equals(row.creatorId) || !owner(row.hostOrganizationId)) row.totalBudget=null;
        return rows;
    }

    private Header read(Long id) {
        Header h=db.find(id);
        allow(h!=null);
        var range=permissions.dataRange();
        allow(switch(range.scope()) {
            case GLOBAL -> false;
            case SELF -> user().equals(h.creatorId) && owner(h.hostOrganizationId);
            default -> range.organizationIds().contains(h.hostOrganizationId);
        } || Optional.ofNullable(approvals.task(h)).orElse(0L)>0);
        return h;
    }

    private Header lock(Long id,int revision) {
        allow(db.lock(id)!=null);
        Header h=read(id);
        if (h.revision!=revision) throw new BusinessException("申请已变更，请刷新后再操作");
        return h;
    }

    private boolean editable(Header h) {
        return user().equals(h.creatorId) && owner(h.hostOrganizationId)
                && Set.of("DRAFT","WITHDRAWN","RETURNED","REJECTED").contains(h.applicationStatus);
    }

    private boolean canWithdraw(Header h) {
        return !SecurityUtils.hasRole("ADMIN") && "PENDING_APPROVAL".equals(h.applicationStatus)
                && (user().equals(h.creatorId) || permissions.canManageOrganization(h.hostOrganizationId))
                && approvals.withdrawable(h);
    }

    private Snapshot snapshot(Header h) {
        try {
            return json.readValue(db.snapshot(h.id,h.revision),Snapshot.class);
        } catch(JsonProcessingException e) { throw new IllegalStateException("读取立项版本失败",e); }
    }

    public Map<String,Object> detail(Long id) {
        Header h=read(id);
        boolean visible=user().equals(h.creatorId) && owner(h.hostOrganizationId);
        var data=snapshot(h);
        Object view=data;
        if(!visible){
            h.totalBudget=null;
            com.fasterxml.jackson.databind.node.ObjectNode safe=json.valueToTree(data);
            ((com.fasterxml.jackson.databind.node.ObjectNode)safe.path("form")).putArray("budgets");
            safe.set("attachments",json.valueToTree(data.attachments().stream().filter(x->!"预算说明".equals(x.category())).toList()));
            view=safe;
        }
        Map<String,Object> result=new HashMap<>(Map.of("header",h,"snapshot",view,"history",db.history(id),
                "scopeConfigurable","DRAFT".equals(h.applicationStatus) && permissions.hasCurrentRole("ADMIN") && permissions.canManageOrganization(h.hostOrganizationId),
                "missingRule",visible && approvals.missingRule(h),"editable",editable(h),"withdrawable",canWithdraw(h),"progress",approvals.progress(id),
                "task",Optional.ofNullable(approvals.task(h)).orElse(0L),
                "convertible","APPROVED".equals(h.applicationStatus) && h.activityId==null
                        && user().equals(h.creatorId) && owner(h.hostOrganizationId)));
        result.put("finance",parallel.progress(id,visible));
        result.put("budgetVisible",visible);
        return result;
    }

    // 管理员仅可单独调整未提交草稿的参与要求，不能替申请人修改方案或提交。
    @Transactional
    public void configure(Long id,int revision,boolean forced,List<ApplicationForm.Target> targets) {
        Header h=lock(id,revision);
        allow("DRAFT".equals(h.applicationStatus) && permissions.hasCurrentRole("ADMIN") && permissions.canManageOrganization(h.hostOrganizationId));
        var old=snapshot(h);
        com.fasterxml.jackson.databind.node.ObjectNode node=json.valueToTree(old.form());
        node.put("forceParticipation",forced);
        node.set("participationScopes",json.valueToTree(targets));
        var form=json.convertValue(node,ApplicationForm.class);
        scopes(form,false);
        db.setParticipation(id,forced);
        record(h,"SCOPE","DRAFT",new Snapshot(form,old.attachments(),old.undertakingNames(),old.people(),old.hostName()));
    }

    public List<ApplicationForm.Target> targets(Long host) {
        var range=permissions.dataRange();
        allow(range.scope()!=Scope.GLOBAL);
        allow(!SecurityUtils.hasRole("STUDENT") && (owner(host) || permissions.canManageOrganization(host)));
        return db.targets(host,false);
    }

    private void scopes(ApplicationForm f,boolean frozen) {
        if (!f.forceParticipation()) return;
        var rows=f.participationScopes();
        if (rows.isEmpty()) throw new BusinessException("请选择强制参与范围");
        var allowed=new HashMap<String,ApplicationForm.Target>();
        // 已锁定的版本只能复用数据库中的范围；校验组织是否仍存在且学籍路径有效。
        var options=targets(f.hostOrganizationId());
        for (var target:options) allowed.put(target.key(),target);
        for (int i=0;i<rows.size();i++) {
            var target=allowed.remove(rows.get(i).key());
            if (target==null) throw new BusinessException("参与范围已停用、越权或重复，请重新选择");
            if ("SCHOOL".equals(target.scopeType()) && rows.size()!=1)
                throw new BusinessException("全校范围不能与其他范围混选");
            if (!frozen) rows.set(i,target); // 名称只从数据库读取，转换时保留审批快照
        }
    }

    private void storeTargets(Long id,ApplicationForm f) {
        db.clearScopes(id);
        if (f.forceParticipation()) db.saveScopes(id,f.participationScopes());
    }

    private Snapshot validate(ApplicationForm f,boolean submit,List<Attachment> files) {
        f.validate(submit);
        f.total();
        var ids=validateHost(f.hostOrganizationId(),f.undertakingOrganizationIds());
        scopes(f,false);
        if (f.activityTypeId()!=null) {
            var type=types.selectById(f.activityTypeId());
            if (type==null || !Integer.valueOf(1).equals(type.getStatus())) throw new BusinessException("活动类型不可用");
        }
        Map<Long,String> people=new LinkedHashMap<>();
        for(var task:f.tasks()) {
            Long person=task.ownerId();
            if(person==null || people.containsKey(person)) continue;
            if(grants.lockOwnerGrants(person,ids).isEmpty()) throw new BusinessException("任务负责人缺少有效的活动组织授权");
            people.put(person,db.person(person));
        }
        if(submit) {
            if(files.isEmpty()) throw new BusinessException("请至少上传一份立项材料");
            for(var file:files) storage.load(file.fileId());
        }
        return new Snapshot(f,files,f.undertakingOrganizationIds().stream().map(db::organization).toList(),people,db.organization(f.hostOrganizationId()));
    }

    private void record(Header h,String action,String status,Snapshot data) {
        if (!"CREATE".equals(action)) {
            db.advance(h.id,status);
            h.revision++;
        }
        h.applicationStatus=status;
        if ("DRAFT".equals(status) || "SUBMIT".equals(action)) storeTargets(h.id,data.form());
        try {
            db.log(h,user(),action,json.writeValueAsString(data));
        } catch(JsonProcessingException e) { throw new IllegalStateException("保存立项版本失败",e); }
    }

    @Transactional
    public Long save(Long id,int revision,ApplicationForm f) {
        Header h;
        if(id==null) {
            h=new Header();
            h.creatorId=user();
            h.applicationNo="LX"+UUID.randomUUID().toString().replace("-","");
            h.revision=1;
        } else {
            h=lock(id,revision);
            allow(editable(h) && h.hostOrganizationId.equals(f.hostOrganizationId()));
        }
        Snapshot data=validate(f,false,id==null ? List.of() : db.files(id));
        h.totalBudget=f.total();
        if(id==null) db.create(h,f);
        else {
            db.edit(h,f);
            db.clearOrganizations(id);
            db.clearBudget(id);
        }
        for(Long org:f.undertakingOrganizationIds()) db.link(h.id,org);
        for(var line:f.budgets()) db.budget(h.id,line);
        record(h,id==null?"CREATE":"EDIT","DRAFT",data);
        return h.id;
    }

    @Transactional
    public Object preview(Long id,int revision) {
        var h=lock(id,revision);
        allow(editable(h));
        var data=snapshot(h);
        var f=data.form();
        if(f.activityTypeId()==null) throw new BusinessException("请选择活动类型");
        return Map.of("administration",approvals.start(h,f,true),
            "finance",f.needsFunding()?funds.initial(h,f,data.attachments(),true):List.of("无需审批"));
    }

    @Transactional
    public void submit(Long id,int revision) {
        Header h=lock(id,revision);
        allow(editable(h));
        Snapshot data=validate(snapshot(h).form,true,db.files(id));
        if(h.totalBudget.compareTo(data.form.total())!=0) throw new BusinessException("预算不一致，请重新保存草稿");
        record(h,"SUBMIT","PENDING_APPROVAL",data);
        approvals.start(h,data.form);
        if(data.form.needsFunding()) funds.initial(h,data.form,data.attachments(),false);
        else parallel.noFunding(id);
        if(parallel.approvedAdmin(id)) parallel.finish(id,"APPROVED",false);
    }

    @Transactional
    public void withdraw(Long id,int revision) {
        Header h=lock(id,revision);
        allow(canWithdraw(h));
        approvals.withdraw(h);
        record(h,"WITHDRAW","WITHDRAWN",snapshot(h));
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Long convert(Long id,int revision) {
        Header h=lock(id,revision);
        allow(user().equals(h.creatorId) && owner(h.hostOrganizationId));
        ApplicationForm form=snapshot(h).form;
        validateHost(h.hostOrganizationId,form.undertakingOrganizationIds());
        scopes(form,true);
        Long activityId=approvals.convert(h,form);
        if (form.forceParticipation()) db.publishScopes(activityId,form.participationScopes());
        return activityId;
    }

    @Transactional
    public void changeFile(Long id,int revision,Long remove,String category,
                           org.springframework.web.multipart.MultipartFile file) {
        Header h=lock(id,revision);
        allow(editable(h));
        validateHost(h.hostOrganizationId,List.of());
        var old=snapshot(h);
        if(remove==null) {
            if(old.attachments.size()>=20) throw new BusinessException("每份申请最多20个附件");
            db.attach(id,storage.save(category,file),category);
        } else allow(db.detach(id,remove)==1);
        record(h,remove==null?"UPLOAD":"REMOVE","DRAFT",
                new Snapshot(old.form,db.files(id),old.undertakingNames,old.people,old.hostName));
    }

    public com.xingong.activitymanage.system.file.FileAccessService.AuthorizedFile download(Long id,Long file) {
        Header h=read(id);
        allow(db.files(id).stream().anyMatch(a->a.fileId().equals(file)
                && (!"预算说明".equals(a.category()) || user().equals(h.creatorId) && owner(h.hostOrganizationId))));
        return storage.load(file);
    }
}
