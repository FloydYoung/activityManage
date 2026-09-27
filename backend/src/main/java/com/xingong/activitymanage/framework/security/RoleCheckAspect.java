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
    public void checkRole(RequiresRole requiresRole) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED.getCode(), "请先登录");
        }
        for (String role : requiresRole.value()) {
            if (loginUser.getRoles() != null && loginUser.getRoles().contains(role)) {
                return;
            }
        }
        throw new BusinessException(ResultCode.FORBIDDEN.getCode(), "无访问权限");
    }
}
