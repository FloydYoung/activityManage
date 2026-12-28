package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.dto.ActivityOwnerChangeDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper.Link;
import com.xingong.activitymanage.activity.mapper.ActivityOrganizationMapper.Option;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.entity.SysUser;
import com.xingong.activitymanage.system.mapper.SysRoleMapper;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.service.OrganizationPermissionService.DataRange;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActivityOrganizationTest {
    private static final String OWNER = "ACTIVITY_OWNER";
    private final ActivityOrganizationMapper mapper = mock(ActivityOrganizationMapper.class);
    private final OrganizationPermissionService permissions = mock(OrganizationPermissionService.class);
    private final ActivityOrganizationService service = new ActivityOrganizationService(mapper, permissions);
    private final Activity activity = new Activity();
    private final ActivityVO row = new ActivityVO();
    private final Option college = new Option(1L, "A", "A", "COLLEGE");
    private final Option department = new Option(2L, "B", "B", "DEPARTMENT");
    private final Option school = new Option(3L, "C", "C", "SCHOOL");

    @BeforeEach
    void init() {
        activity.setId(8L);
        activity.setCreatorId(7L);
        activity.setStatus(ActivityStatus.DRAFT);
        row.setId(8L);
        row.setCreatorId(7L);
        row.setStatus(ActivityStatus.PUBLISHED);
        when(mapper.links(List.of(8L))).thenReturn(List.of(
                new Link(8L, 1L, "A", "HOST"), new Link(8L, 2L, "B", "UNDERTAKING")));
        login("ADMIN", Scope.GLOBAL, null, Set.of());
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    private void login(String role, Scope scope, Long current, Set<Long> ids, String... scoped) {
        LoginUser user = new LoginUser();
        user.setUserId(7L);
        user.setRoles(List.of(role));
        var context = new OrganizationContext(List.of(), current, current, List.of(scoped), Set.of(), scope);
        user.setOrganizationContext(context);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        when(permissions.current()).thenReturn(context);
        when(permissions.dataRange()).thenReturn(new DataRange(scope, 7L, current, ids));
        when(permissions.hasCurrentRole(OWNER)).thenReturn(context.currentRoles().contains(OWNER));
    }

    @Test void dashboardUsesOwnerOrganizationForRankingAndTotals() throws Exception {
        Configuration config=new Configuration();
        String resource="mapper/activity/DashboardMapper.xml";
        try(var in=getClass().getClassLoader().getResourceAsStream(resource)){
            new XMLMapperBuilder(in,config,resource,config.getSqlFragments()).parse();
        }
        var mapper=com.xingong.activitymanage.activity.mapper.DashboardMapper.class;
        for(String name:List.of("countActivities","selectStudentRanking","selectInterestTagAnalysis")){
            var query=config.getMappedStatement(mapper.getName()+"."+name).getBoundSql(Map.of(
                    "owner",new com.xingong.activitymanage.activity.mapper.DashboardMapper.OwnerScope(7L,3L)));
            assertTrue(query.getSql().contains("link.organization_id=?"));
            assertFalse(query.getSql().contains("${"));
        }
    }

    @Test void workspaceLimitsOwnerAndAdministrativeReads(){
        for(var scope:List.of(Scope.CURRENT_ORGANIZATION,Scope.ORGANIZATION_AND_DESCENDANTS)){
            login("OTHER",scope,3L,Set.of(3L,2L),"ADMIN");
            when(permissions.hasCurrentRole("ADMIN")).thenReturn(true);
            assertThrows(BusinessException.class,()->service.read(row));
            assertFalse(service.isOrganizationAdmin(activity));
            login("OTHER",scope,1L,Set.of(1L),"ADMIN");
            assertTrue(service.isOrganizationAdmin(activity));
        }
        login(OWNER,Scope.SELF,3L,Set.of(),OWNER);
        assertThrows(BusinessException.class,()->service.read(row));
        ActivityQuery query=new ActivityQuery();
        service.applyScope(query);
        assertEquals(3L,query.getOwnerOrganization());
        login(OWNER,Scope.SELF,2L,Set.of(),OWNER);
        assertTrue(service.isAuthorizedOwner(activity));
    }

    @Test
    void schoolHostWithJointUndertakingAndOwnerFromSecondOrganization() {
        var ids = Set.of(1L, 2L, 3L);
        when(mapper.lockEnabled(ids)).thenReturn(List.of(college, department, school));
        when(mapper.lockOwnerGrants(9L, ids)).thenReturn(List.of(2L));
        var plan = service.plan(3L, List.of(1L, 2L), 9L, true);
        service.save(8L, plan);
        assertEquals(9L, plan.owner());
        verify(mapper).insert(8L, 3L, List.of(1L, 2L));
    }

    @Test
    void missingHostDuplicateOrOverlappingOrganizationsRejected() {
        assertThrows(BusinessException.class, () -> service.plan(null, null, 7L, true));
        assertThrows(BusinessException.class, () -> service.plan(1L, List.of(1L), 7L, true));
        assertThrows(BusinessException.class, () -> service.plan(1L, List.of(2L, 2L), 7L, true));
        verify(mapper, never()).lockEnabled(any());
    }

    @Test
    void missingOrDisabledOrganizationsAndSchoolUndertakingRejected() {
        assertThrows(BusinessException.class, () -> service.plan(99L, null, 7L, true));
        when(mapper.lockEnabled(Set.of(1L, 2L))).thenReturn(List.of(college));
        assertThrows(BusinessException.class, () -> service.plan(1L, List.of(2L), 7L, true));
        when(mapper.lockEnabled(Set.of(1L, 3L))).thenReturn(List.of(college, school));
        assertThrows(BusinessException.class, () -> service.plan(1L, List.of(3L), 7L, true));
        verify(mapper, never()).lockOwnerGrants(any(), any());
    }

    @Test
    void globalOwnerWithoutLocalGrantCannotCreateOrManageAssignedActivity() {
        login(OWNER, Scope.SELF, 1L, Set.of());
        assertThrows(BusinessException.class, () -> service.plan(1L, null, 7L, true));
        assertThrows(BusinessException.class, () -> service.requireWrite(activity));
        assertFalse(service.isAuthorizedOwner(activity));
        verify(mapper, never()).lockEnabled(any());
    }

    @Test
    void ownerCanManageOnlyAssignedActivityInCurrentAuthorizedOrganization() {
        login(OWNER, Scope.SELF, 2L, Set.of(), OWNER);
        service.requireWrite(activity);
        assertTrue(service.isAuthorizedOwner(activity));
        var query = new ActivityQuery();
        query.setCreatorId(99L);
        service.applyScope(query);
        assertEquals(7L, query.getCreatorId());
        activity.setCreatorId(9L);
        assertThrows(BusinessException.class, () -> service.requireWrite(activity));
        activity.setCreatorId(7L);
        login(OWNER, Scope.SELF, 3L, Set.of(), OWNER);
        assertThrows(BusinessException.class, () -> service.requireWrite(activity));
    }

    @Test
    void undertakingAloneDoesNotGrantAdministrativeAccess() {
        login("OTHER", Scope.CURRENT_ORGANIZATION, 2L, Set.of(2L), "ADMIN");
        var query = new ActivityQuery();
        query.restrictOrganizations(Set.of(1L));
        service.applyScope(query);
        assertEquals(Set.of(2L), query.getVisibleOrganizationIds());
        assertThrows(BusinessException.class, () -> service.read(row));
        assertThrows(BusinessException.class, () -> service.requireWrite(activity));
        assertThrows(BusinessException.class, () -> service.plan(1L, null, 7L, true));
    }

    @Test
    void descendantHostAllowedButAnotherBranchIsDenied() {
        login("OTHER", Scope.ORGANIZATION_AND_DESCENDANTS, 3L, Set.of(3L, 1L), "ADMIN");
        service.requireWrite(activity);
        var query = new ActivityQuery();
        service.applyScope(query);
        assertEquals(Set.of(3L, 1L), query.getVisibleOrganizationIds());
        login("OTHER", Scope.CURRENT_ORGANIZATION, 3L, Set.of(3L), "ADMIN");
        assertThrows(BusinessException.class, () -> service.read(row));
    }

    @Test
    void adminRetainsHistoricalAccessWithoutInventingHost() {
        when(mapper.links(List.of(8L))).thenReturn(List.of());
        service.requireWrite(activity);
        service.read(row);
        assertTrue(row.getManagementAllowed());
        assertNull(row.getHostOrganizationId());
        var query = new ActivityQuery();
        service.applyScope(query);
        assertNull(query.getVisibleOrganizationIds());
        assertNull(query.getCreatorId());
        assertThrows(BusinessException.class, () -> service.validateTransfer(8L, 9L));
    }

    @Test
    void studentPageShowsOrganizationsWithoutManagementInfo() {
        login("STUDENT", Scope.SELF, null, Set.of());
        service.fillPage(List.of(row));
        assertEquals("A", row.getHostOrganizationName());
        assertEquals(List.of(new ActivityVO.Undertaking(2L, "B")), row.getUndertakingOrganizations());
        assertNull(row.getManagementAllowed());
        row.setStatus(ActivityStatus.DRAFT);
        assertThrows(BusinessException.class, () -> service.read(row));
    }

    @Test
    void draftReplacementOnlyTouchesLinksAndPreservesOwner() {
        when(mapper.lockEnabled(Set.of(2L))).thenReturn(List.of(department));
        when(mapper.lockOwnerGrants(7L, Set.of(2L))).thenReturn(List.of(2L));
        service.replace(activity, 2L, List.of());
        assertEquals(7L, activity.getCreatorId());
        verify(mapper).remove(8L);
        verify(mapper).insert(8L, 2L, List.of());
        activity.setStatus(ActivityStatus.PUBLISHED);
        assertThrows(BusinessException.class, () -> service.replace(activity, 1L, List.of()));
        verify(mapper, times(1)).remove(8L);
    }

    @Test
    void rejectOwnerOutsideProposedOrganizationsBeforeRemovingLinks() {
        when(mapper.lockEnabled(Set.of(1L))).thenReturn(List.of(college));
        assertThrows(BusinessException.class, () -> service.replace(activity, 1L, List.of()));
        verify(mapper, never()).remove(any());
        assertThrows(BusinessException.class, () -> service.validateTransfer(8L, 9L));
    }

    @Test
    void transferUpdatesOwnerWithoutReassigningHost() {
        ActivityMapper activities = mock(ActivityMapper.class);
        SysUserMapper users = mock(SysUserMapper.class);
        SysRoleMapper roles = mock(SysRoleMapper.class);
        var ownerService = new ActivityOwnerServiceImpl(activities, users, roles, mock(NoticeService.class), service);
        SysUser user = new SysUser();
        user.setId(9L);
        user.setStatus(1);
        SysRole role = new SysRole();
        role.setRoleCode(OWNER);
        when(activities.selectByIdForUpdate(8L)).thenReturn(activity);
        when(users.selectById(9L)).thenReturn(user);
        when(roles.selectRolesByUserId(9L)).thenReturn(List.of(role));
        when(mapper.lockOwnerGrants(9L, List.of(1L, 2L))).thenReturn(List.of(2L));
        ActivityOwnerChangeDTO dto = new ActivityOwnerChangeDTO();
        dto.setOwnerId(9L);
        dto.setReason("handover");
        ownerService.changeOwner(8L, dto);
        verify(activities).updateCreatorId(8L, 9L);
        verify(mapper, never()).remove(any());
        verify(mapper, never()).insert(any(), any(), any());
    }

    @Test
    void listAndCountUseSameNonMultiplyingFilters() throws Exception {
        Configuration config = new Configuration();
        for (String file : List.of("mapper/activity/RegistrationMapper.xml", "mapper/activity/ActivityMapper.xml"))
        try (var in = getClass().getClassLoader().getResourceAsStream(file)) {
            new XMLMapperBuilder(in, config, file, config.getSqlFragments()).parse();
        }
        ActivityQuery query = new ActivityQuery();
        query.restrictOrganizations(Set.of(1L, 2L));
        query.setHostOrganizationId(1L);
        query.setUndertakingOrganizationId(2L);
        query.setOrganizationName("A");
        String ns = ActivityMapper.class.getName() + ".";
        String list = config.getMappedStatement(ns + "selectActivityList").getBoundSql(query).getSql();
        String count = config.getMappedStatement(ns + "countActivity").getBoundSql(query).getSql();
        String where = count.substring(count.indexOf("WHERE"));
        assertTrue(list.contains(where.strip()));
        assertEquals(4, where.split("EXISTS").length - 1);
        assertFalse(list.contains("JOIN activity_organization"));
    }
}
