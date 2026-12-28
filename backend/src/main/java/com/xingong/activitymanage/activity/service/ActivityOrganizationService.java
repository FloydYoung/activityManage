package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.common.security.DynamicAccess;
import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper.Link;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper.Option;
import com.xingong.activitymanage.activity.vo.ActivityOwnerCandidateVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ActivityOrganizationService {
    private final ActivityOrganizationMapper mapper;
    private final OrganizationPermissionService permissions;

    public ActivityOrganizationService(ActivityOrganizationMapper mapper, OrganizationPermissionService permissions) {
        this.mapper = mapper;
        this.permissions = permissions;
    }

    public record Options(List<Option> organizations, Set<Long> hostIds, Long recommendedHostId) {}
    public record Plan(Long host, List<Long> undertaking, Long owner) {}

    private record Access(boolean scoped, Set<Long> scope, boolean owner, Long currentOwnerOrg) {
        boolean host(Long id) {
            return id != null && ((scoped && scope.contains(id)) || (owner && id.equals(currentOwnerOrg)));
        }

        boolean manages(Long creator, List<Link> links) {
            // 行政管理范围以主办组织为准，负责人另按本人及实际授权判断。
            if (scoped && links.stream().anyMatch(l -> "HOST".equals(l.organizationRole())
                    && scope.contains(l.organizationId()))) return true;
            return owner && Objects.equals(creator, SecurityUtils.getUserId())
                    && ((!scoped && links.isEmpty()) || links.stream().anyMatch(l -> l.organizationId().equals(currentOwnerOrg)));
        }
    }

    private Access access() {
        boolean owner = SecurityUtils.hasRole(Constants.ROLE_ACTIVITY_OWNER);
        var user = SecurityUtils.getLoginUser();
        if (user == null || user.getOrganizationContext() == null)
            return new Access(false, Set.of(), owner, null);
        var range = permissions.dataRange();
        boolean scoped = permissions.hasCurrentRole("ADMIN") && (range.scope() == Scope.CURRENT_ORGANIZATION || range.scope() == Scope.ORGANIZATION_AND_DESCENDANTS);
        Long ownerOrg = permissions.hasCurrentRole(Constants.ROLE_ACTIVITY_OWNER) ? range.currentOrganizationId() : null;
        return new Access(scoped, range.organizationIds(), owner, ownerOrg);
    }

    public Options options() {
        var access = access();
        var orgs = mapper.enabled();
        var ids = orgs.stream().map(Option::id).filter(access::host).collect(Collectors.toSet());
        Long current = permissions.current().currentOrganizationId();
        return new Options(orgs, ids, current != null && ids.contains(current) ? current : null);
    }

    private Set<Long> validate(Long host, List<Long> others, Access access) {
        if (host == null) throw new BusinessException("请选择主办组织");
        if (!access.host(host)) throw denied();
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(host);
        for (Long org : others) {
            if (org == null || !ids.add(org)) throw new BusinessException("主办及承办组织不能重复或为空");
        }
        var enabled = mapper.lockEnabled(ids);
        if (enabled.size() != ids.size()) throw new BusinessException("所选组织不存在或已停用");
        for (var org : enabled) {
            if (!Set.of("COLLEGE", "DEPARTMENT", "FUNCTIONAL_DEPARTMENT").contains(org.orgType())
                    && !(org.id().equals(host) && "SCHOOL".equals(org.orgType())))
                throw new BusinessException("学校仅可作为校级活动主办组织");
        }
        return ids;
    }

    // 仅立项终审内部使用：按申请人的真实授权校验，绝不借用终审人的工作空间。
    public Plan approvedPlan(Long host,List<Long> others,Long applicant) {
        if(applicant==null || host==null || mapper.lockOwnerGrants(applicant,List.of(host)).isEmpty())
            throw new BusinessException("申请人在主办组织的负责人授权已失效");
        validate(host,others,new Access(false,Set.of(),true,host));
        return new Plan(host,List.copyOf(others),applicant);
    }

    public Plan plan(Long host, List<Long> undertaking, Long owner, boolean creating) {
        var access = access();
        List<Long> others = undertaking == null ? List.of() : undertaking;
        var ids = validate(host, others, access);
        if (!creating && owner == null) throw new BusinessException("活动缺少负责人，无法变更组织");
        Long selected = owner == null ? SecurityUtils.getUserId() : owner;
        if (creating && !access.scoped && !selected.equals(SecurityUtils.getUserId()))
            throw denied();
        requireQualified(selected, ids);
        return new Plan(host, List.copyOf(others), selected);
    }

    public List<ActivityOwnerCandidateVO> candidates(Long host, List<Long> undertaking, String keyword) {
        var access = access();
        if (!access.scoped) throw denied();
        return mapper.candidates(validate(host, undertaking == null ? List.of() : undertaking, access), keyword);
    }

    public void save(Long activityId, Plan plan) {
        mapper.insert(activityId, plan.host(), plan.undertaking());
    }

    public void replace(Activity activity, Long host, List<Long> others) {
        if (host == null && others == null) return;
        if (activity.getStatus() != ActivityStatus.DRAFT)
            throw new BusinessException("只有草稿可以变更活动组织");
        var existing = links(activity.getId());
        Long previousHost = existing.stream().filter(l -> "HOST".equals(l.organizationRole()))
                .map(Link::organizationId).findFirst().orElse(null);
        if (previousHost != null && !access().host(previousHost)) throw denied();
        if (others == null) others = existing.stream().filter(l -> "UNDERTAKING".equals(l.organizationRole()))
                .map(Link::organizationId).toList();
        var plan = plan(host == null ? previousHost : host, others, activity.getCreatorId(), false);
        mapper.remove(activity.getId());
        save(activity.getId(), plan);
    }

    public void remove(Long id) {
        mapper.remove(id);
    }

    public void validateTransfer(Long id, Long owner) {
        var ids = links(id).stream().map(Link::organizationId).toList();
        if (ids.isEmpty()) throw new BusinessException("历史活动尚未补录主办组织，暂时无法校验新负责人");
        requireQualified(owner, ids);
    }

    private void requireQualified(Long owner, Collection<Long> ids) {
        if (mapper.lockOwnerGrants(owner, ids).isEmpty())
            throw new BusinessException("负责人须为启用的活动负责人，并在主办或承办组织拥有有效的负责人授权");
    }

    private List<Link> links(Long id) {
        return mapper.links(List.of(id));
    }

    public boolean isOrganizationAdmin(Activity activity) {
        var access = access();
        return activity != null && access.scoped && access.manages(activity.getCreatorId(), links(activity.getId()));
    }

    public boolean isAuthorizedOwner(Activity activity) {
        if (!SecurityUtils.hasRole(Constants.ROLE_ACTIVITY_OWNER)
                || !Objects.equals(activity.getCreatorId(), SecurityUtils.getUserId())) return false;
        var links = links(activity.getId());
        var access = access();
        if (links.isEmpty()) return !access.scoped;
        Long current = access.currentOwnerOrg;
        return links.stream().anyMatch(l -> l.organizationId().equals(current));
    }

    public void requireCustomEditor(Activity activity){requireCustomOwner(activity,"activity:update");}

    public void requireCustomOwner(Activity activity,String code){
        var user=SecurityUtils.getLoginUser();
        var host=links(activity.getId()).stream().filter(l->"HOST".equals(l.organizationRole()))
            .map(Link::organizationId).findFirst().orElseThrow(DynamicAccess::denied);
        if(!DynamicAccess.current().has(code) || !Objects.equals(activity.getCreatorId(),user.getUserId())
            || !host.equals(user.getCurrentOrganizationId()) || mapper.lockOwnerGrants(user.getUserId(),List.of(host)).isEmpty())
            throw DynamicAccess.denied();
    }

    public void requireWrite(Activity activity) {
        if (!access().manages(activity.getCreatorId(), links(activity.getId())))
            throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权操作该活动");
    }

    public void applyScope(ActivityQuery query) {
        var access = access();
        query.restrictOrganizations(null);
        query.setMinStatus(null);
        query.setCreatorId(null);
        if (access.scoped) query.restrictOrganizations(access.scope);
        else if (access.owner) {
            query.setCreatorId(SecurityUtils.getUserId());
            query.restrictOwnerOrganization(access.currentOwnerOrg);
        }
        else if (SecurityUtils.hasRole(Constants.ROLE_STUDENT)) query.setMinStatus(ActivityStatus.PUBLISHED);
        else throw denied();
    }

    public void read(ActivityVO activity) {
        var access = access();
        var links = links(activity.getId());
        boolean visible;
        if (access.scoped) visible = links.stream().anyMatch(l -> "HOST".equals(l.organizationRole()) && access.scope.contains(l.organizationId()));
        else if (access.owner) visible = access.manages(activity.getCreatorId(), links);
        else visible = SecurityUtils.hasRole(Constants.ROLE_STUDENT) && activity.getStatus() != null
                    && activity.getStatus() >= ActivityStatus.PUBLISHED;
        if (!visible) throw denied();
        fill(activity, links, access);
    }

    public void fillPage(List<ActivityVO> rows) {
        if (rows.isEmpty()) return;
        var access = access();
        var groups = mapper.links(rows.stream().map(ActivityVO::getId).toList()).stream()
                .collect(Collectors.groupingBy(Link::activityId));
        for (var row : rows) fill(row, groups.getOrDefault(row.getId(), List.of()), access);
    }

    private void fill(ActivityVO row, List<Link> links, Access access) {
        List<ActivityVO.Undertaking> others = new ArrayList<>();
        for (var link : links) {
            if ("HOST".equals(link.organizationRole())) {
                row.setHostOrganizationId(link.organizationId());
                row.setHostOrganizationName(link.orgName());
            } else others.add(new ActivityVO.Undertaking(link.organizationId(), link.orgName()));
        }
        row.setUndertakingOrganizations(others);
        if (access.scoped || access.owner)
            row.setManagementAllowed(access.manages(row.getCreatorId(), links));
    }

    private BusinessException denied() {
        return new BusinessException(ResultCode.FORBIDDEN.getCode(), "无权在该组织范围内执行此活动操作");
    }
}
