package com.xingong.activitymanage.common.security;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import java.util.*;

/** 仅保存选择。每个请求从有效授权重建可选身份和本次请求的权限。 */
public final class WorkspacePolicy {
    private WorkspacePolicy() {}

    // 小程序登录不能继承同一账号在管理端的配置、组织审批或财务身份。
    public static void applyMini(LoginUser user, OrganizationContext ctx) {
        var original = user.getRoles() == null ? List.<String>of() : user.getRoles();
        user.effective = original.contains("STUDENT") ? List.of("STUDENT") : original.contains("ACTIVITY_OWNER") ? List.of("ACTIVITY_OWNER") : List.of();
        var local = user.effective.contains("ACTIVITY_OWNER") && ctx.currentRoles().contains("ACTIVITY_OWNER")
                ? List.of("ACTIVITY_OWNER") : List.<String>of();
        user.workspaces = List.of();
        user.activeWorkspace = null;
        user.setOrganizationContext(new OrganizationContext(ctx.organizations(),ctx.primaryOrganizationId(),
                ctx.currentOrganizationId(),local,local.isEmpty()?Set.of():Set.of("organization:activity-owner"),Scope.SELF));
    }

    public static void apply(LoginUser user, OrganizationContext ctx, String requested, boolean switching) {
        var roles = user.getRoles() == null ? List.<String>of() : user.getRoles();
        var choices = new ArrayList<String>();
        var org = ctx.organizations().stream()
                .filter(o -> o.organizationId().equals(ctx.currentOrganizationId()) && o.selectable() && !o.academic())
                .findFirst().orElse(null);
        var local = org == null ? List.<String>of() : ctx.currentRoles();
        if (!roles.contains("STUDENT")) {
            if (roles.contains("ADMIN")) choices.add("SYSTEM");
            if (local.contains("ADMIN")) choices.add(org.orgType());
            if (roles.contains("ACTIVITY_OWNER")) choices.add("OWNER");
            if (local.contains("FINANCE_APPROVER") || local.contains("FINANCE_MANAGER")) choices.add("FINANCE");
            if(user.dynamic!=null){
                if(user.dynamic.assigned(null))choices.add(DynamicAccess.GLOBAL);
                if(org!=null&&user.dynamic.assigned(org.organizationId()))choices.add(DynamicAccess.ORG);
            }
        }
        if (switching && !choices.contains(requested))
            throw new BusinessException(403, "当前组织未授权该工作空间");
        String active = choices.contains(requested) ? requested :
                requested == null && !choices.isEmpty() ? choices.get(0) : null;
        user.workspaces = List.copyOf(choices);
        user.activeWorkspace = active;
        if (roles.contains("STUDENT")) {
            user.effective = List.of("STUDENT");
            user.setOrganizationContext(new OrganizationContext(ctx.organizations(),ctx.primaryOrganizationId(),
                    ctx.currentOrganizationId(),List.of(),Set.of(),Scope.SELF));
            return;
        }
        boolean system = "SYSTEM".equals(active), owner = "OWNER".equals(active);
        boolean manager = org != null && org.orgType().equals(active);
        user.effective = system ? List.of("ADMIN") : owner ? List.of("ACTIVITY_OWNER") : List.of();
        var selected = local.stream().filter(r -> switch (r) {
            case "ADMIN" -> manager;
            case "ACTIVITY_OWNER" -> owner;
            case "FINANCE_APPROVER", "FINANCE_MANAGER" -> "FINANCE".equals(active);
            default -> false;
        }).toList();
        Scope scope = system ? Scope.GLOBAL : !manager ? Scope.SELF :
                Set.of("SCHOOL","COLLEGE").contains(active) ? Scope.ORGANIZATION_AND_DESCENDANTS : Scope.CURRENT_ORGANIZATION;
        Set<String> permissions = system || manager ? Set.of("organization:manage") :
                selected.contains("ACTIVITY_OWNER") ? Set.of("organization:activity-owner") : Set.of();
        user.setOrganizationContext(new OrganizationContext(ctx.organizations(), ctx.primaryOrganizationId(),
                ctx.currentOrganizationId(), selected, permissions, scope));
    }
}
