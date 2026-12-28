package com.xingong.activitymanage.framework.security;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

/**
 * 角色权限校验切面（配合 @RequiresRole 使用）
 */
@Aspect
@Component
public class RoleCheckAspect {

    @Before("@annotation(requiresRole)")
    public void enforce(org.aspectj.lang.JoinPoint join, RequiresRole requiresRole) {
        var user=SecurityUtils.getLoginUser();
        if(user!=null && com.xingong.activitymanage.common.security.DynamicAccess.custom(user.activeWorkspace)){
            var rule=((org.aspectj.lang.reflect.MethodSignature)join.getSignature()).getMethod()
                    .getAnnotation(com.xingong.activitymanage.common.annotation.RequiresPermission.class);
            var access=com.xingong.activitymanage.common.security.DynamicAccess.current();
            if(rule!=null && (rule.all()?access.all(rule.value()):access.any(rule.value())))return;
            throw com.xingong.activitymanage.common.security.DynamicAccess.denied();
        }
        checkRole(requiresRole);
    }

    public void checkRole(RequiresRole requiresRole) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        if (!requiresRole.financeRole().isEmpty()) {
            var ctx = loginUser.getOrganizationContext();
            if ("FINANCE".equals(loginUser.activeWorkspace) && ctx != null && ctx.currentOrganizationId() != null
                    && ctx.currentRoles().contains(requiresRole.financeRole())) return;
            throw new BusinessException(403, "当前工作空间无此财务操作权限");
        }
        if (requiresRole.finance() && "FINANCE".equals(loginUser.activeWorkspace) && loginUser.getOrganizationContext() != null
                && loginUser.getOrganizationContext().currentOrganizationId() != null
                && loginUser.getOrganizationContext().currentRoles().stream()
                    .anyMatch(r -> "FINANCE_APPROVER".equals(r) || "FINANCE_MANAGER".equals(r))) return;
        if (requiresRole.activityAdmin() && !loginUser.miniSession && loginUser.getOrganizationContext() != null
                && loginUser.getOrganizationContext().currentOrganizationId() != null
                && loginUser.activeWorkspace != null && java.util.Set.of("SCHOOL","COLLEGE","DEPARTMENT","FUNCTIONAL_DEPARTMENT").contains(loginUser.activeWorkspace)
                && loginUser.getOrganizationContext().currentRoles().contains("ADMIN")) {
            return;
        }
        for (String role : requiresRole.value()) {
            if ("ADMIN".equals(role) && !"SYSTEM".equals(loginUser.activeWorkspace)) continue;
            if (loginUser.effectiveRoles() != null && loginUser.effectiveRoles().contains(role)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无访问权限");
    }
}
