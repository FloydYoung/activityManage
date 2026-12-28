package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.security.RoleCheckAspect;
import com.xingong.activitymanage.system.controller.UserOrganizationController;
import com.xingong.activitymanage.system.entity.*;
import com.xingong.activitymanage.system.mapper.*;
import com.xingong.activitymanage.system.service.UserOrganizationService;
import com.xingong.activitymanage.system.vo.*;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserOrganizationTest {
    private final UserOrganizationMapper members = mock(UserOrganizationMapper.class);
    private final UserOrganizationRoleMapper grants = mock(UserOrganizationRoleMapper.class);
    private final SysRoleMapper roles = mock(SysRoleMapper.class);
    private final SysUserMapper users = mock(SysUserMapper.class);
    private final StudentMapper students = mock(StudentMapper.class);
    private final UserOrganizationService service = new UserOrganizationServiceImpl(members, grants, roles, users, students);
    private final UserOrganization first = new UserOrganization(1L, 7L, 2L, 1, 1, null, null);
    private final UserOrganization second = new UserOrganization(2L, 7L, 3L, 0, 1, null, null);

    UserOrganizationTest() {
        when(members.lockUser(7L)).thenReturn(7L);
        when(members.lockOrgStatus(2L)).thenReturn(1);
        when(members.lockOrgStatus(3L)).thenReturn(1);
        when(members.lockOrgStatus(4L)).thenReturn(0);
        when(members.update(any())).thenReturn(1);
        SysRole role = new SysRole();
        role.setId(8L);
        role.setRoleCode("ACTIVITY_OWNER");
        when(roles.selectAll()).thenReturn(List.of(role));
    }

    @Test
    void firstIsPrimaryAndSwitchRequiresActiveMembership() {
        service.add(7L, 2L);
        verify(members).insert(new UserOrganization(null, 7L, 2L, 1, 1, null, null));
        when(members.lockMemberships(7L)).thenReturn(List.of(first));
        service.add(7L, 3L);
        verify(members).insert(new UserOrganization(null, 7L, 3L, 0, 1, null, null));
        assertThrows(BusinessException.class, () -> service.add(7L, 2L));
        assertThrows(BusinessException.class, () -> service.add(7L, 4L));
        when(members.lockMemberships(7L)).thenReturn(List.of(first, second));
        assertThrows(BusinessException.class, () -> service.setStatus(7L, 2L, 0));
        service.setPrimary(7L, 3L);
        var order = inOrder(members);
        order.verify(members).clearPrimary(7L);
        order.verify(members).update(new UserOrganization(2L, 7L, 3L, 1, 1, null, null));
    }

    @Test
    void grantsNeverEscapeUserAndOrganization() {
        assertThrows(BusinessException.class, () -> service.grant(7L, 2L, 8L));
        when(members.lockMemberships(7L)).thenReturn(List.of(first, second));
        assertThrows(BusinessException.class, () -> service.grant(7L, 2L, 99L));
        assertThrows(BusinessException.class, () -> service.grant(7L,2L,8L,java.time.LocalDateTime.now().minusMinutes(1)));
        service.grant(7L, 2L, 8L);
        service.grant(7L, 3L, 8L);
        verify(grants, times(2)).insert(any());
        var active = new UserOrganizationRole(5L, 7L, 2L, 8L, 1, null, null);
        when(grants.lockGrants(7L, 2L)).thenReturn(List.of(active));
        assertThrows(BusinessException.class, () -> service.grant(7L, 2L, 8L));
        assertThrows(BusinessException.class, () -> service.revoke(7L, 3L, 5L));
        assertThrows(BusinessException.class, () -> service.changeRole(7L, 3L, 5L, 8L));
        when(members.lockMemberships(7L)).thenReturn(List.of(first));
        assertThrows(BusinessException.class, () -> service.remove(7L, 2L));
        assertThrows(BusinessException.class, () -> service.setStatus(7L, 2L, 0));
        verify(members, never()).remove(any(), any());
        verify(roles, never()).insertUserRole(any(), any());
        verify(roles, never()).deleteUserRoleByUserId(any());
    }

    @Test
    void studentPathIsDerivedEvenForMixedRolesAndMissingProfiles() {
        when(users.selectUserById(7L)).thenReturn(new UserVO());
        when(members.isStudent(7L)).thenReturn(true);
        StudentVO profile = new StudentVO();
        profile.setCollegeName("测试学院");
        profile.setDepartmentName("测试系");
        when(students.selectByUserId(7L)).thenReturn(profile).thenReturn(null);
        var result = service.overview(7L);
        assertTrue(result.student());
        assertEquals("测试学院", result.academic().collegeName());
        assertEquals("测试系", result.academic().departmentName());
        assertNull(service.overview(7L).academic());
        assertThrows(BusinessException.class, () -> service.add(7L, 2L));
        assertThrows(BusinessException.class, () -> service.grant(7L, 2L, 8L));
        verify(members, never()).insert(any());
    }

    @Test
    void nonAdminCannotReachAnyEndpoint() {
        var target = mock(UserOrganizationService.class);
        var proxy = new AspectJProxyFactory(new UserOrganizationController(target));
        proxy.addAspect(new RoleCheckAspect());
        UserOrganizationController api = proxy.getProxy();
        LoginUser user = new LoginUser();
        user.setRoles(List.of("STUDENT", "ACTIVITY_OWNER"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null));
        try {
            for (var method : UserOrganizationController.class.getDeclaredMethods()) {
                if (!Modifier.isPublic(method.getModifiers())) continue;
                assertArrayEquals(new String[]{"ADMIN"}, method.getAnnotation(RequiresRole.class).value());
                var error = assertThrows(InvocationTargetException.class,
                        () -> method.invoke(api, new Object[method.getParameterCount()]));
                assertEquals(403, assertInstanceOf(BusinessException.class, error.getCause()).getCode());
            }
            verifyNoInteractions(target);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
