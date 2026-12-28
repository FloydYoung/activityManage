package com.xingong.activitymanage.framework.security;

import com.xingong.activitymanage.common.annotation.*;
import com.xingong.activitymanage.common.security.*;
import com.xingong.activitymanage.system.controller.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;

@Component
public class DynamicGuard implements WebMvcConfigurer, HandlerInterceptor {
    @Override public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(this);
    }
    @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler){
        if(!(handler instanceof HandlerMethod method))return true;
        var user=SecurityUtils.getLoginUser();
        var rule=method.getMethodAnnotation(RequiresPermission.class);
        if(user==null||!DynamicAccess.custom(user.activeWorkspace)){
            if(rule!=null&&!method.hasMethodAnnotation(RequiresRole.class))throw DynamicAccess.denied();
            if(user==null||!DynamicAccess.custom(user.workspace))return true;
        }
        var type=method.getMethod().getDeclaringClass();
        if(type==WorkOrganizationController.class||
           (type==AuthController.class&&java.util.Set.of("login","logout","changePassword","info").contains(method.getMethod().getName()))||
           (type==RoleAssignmentController.class&&method.getMethod().getName().equals("mine")))return true;
        var access=DynamicAccess.current();
        if(rule==null||!(rule.all()?access.all(rule.value()):access.any(rule.value())))throw DynamicAccess.denied();
        return true;
    }
}
