package com.xingong.activitymanage.framework.security;

import com.xingong.activitymanage.activity.application.ApprovalController;
import com.xingong.activitymanage.activity.controller.ActivityController;
import com.xingong.activitymanage.activity.controller.RegistrationController;
import com.xingong.activitymanage.activity.fund.ExecutionController;
import com.xingong.activitymanage.activity.fund.FundController;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.WorkspacePolicy;
import com.xingong.activitymanage.system.controller.UserController;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PlatformBoundaryTest {
    private final LoginUser user = new LoginUser();
    private final RoleCheckAspect aspect = new RoleCheckAspect();
    private final List<String> local = List.of("ADMIN","FINANCE_APPROVER");
    private final OrganizationContext context = new OrganizationContext(
            List.of(new OrganizationContext.Affiliation(1L,"C","学院","COLLEGE",1L,"学院",false,true,local)),
            1L,1L,local,Set.of(), OrganizationContext.Scope.GLOBAL);

    @BeforeEach void login(){
        user.setRoles(List.of("ADMIN","ACTIVITY_OWNER"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null));
    }
    @AfterEach void logout(){ SecurityContextHolder.clearContext(); }

    private void verify(Class<?> controller,String method,boolean allowed){
        var role=Arrays.stream(controller.getDeclaredMethods()).filter(m->m.getName().equals(method))
                .findFirst().orElseThrow().getAnnotation(RequiresRole.class);
        assertNotNull(role);
        if(allowed) aspect.checkRole(role);
        else assertThrows(BusinessException.class,()->aspect.checkRole(role));
    }
    @Test void switchSeparatesConfigurationFromBusiness(){
        WorkspacePolicy.apply(user,context,"SYSTEM",true);
        verify(UserController.class,"page",true);
        verify(UserController.class,"assignRoles",true);
        verify(com.xingong.activitymanage.system.controller.RoleController.class,"catalog",true);
        verify(ApprovalController.class,"save",true);
        verify(FundController.class,"save",true);
        verify(ExecutionController.class,"rules",true);
        verify(ExecutionController.class,"act",false);
        verify(ActivityController.class,"audit",false);
        verify(RegistrationController.class,"page",false);
        verify(FundController.class,"decide",false);
        verify(FundController.class,"pay",false);
        WorkspacePolicy.apply(user,context,"COLLEGE",true);
        verify(ActivityController.class,"audit",true);
        verify(ApprovalController.class,"save",false);
        verify(UserController.class,"page",false);
        verify(UserController.class,"assignRoles",false);
        verify(com.xingong.activitymanage.system.controller.RoleController.class,"catalog",false);
        verify(FundController.class,"decide",false);
        WorkspacePolicy.apply(user,context,"FINANCE",true);
        verify(ActivityController.class,"audit",false);
        verify(FundController.class,"decide",true);
        verify(FundController.class,"pay",false);
        WorkspacePolicy.apply(user,context,"OWNER",true);
        verify(RegistrationController.class,"page",true);
        verify(FundController.class,"decide",false);
        verify(ActivityController.class,"audit",false);
    }

    @Test void revokedOrganizationDoesNotFallBackToPlatform(){
        WorkspacePolicy.apply(user,context,"COLLEGE",true);
        var refreshed=new OrganizationContext(List.of(),null,null,List.of(),Set.of(),OrganizationContext.Scope.GLOBAL);
        WorkspacePolicy.apply(user,refreshed,"COLLEGE",false);
        verify(ActivityController.class,"audit",false);
        verify(UserController.class,"assignRoles",false);
        assertNull(user.activeWorkspace);
    }

    @Test void lastAdministratorIsProtected(){
        var mapper=org.mockito.Mockito.mock(com.xingong.activitymanage.system.mapper.SysRoleMapper.class,
                org.mockito.Mockito.CALLS_REAL_METHODS);
        org.mockito.Mockito.when(mapper.lockAdministrators()).thenReturn(List.of(1L));
        assertThrows(BusinessException.class,()->mapper.protectAdministrator(1L));
        assertDoesNotThrow(()->mapper.protectAdministrator(2L));
    }

    @Test void managerCannotApproveAndStudentCannotInheritOwner(){
        var roles=List.of("FINANCE_MANAGER");
        WorkspacePolicy.apply(user,new OrganizationContext(
            List.of(new OrganizationContext.Affiliation(1L,"C","C","COLLEGE",1L,"C",false,true,roles)),
            1L,1L,roles,Set.of(),OrganizationContext.Scope.SELF),"FINANCE",true);
        verify(FundController.class,"decide",false);
        verify(FundController.class,"pay",true);
        verify(ActivityController.class,"audit",false);
        user.setRoles(List.of("STUDENT","ACTIVITY_OWNER"));
        WorkspacePolicy.applyMini(user,context);
        assertEquals(List.of("STUDENT"),user.effectiveRoles());
        verify(RegistrationController.class,"page",false);
    }

    @Test void studentHasNoAdminWorkspace(){
        user.setRoles(List.of("STUDENT"));
        WorkspacePolicy.apply(user,context,null,false);
        assertTrue(user.workspaces.isEmpty());
        verify(ActivityController.class,"audit",false);
        verify(UserController.class,"page",false);
        verify(UserController.class,"assignRoles",false);
        verify(com.xingong.activitymanage.system.controller.RoleController.class,"catalog",false);
        verify(FundController.class,"decide",false);
    }
}
