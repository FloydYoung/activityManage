package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.mapper.OrganizationPermissionMapper;
import com.xingong.activitymanage.system.mapper.OrganizationPermissionMapper.Entry;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import com.xingong.activitymanage.system.vo.OrganizationContext.*;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/** 登录、JWT 过滤器、切换接口共享的权限策略。业务查询只能从当前认证获取数据范围。 */
@Service
public class OrganizationPermissionService {
    public static final String MANAGE = "organization:manage";
    public static final String OWNER = "organization:activity-owner";
    private final OrganizationPermissionMapper mapper;
    @org.springframework.beans.factory.annotation.Autowired
    private DynamicPermissionService dynamic;

    public OrganizationPermissionService(OrganizationPermissionMapper mapper) {
        this.mapper = mapper;
    }

    // 每次请求重新加载，不从 JWT、Redis 或请求参数接收组织角色。
    public OrganizationContext resolve(LoginUser user) {
        return resolve(user, user.getCurrentOrganizationId(), false);
    }

    public OrganizationContext switchTo(Long target) {
        if (target == null) throw denied();
        return resolve(principal(), target, true);
    }

    private OrganizationContext resolve(LoginUser user, Long target, boolean switching) {
        if(dynamic!=null && user.dynamic==null) user.dynamic=dynamic.load(user);
        boolean global = user.getRoles() != null && user.getRoles().contains(Constants.ROLE_ADMIN);
        Map<Long, List<Entry>> groups = mapper.active(user.getUserId()).stream()
                .collect(Collectors.groupingBy(Entry::organizationId, LinkedHashMap::new, Collectors.toList()));
        List<Affiliation> affiliations = new ArrayList<>();
        Long primary = null;
        Affiliation selected = null;
        for (List<Entry> entries : groups.values()) {
            Entry e = entries.get(0);
            boolean academic = e.academic() == 1;
            List<String> roles = academic ? List.of() : entries.stream().map(Entry::roleCode)
                    .filter(code -> Constants.ROLE_ADMIN.equals(code) || Constants.ROLE_ACTIVITY_OWNER.equals(code)
                            || "FINANCE_APPROVER".equals(code) || "FINANCE_MANAGER".equals(code))
                    .distinct().toList();
            Affiliation org = new Affiliation(e.organizationId(), e.orgCode(), e.orgName(), e.orgType(),
                    e.collegeId(), e.collegeName(), academic, academic || global || !roles.isEmpty() || (user.dynamic!=null && user.dynamic.assigned(e.organizationId())), roles);
            affiliations.add(org);
            if (e.isPrimary() == 1) primary = org.organizationId();
            if (org.selectable() && org.organizationId().equals(target)) selected = org;
        }
        if (switching && selected == null) throw denied();
        // 旧会话未选组织时优先主要组织。显式选择失效时不自动越到另一授权范围。
        if (selected == null && (target == null || affiliations.stream().anyMatch(Affiliation::academic))) {
            Long preferred = primary;
            selected = affiliations.stream().filter(Affiliation::selectable)
                    .filter(a -> a.organizationId().equals(preferred)).findFirst()
                    .orElseGet(() -> affiliations.stream().filter(Affiliation::selectable).findFirst().orElse(null));
        }
        if(dynamic!=null && selected!=null)user.dynamic=dynamic.select(user.dynamic,selected.organizationId());
        List<String> currentRoles = selected == null ? List.of() : selected.roles();
        Set<String> permissions = new HashSet<>();
        Scope scope = Scope.SELF;
        if (global) {
            scope = Scope.GLOBAL;
            permissions.add(MANAGE);
        } else if (currentRoles.contains(Constants.ROLE_ADMIN)) {
            permissions.add(MANAGE);
            scope = switch (selected.orgType()) {
                case "SCHOOL", "COLLEGE" -> Scope.ORGANIZATION_AND_DESCENDANTS;
                default -> Scope.CURRENT_ORGANIZATION;
            };
        }
        if (currentRoles.contains(Constants.ROLE_ACTIVITY_OWNER)) permissions.add(OWNER);
        return new OrganizationContext(List.copyOf(affiliations), primary,
                selected == null ? null : selected.organizationId(), currentRoles, Set.copyOf(permissions), scope);
    }

    private LoginUser principal() {
        LoginUser user = SecurityUtils.getLoginUser();
        if (user == null) throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        return user;
    }

    public OrganizationContext current() {
        LoginUser user = principal();
        if (user.getOrganizationContext() == null) throw denied();
        return user.getOrganizationContext();
    }

    public boolean hasCurrentRole(String role) {
        return current().currentRoles().contains(role);
    }

    public void requirePermission(String permission) {
        if (!current().permissions().contains(permission)) throw denied();
    }

    public List<ScopeOrganization> manageableOrganizations() {
        requirePermission(MANAGE);
        var ctx = current();
        return mapper.scope(ctx.currentOrganizationId(), ctx.dataScope() == Scope.GLOBAL,
                ctx.dataScope() == Scope.ORGANIZATION_AND_DESCENDANTS);
    }

    /** 查询时先区分 GLOBAL、SELF，组织范围为空表示无匹配，不能省略过滤条件。 */
    public DataRange dataRange() {
        var ctx = current();
        Set<Long> ids = switch (ctx.dataScope()) {
            case GLOBAL, SELF -> Set.of();
            case CURRENT_ORGANIZATION -> Set.of(ctx.currentOrganizationId());
            case ORGANIZATION_AND_DESCENDANTS -> manageableOrganizations().stream()
                    .map(ScopeOrganization::id).collect(Collectors.toUnmodifiableSet());
        };
        return new DataRange(ctx.dataScope(), principal().getUserId(), ctx.currentOrganizationId(), ids);
    }

    public record DataRange(Scope scope, Long userId, Long currentOrganizationId, Set<Long> organizationIds) {}

    public boolean canManageOrganization(Long organizationId) {
        if (organizationId == null || !current().permissions().contains(MANAGE)) return false;
        return manageableOrganizations().stream().anyMatch(o -> o.id().equals(organizationId));
    }

    /** 目标归属和所有者须由业务表读取，不能直接采用客户端传入的值。 */
    public boolean canAccessData(Long organizationId, Long ownerId) {
        var range = dataRange();
        return switch (range.scope()) {
            case GLOBAL -> false; // 平台配置范围不代表业务记录访问权
            case CURRENT_ORGANIZATION, ORGANIZATION_AND_DESCENDANTS ->
                    organizationId != null && range.organizationIds().contains(organizationId);
            case SELF -> range.userId().equals(ownerId) && (organizationId == null
                    || organizationId.equals(range.currentOrganizationId()));
        };
    }

    private BusinessException denied() {
        return new BusinessException(ResultCode.FORBIDDEN.getCode(), "当前组织无有效授权");
    }
}
