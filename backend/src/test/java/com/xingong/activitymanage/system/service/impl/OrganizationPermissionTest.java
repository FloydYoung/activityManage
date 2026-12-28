package com.xingong.activitymanage.system.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.JwtUtils;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.framework.security.JwtAuthenticationTokenFilter;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.OrganizationPermissionMapper;
import com.xingong.activitymanage.system.mapper.OrganizationPermissionMapper.Entry;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import com.xingong.activitymanage.system.vo.OrganizationContext.ScopeOrganization;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrganizationPermissionTest {
    private final OrganizationPermissionMapper mapper = mock(OrganizationPermissionMapper.class);
    private final OrganizationPermissionService permissions = new OrganizationPermissionService(mapper);
    private final JwtUtils jwt = new JwtUtils();
    private final RedisCache redis = mock(RedisCache.class);
    private final SysUserMapper users = mock(SysUserMapper.class);
    private final SysRoleMapper roles = mock(SysRoleMapper.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JwtAuthenticationTokenFilter filter = new JwtAuthenticationTokenFilter(jwt, redis, users, permissions);
    private final AuthServiceImpl auth = new AuthServiceImpl(users, roles, encoder, jwt, redis, permissions);
    private final ObjectMapper json = new ObjectMapper();
    private final Map<String, String> sessions = new HashMap<>();
    private final Entry college = new Entry(2L,"C","学院","COLLEGE",2L,"学院",1,0,"ADMIN");
    private final Entry dept = new Entry(3L,"D","系","DEPARTMENT",2L,"学院",0,0,"ADMIN");
    private final Entry noGrant = new Entry(2L,"C","学院","COLLEGE",2L,"学院",1,0,null);
    private final Entry owner = new Entry(4L,"A","职能部门","FUNCTIONAL_DEPARTMENT",null,null,0,0,"ACTIVITY_OWNER");

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(jwt, "secret", UUID.randomUUID().toString());
        ReflectionTestUtils.setField(jwt, "expireMinutes", 30L);
        doAnswer(call -> {
            sessions.put(call.getArgument(0), json.writeValueAsString(call.getArgument(1)));
            return null;
        }).when(redis).setObject(anyString(), any(LoginUser.class), eq(30L), eq(TimeUnit.MINUTES));
        when(redis.getObject(anyString(), eq(LoginUser.class))).thenAnswer(call -> {
            String cached = sessions.get(call.getArgument(0));
            return cached == null ? null : json.readValue(cached, LoginUser.class);
        });
        when(redis.updateExistingSession(anyString(), any())).thenAnswer(call ->
                sessions.replace(call.getArgument(0), json.writeValueAsString(call.getArgument(1))) != null);
        when(users.selectMustChangePassword(7L)).thenReturn(0);
        when(mapper.active(7L)).thenReturn(List.of());
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    private String login(String... codes) {
        SysUser user = new SysUser();
        user.setId(7L);
        user.setStatus(1);
        user.setUsername("fixture");
        user.setPassword("encoded");
        when(users.selectByUsername("fixture")).thenReturn(user);
        when(encoder.matches("input", "encoded")).thenReturn(true);
        when(roles.selectRolesByUserId(7L)).thenReturn(Arrays.stream(codes).map(code -> {
            SysRole role = new SysRole();
            role.setRoleCode(code);
            return role;
        }).toList());
        return auth.login("fixture", "input");
    }

    private void request(String token) throws Exception {
        SecurityContextHolder.clearContext();
        var req = new MockHttpServletRequest("GET", "/api/auth/info");
        req.addHeader(Constants.TOKEN_HEADER, Constants.TOKEN_PREFIX + token);
        req.addHeader("X-Organization-Id", "999");
        req.setParameter("organizationId", "999");
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
    }

    @Test
    void globalAdminAndLegacySessionWithoutOrganization() throws Exception {
        String token = login("ADMIN");
        assertEquals(Set.of("sub","jti","iat","exp","username"), jwt.parseToken(token).keySet());
        String key = Constants.LOGIN_TOKEN_KEY + "7:" + jwt.getUuid(token);
        var old = json.readTree(sessions.get(key));
        ((com.fasterxml.jackson.databind.node.ObjectNode) old).remove("currentOrganizationId");
        sessions.put(key, old.toString());
        request(token);
        assertEquals(List.of("ADMIN"), auth.getInfo().getRoles());
        assertTrue(SecurityUtils.hasRole("ADMIN"));
        assertEquals(Scope.GLOBAL, permissions.dataRange().scope());
        assertTrue(permissions.canAccessData(999L, 12L));
        assertNull(permissions.current().currentOrganizationId());
        assertThrows(BusinessException.class, () -> auth.switchOrganization(999L));
    }

    @Test
    void studentUsesAcademicPathAndOnlySelf() throws Exception {
        when(mapper.active(7L)).thenReturn(List.of(new Entry(3L,"D","系","DEPARTMENT",2L,"学院",1,1,null)));
        request(login("STUDENT"));
        var context = auth.getInfo().getOrganizationContext();
        assertEquals(3L, context.currentOrganizationId());
        assertEquals(2L, context.organizations().get(0).collegeId());
        assertTrue(context.currentRoles().isEmpty());
        assertTrue(permissions.canAccessData(3L, 7L));
        assertFalse(permissions.canAccessData(3L, 9L));
        assertFalse(permissions.canManageOrganization(3L));
    }

    @Test
    void schoolAdminIsScopedAndHasNoFinanceGrant() throws Exception {
        when(mapper.active(7L)).thenReturn(List.of(new Entry(1L,"S","学校","SCHOOL",null,null,1,0,"ADMIN")));
        when(mapper.scope(1L,false,true)).thenReturn(List.of(
                new ScopeOrganization(1L,null,"S","学校","SCHOOL"),
                new ScopeOrganization(3L,2L,"D","系","DEPARTMENT")));
        request(login("ACTIVITY_OWNER"));
        assertTrue(permissions.canManageOrganization(3L));
        assertFalse(permissions.canManageOrganization(999L));
        assertFalse(permissions.hasCurrentRole("FINANCE_MANAGER"));
        assertFalse(permissions.hasCurrentRole("FINANCE_APPROVER"));
        assertFalse(SecurityUtils.hasRole("ADMIN"));
    }

    @Test
    void financeActionsAreSeparate() throws Exception {
        var aspect = new com.xingong.activitymanage.framework.security.RoleCheckAspect();
        var methods = java.util.Arrays.stream(com.xingong.activitymanage.activity.fund.FundController.class.getDeclaredMethods())
                .collect(java.util.stream.Collectors.toMap(java.lang.reflect.Method::getName,
                        m -> m.getAnnotation(com.xingong.activitymanage.common.annotation.RequiresRole.class)));
        var decision = methods.get("decide");
        var payment = methods.get("pay");
        var create = java.util.Arrays.stream(com.xingong.activitymanage.activity.controller.ActivityController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("create")).findFirst().orElseThrow()
                .getAnnotation(com.xingong.activitymanage.common.annotation.RequiresRole.class);
        request(login("ACTIVITY_OWNER"));
        assertThrows(BusinessException.class, () -> aspect.checkRole(decision));
        for (String grant : List.of("FINANCE_MANAGER","FINANCE_APPROVER")) {
            when(mapper.active(7L)).thenReturn(List.of(new Entry(2L,"C","学院","COLLEGE",2L,"学院",1,0,grant)));
            request(login());
            boolean manager = grant.equals("FINANCE_MANAGER");
            aspect.checkRole(manager ? payment : decision);
            assertThrows(BusinessException.class, () -> aspect.checkRole(manager ? decision : payment));
            assertThrows(BusinessException.class, () -> aspect.checkRole(create));
        }
    }

    @Test
    void workspaceIsSessionLocalAndNeverCombinesGrants() throws Exception {
        var finance = new Entry(2L,"C","学院","COLLEGE",2L,"学院",1,0,"FINANCE_MANAGER");
        when(mapper.active(7L)).thenReturn(List.of(college,finance));
        String first = login("ADMIN","ACTIVITY_OWNER");
        String other = login("ADMIN","ACTIVITY_OWNER");
        request(first);
        assertEquals("SYSTEM",auth.getInfo().workspace);
        auth.switchWorkspace("FINANCE");
        request(first);
        assertFalse(SecurityUtils.hasRole("ADMIN"));
        assertFalse(SecurityUtils.hasRole("ACTIVITY_OWNER"));
        assertEquals(List.of("FINANCE_MANAGER"),permissions.current().currentRoles());
        auth.switchWorkspace("COLLEGE");
        assertEquals(Scope.ORGANIZATION_AND_DESCENDANTS,permissions.current().dataScope());
        assertFalse(permissions.hasCurrentRole("FINANCE_MANAGER"));
        request(other);
        assertEquals("SYSTEM",auth.getInfo().workspace);
        when(mapper.active(7L)).thenReturn(List.of(finance));
        request(login());
        assertThrows(BusinessException.class,()->auth.switchWorkspace("COLLEGE"));
        when(mapper.active(7L)).thenReturn(List.of());
        request(login("ACTIVITY_OWNER"));
        assertThrows(BusinessException.class,()->auth.switchWorkspace("FINANCE"));
        request(login("STUDENT"));
        assertTrue(auth.getInfo().workspaces.isEmpty());
        assertThrows(BusinessException.class,()->auth.switchWorkspace("OWNER"));
    }

    @Test
    void scopedRolesNeverBecomeGlobalAndSwitchIsSessionLocal() throws Exception {
        when(mapper.active(7L)).thenReturn(List.of(college, dept, owner));
        when(mapper.scope(2L,false,true)).thenReturn(List.of(
                new ScopeOrganization(2L,1L,"C","学院","COLLEGE"),
                new ScopeOrganization(3L,2L,"D","系","DEPARTMENT")));
        String token = login("ACTIVITY_OWNER");
        String other = login("ACTIVITY_OWNER");
        request(token);
        assertEquals(3, permissions.current().organizations().size());
        assertEquals(2L, permissions.current().primaryOrganizationId());
        assertEquals(2L, permissions.current().currentOrganizationId());
        assertFalse(SecurityUtils.hasRole("ADMIN"));
        assertTrue(permissions.hasCurrentRole("ADMIN"));
        var authorities = SecurityContextHolder.getContext().getAuthentication().getAuthorities();
        assertTrue(authorities.stream().anyMatch(a -> a.getAuthority().equals("ORG:2:ADMIN")));
        assertFalse(authorities.stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
        assertTrue(permissions.canManageOrganization(3L));
        assertFalse(permissions.canAccessData(4L, 7L));
        assertEquals(403, assertThrows(BusinessException.class, () -> auth.switchOrganization(999L)).getCode());
        assertEquals(3L, auth.switchOrganization(3L).getOrganizationContext().currentOrganizationId());
        request(token);
        assertEquals(Scope.CURRENT_ORGANIZATION, permissions.current().dataScope());
        assertFalse(permissions.canAccessData(2L, 7L));
        assertTrue(permissions.canAccessData(3L, 8L));
        auth.switchOrganization(4L);
        assertEquals(Scope.SELF, permissions.current().dataScope());
        assertThrows(BusinessException.class, permissions::manageableOrganizations);
        assertTrue(sessions.values().stream().noneMatch(s -> s.contains("organizationContext") || s.contains("ADMIN")));
        request(other);
        assertEquals(2L, permissions.current().currentOrganizationId());
    }

    @Test
    void revocationAndDisabledMembershipApplyToExistingToken() throws Exception {
        when(mapper.active(7L)).thenReturn(List.of(college, dept));
        String token = login();
        request(token);
        assertEquals(Scope.ORGANIZATION_AND_DESCENDANTS, permissions.current().dataScope());
        when(mapper.active(7L)).thenReturn(List.of(noGrant, dept));
        request(token);
        assertNull(permissions.current().currentOrganizationId());
        assertNull(SecurityUtils.getLoginUser().getCurrentOrganizationId());
        assertFalse(permissions.hasCurrentRole("ADMIN"));
        assertThrows(BusinessException.class, permissions::manageableOrganizations);
        assertThrows(BusinessException.class, () -> auth.switchOrganization(2L));
        auth.switchOrganization(3L);
        when(mapper.active(7L)).thenReturn(List.of());
        request(token);
        assertTrue(permissions.current().organizations().isEmpty());
        assertThrows(BusinessException.class, () -> auth.switchOrganization(3L));
        assertFalse(permissions.canAccessData(3L, 8L));
    }

    @Test
    void absentMembershipDoesNotBlockLegacyLogin() throws Exception {
        request(login("ACTIVITY_OWNER"));
        assertTrue(SecurityUtils.hasRole("ACTIVITY_OWNER"));
        assertEquals(Scope.SELF, permissions.current().dataScope());
        assertTrue(permissions.canAccessData(null, 7L));
        assertFalse(permissions.canAccessData(null, 9L));
    }

    @Test
    void expiredSessionCannotBeRecreatedAndRedisOutageFailsClosed() throws Exception {
        when(mapper.active(7L)).thenReturn(List.of(college, dept));
        String token = login("ACTIVITY_OWNER");
        request(token);
        sessions.clear();
        assertEquals(401, assertThrows(BusinessException.class, () -> auth.switchOrganization(3L)).getCode());
        assertTrue(sessions.isEmpty());
        assertEquals(2L, permissions.current().currentOrganizationId());
        doThrow(new IllegalStateException("unavailable")).when(redis).getObject(anyString(), eq(LoginUser.class));
        request(token);
        assertNull(SecurityUtils.getLoginUser());
        assertThrows(BusinessException.class, permissions::current);
    }
}
