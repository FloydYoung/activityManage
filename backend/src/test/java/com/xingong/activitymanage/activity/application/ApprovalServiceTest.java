package com.xingong.activitymanage.activity.application;

import com.xingong.activitymanage.activity.venue.VenueBookingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.activity.application.ApplicationMapper.Header;
import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.entity.ActivityType;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.ActivityTypeMapper;
import com.xingong.activitymanage.activity.service.*;
import com.xingong.activitymanage.activity.service.impl.ActivityServiceImpl;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.notice.service.NoticeService;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import static com.xingong.activitymanage.activity.application.ApprovalMapper.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApprovalServiceTest {
    private final ApprovalMapper db=mock(ApprovalMapper.class);
    private final ApplicationMapper apps=mock(ApplicationMapper.class);
    private final OrganizationPermissionService permissions=mock(OrganizationPermissionService.class);
    private final ApplicationEventPublisher events=mock(ApplicationEventPublisher.class);
    private final ObjectMapper json=new ObjectMapper();
    private final VenueBookingService bookings=mock(VenueBookingService.class);
    private final com.xingong.activitymanage.system.service.SpecialGrantService grants=mock(com.xingong.activitymanage.system.service.SpecialGrantService.class);
    private final org.springframework.jdbc.core.JdbcTemplate sql=mock(org.springframework.jdbc.core.JdbcTemplate.class);
    private final ActivityService generated=mock(ActivityService.class);
    private final ParallelApproval parallel=spy(new ParallelApproval(sql,apps,db,json,bookings,events,generated));
    private final ApprovalService service=new ApprovalService(db,apps,permissions,json,events,mock(ActivityService.class),bookings,grants,parallel);
    private final Header h=new Header();
    private final Flow flow=new Flow();
    private final Org school=new Org(1L,null,"S","SCHOOL");
    private final Org college=new Org(2L,1L,"C","COLLEGE");
    private final Org dept=new Org(3L,2L,"D","DEPARTMENT");
    private final Org office=new Org(4L,1L,"F","FUNCTIONAL_DEPARTMENT");
    private final Node first=new Node(22L,3L,"D","系审",1,"PENDING");

    private void login(long id,String role) {
        LoginUser u=new LoginUser();
        u.setUserId(id);
        u.setRoles(List.of(role));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(u,null,List.of()));
    }

    @BeforeEach void setup() {
        login(8L,"OTHER");
        doReturn(true).when(parallel).approvedAdmin(5L);
        doReturn(false).when(parallel).prepare(any(),any(),any(),anyBoolean());
        when(db.finishApplication(eq(5L),eq(4),anyString())).thenReturn(1);
        h.id=5L;h.creatorId=7L;h.hostOrganizationId=3L;h.applicationStatus="PENDING_APPROVAL";
        h.revision=4;h.totalBudget=new BigDecimal("100.00");h.title="T";
        flow.id=11L;flow.currentStep=1;flow.applicationVersion=4;
        for(var org:List.of(school,college,dept,office)) when(db.org(org.id())).thenReturn(org);
        when(apps.lock(5L)).thenReturn(5L);
        when(apps.find(5L)).thenReturn(h);
        when(apps.snapshot(5L,4)).thenReturn("{\"form\":{\"venues\":[]}}");
        when(db.lock(5L)).thenReturn(flow);
        when(db.active(5L)).thenReturn(flow);
        when(db.step(11L,1)).thenReturn(first);
        when(permissions.canManageOrganization(3L)).thenReturn(true);
        when(permissions.hasCurrentRole("ADMIN")).thenReturn(true);
        when(permissions.current()).thenReturn(new OrganizationContext(List.of(),3L,3L,List.of("ADMIN"),Set.of(),OrganizationContext.Scope.CURRENT_ORGANIZATION));
        when(db.actors(3L,7L,false)).thenReturn(List.of(new Actor(8L,"A",true,false),new Actor(9L,"B",true,false)));
        when(db.decide(eq(22L),anyString())).thenReturn(1);
        when(db.log(eq(22L),anyLong(),anyString(),anyString())).thenReturn(1);
        when(db.finish(eq(11L),anyString())).thenReturn(1);
        
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private ApprovalRule rule(Org host,Org... nodes) {
        return new ApprovalRule(null,"r",host.type(),host.id(),null,BigDecimal.ZERO,null,1,true,false,false,
                Arrays.stream(nodes).map(o->new ApprovalRule.Step(o.name(),o.type(),null)).toList());
    }

    @Test void explicitPlatformExceptionRequiresFrozenFlagAndIndependentActor(){
        login(8L,"ADMIN");
        when(permissions.hasCurrentRole("ADMIN")).thenReturn(false);
        when(db.actors(3L,7L,true)).thenReturn(List.of(new Actor(8L,"A",false,true)));
        assertNull(service.task(h));
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        flow.allowGlobal=true;
        assertEquals(22L,service.task(h));
        login(7L,"ADMIN");
        assertNull(service.task(h));
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        verify(db,never()).decide(anyLong(),anyString());
    }

    @Test void configuredRoutesRespectParentChainAndOptionalSchool() {
        assertEquals(List.of(dept,college),service.route(dept,rule(dept,dept,college)));
        assertEquals(List.of(dept,college,school),service.route(dept,rule(dept,dept,college,school)));
        assertEquals(List.of(college),service.route(college,rule(college,college)));
        assertEquals(List.of(office,school),service.route(office,rule(office,office,school)));
        assertEquals(List.of(school),service.route(school,rule(school,school)));
        assertThrows(BusinessException.class,()->service.route(office,rule(office,college)));
    }

    @Test void initializationFlagsCommonConflictsOnlyWithinSameScope(){
        assertTrue(ApprovalService.overlap(rule(college,college),rule(college,college)));
        assertFalse(ApprovalService.overlap(rule(college,college),rule(dept,dept)));
        assertThrows(BusinessException.class,service::initialization);
    }

    @Test void matchingPreviewAndConflict() throws Exception {
        var d=new Definition(1L,json.writeValueAsString(rule(dept,dept,college)),"预览",1);
        when(db.candidates(dept.type(),3L,6L,h.totalBudget)).thenReturn(List.of(d),List.of(d,d));
        var route=service.preview(3L,6L,h.totalBudget).toString();
        assertTrue(route.contains("count=0") && route.contains("name=C"));
        assertThrows(BusinessException.class,()->service.preview(3L,6L,h.totalBudget));
        when(permissions.hasCurrentRole("ADMIN")).thenReturn(false);
        assertThrows(BusinessException.class,()->service.save(rule(dept,dept)));
        assertThrows(BusinessException.class,()->service.staff(3L));
    }

    @Test void submitChecksEveryApproverAndSnapshotsSelectedRule() throws Exception {
        var r=rule(dept,dept,college);
        var d=new Definition(12L,json.writeValueAsString(r),"r",1);
        when(db.lockCandidates(dept.type(),dept.id(),6L,h.totalBudget)).thenReturn(List.of(d));
        var form=mock(ApplicationForm.class);
        when(form.activityTypeId()).thenReturn(6L);
        assertThrows(BusinessException.class,()->service.start(h,form));
        verify(db,never()).start(any(),any(),any(),any());
        when(db.actors(2L,7L,false)).thenReturn(List.of(new Actor(10L,"C",true,false)));
        doAnswer(i->{i.<Flow>getArgument(3).id=11L;return null;}).when(db).start(any(),any(),any(),any());
        when(db.submitted(11L,h.creatorId,h.id)).thenReturn(1);
        service.start(h,form);
        verify(db).submitted(11L,h.creatorId,h.id);
        verify(db).start(eq(h),eq(d),eq(r),any());
        verify(db).node(11L,dept,"D",1);
        verify(db).node(11L,college,"C",2);
        h.revision=6;
        service.start(h,form);
        verify(db,times(2)).start(any(),eq(d),eq(r),any());
    }

    @Test void delegateIsLimitedToOneCurrentNodeAndCannotSelfReview() {
        when(permissions.canManageOrganization(3L)).thenReturn(false);
        when(grants.approval(22L,true,"RETURN")).thenReturn(true);
        assertThrows(BusinessException.class,()->service.decide(5L,4,23L,"RETURN","意见"));
        login(7L,"OTHER");
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"RETURN","意见"));
        login(8L,"OTHER");
        service.decide(5L,4,22L,"RETURN","意见");
        verify(db).log(22L,8L,"RETURN","意见");
    }

    @Test void approvalRequiresBothCurrentNodeAndHostRange() {
        when(permissions.canManageOrganization(3L)).thenReturn(false);
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        when(permissions.canManageOrganization(3L)).thenReturn(true);
        when(permissions.current()).thenReturn(new OrganizationContext(List.of(),2L,2L,List.of("ADMIN"),Set.of(),OrganizationContext.Scope.ORGANIZATION_AND_DESCENDANTS));
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        when(db.step(11L,1)).thenReturn(new Node(22L,2L,"C","院审",1,"PENDING"));
        when(db.actors(2L,7L,false)).thenReturn(List.of(new Actor(8L,"A",true,false)));
        assertEquals(22L,service.task(h));
    }

    @Test void ownerAndUnauthorizedUsersCannotReview() {
        login(7L,"ADMIN");
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        login(10L,"ACTIVITY_OWNER");
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        login(8L,"OTHER");
        when(permissions.hasCurrentRole("ADMIN")).thenReturn(false);
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        verify(db,never()).decide(any(),any());
    }

    @Test void wrongVersionNodeAndEmptyOpinionAreRejected() {
        assertThrows(BusinessException.class,()->service.decide(5L,3,22L,"APPROVE","ok"));
        assertThrows(BusinessException.class,()->service.decide(5L,4,23L,"APPROVE","ok"));
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"REJECT"," "));
        flow.applicationVersion=2;
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"RETURN","ok"));
        verify(db,never()).log(any(),any(),any(),any());
    }

    @Test void activatesFrozenNextNodeWithoutConsultingEditedRules() {
        when(db.step(11L,2)).thenReturn(new Node(23L,2L,"C","college",2,"WAITING"));
        when(db.actors(2L,7L,false)).thenReturn(List.of(new Actor(10L,"C",true,false)));
        when(db.activate(23L)).thenReturn(1);
        when(db.next(11L,1)).thenReturn(1);
        service.decide(5L,4,22L,"APPROVE","ok");
        verify(db).activate(23L);
        verify(db).next(11L,1);
        verify(db,never()).lockCandidates(any(),any(),any(),any());
        verify(db,never()).finish(any(),any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"REJECT,REJECTED","RETURN,RETURNED","APPROVE,APPROVED"})
    void terminalActionsPreserveOpinionAndCloseFlow(String action,String state) {
        service.decide(5L,4,22L,action,"reason");
        verify(db).log(22L,8L,action,"reason");
        verify(db).finish(11L,state);
        verify(db).finishApplication(5L,4,state);
        when(db.lock(5L)).thenReturn(null);
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,action,"again"));
    }

    @Test void concurrentDecisionsHaveOneConditionalWinner() throws Exception {
        var barrier=new CyclicBarrier(2);
        var won=new AtomicBoolean();
        when(db.decide(22L,"APPROVED")).thenAnswer(i->{
            barrier.await(5,TimeUnit.SECONDS);
            return won.compareAndSet(false,true)?1:0;
        });
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> results=new ArrayList<>();
            for(long actor:List.of(8L,9L)) results.add(pool.submit(()->{
                login(actor,"OTHER");
                try { service.decide(5L,4,22L,"APPROVE","ok");return 1; }
                catch(BusinessException e) { return 0; }
                finally { clear(); }
            }));
            assertEquals(1,results.get(0).get()+results.get(1).get());
            verify(db,times(1)).log(any(),any(),any(),any());
        } finally { pool.shutdownNow(); }
    }

    @Test void withdrawalPolicyIsFrozenAndRecorded() {
        doReturn(false).when(parallel).approvedAdmin(5L);
        flow.currentStep=2;
        assertFalse(service.withdrawable(h));
        assertThrows(BusinessException.class,()->service.withdraw(h));
        flow.allowWithdraw=true;
        when(db.step(11L,2)).thenReturn(first);
        service.withdraw(h);
        verify(db).log(eq(22L),eq(8L),eq("WITHDRAW"),any());
        verify(db).finish(11L,"WITHDRAWN");
    }

    @Test void noticeFailureDoesNotInterruptOtherRecipients() {
        var notices=mock(NoticeService.class);
        when(notices.sendNow(eq(8L),any(),any(),any(),any(),any())).thenThrow(new RuntimeException("test"));
        new ApprovalNotification(notices).deliver(new ApprovalNotification.Message(5L,List.of(8L,9L),"T","title","body"));
        verify(notices).sendNow(9L,"T","title","body","ACTIVITY_APPLICATION",5L);
    }

    @Test void financeAloneCannotCompleteApplication(){
        doReturn(false).when(parallel).approvedAdmin(5L);
        parallel.finish(5L,"APPROVED",true);
        verify(db,never()).finishApplication(any(),anyInt(),any());
        verifyNoInteractions(bookings);
    }

    @Test void approvedDraftRequiresOwnerPublicationWithoutAudit(){
        var mapper=mock(ActivityMapper.class);
        var types=mock(ActivityTypeMapper.class);
        var owners=mock(ActivityOrganizationService.class);
        var registrations=mock(RegistrationService.class);
        var activities=new ActivityServiceImpl(mapper,types,null,null,null,null,null,registrations,null,null,
                mock(NoticeService.class),null,owners,bookings);
        Activity a=new Activity();
        a.setId(99L); a.setStatus(ActivityStatus.DRAFT); a.setCreatorId(7L);
        a.setLocation("L"); a.setDescription("D"); a.setActivityName("A"); a.setTypeId(1L);
        a.setStartTime(LocalDateTime.now().plusDays(1)); a.setEndTime(a.getStartTime().plusHours(1));
        a.setSignupStartTime(LocalDateTime.now().minusDays(1)); a.setSignupEndTime(a.getStartTime());
        a.setMaxParticipants(10); a.setForceParticipation(true);
        ActivityType type=new ActivityType(); type.setStatus(1);
        when(types.selectById(1L)).thenReturn(type);
        when(mapper.selectByIdForUpdate(99L)).thenReturn(a);
        when(mapper.approvedSource(99L)).thenReturn(true);
        assertThrows(BusinessException.class,()->activities.submit(99L));
        assertThrows(BusinessException.class,()->activities.publish(99L));
        verifyNoInteractions(registrations);
        when(owners.isAuthorizedOwner(a)).thenReturn(true);
        when(mapper.updateStatus(99L,ActivityStatus.PUBLISHED)).thenReturn(1);
        activities.publish(99L);
        verify(registrations).enrollOnPublication(a);
        verify(mapper,never()).insertAudit(any());
        a.setStatus(ActivityStatus.PUBLISHED);
        assertThrows(BusinessException.class,()->activities.publish(99L));
        verifyNoMoreInteractions(registrations);
    }

    @Test void noFundingGeneratesOnceAndDoesNotPublish(){
        when(apps.snapshot(5L,4)).thenReturn("{\"form\":{\"hostOrganizationId\":3}}");
        when(sql.queryForObject(startsWith("SELECT admin_revision"),eq(Integer.class),eq(5L))).thenReturn(4);
        when(generated.createApproved(any(),eq(5L),eq(4))).thenReturn(99L);
        when(db.linkActivity(5L,99L)).thenReturn(1);
        parallel.finish(5L,"APPROVED",false);
        h.applicationStatus="APPROVED";
        assertThrows(BusinessException.class,()->parallel.finish(5L,"APPROVED",false));
        verify(generated).createApproved(argThat(dto->dto.getOwnerId().equals(h.creatorId)),eq(5L),eq(4));
        verify(generated,never()).publish(any());
        verify(db).linkActivity(5L,99L);
    }

    @Test void adminWaitsForApprovedFund(){
        when(generated.createApproved(any(),eq(5L),eq(4))).thenReturn(99L);
        when(db.linkActivity(5L,99L)).thenReturn(1);
        doReturn(1).when(parallel).bind(5L,99L);
        when(apps.snapshot(5L,4)).thenReturn("{\"form\":{\"needsFunding\":true,\"hostOrganizationId\":3}}");
        when(sql.queryForObject(startsWith("SELECT admin_revision"),eq(Integer.class),eq(5L))).thenReturn(4);
        when(sql.queryForObject(contains("activity_fund_application"),eq(Integer.class),eq(5L))).thenReturn(0,1);
        parallel.finish(5L,"APPROVED",false);
        verifyNoInteractions(bookings);
        verify(db,never()).finishApplication(any(),anyInt(),any());
        verifyNoInteractions(generated);
        parallel.finish(5L,"APPROVED",true);
        verify(generated).createApproved(any(),eq(5L),eq(4));
        verify(db).finishApplication(5L,4,"APPROVED");
        verify(bookings).confirm(eq(h),any());
    }

    @Test void venueConflictPreventsFinalApproval() {
        doThrow(new BusinessException("场地冲突")).when(bookings).confirm(eq(h),any());
        assertThrows(BusinessException.class,()->service.decide(5L,4,22L,"APPROVE","ok"));
        verify(db,never()).finishApplication(any(),anyInt(),any());
        verifyNoInteractions(events);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void conversionUsesOriginalDraftCreationAndCannotRepeat(boolean forced) {
        login(7L,"ACTIVITY_OWNER");
        h.applicationStatus="APPROVED";
        var mapper=mock(ActivityMapper.class);
        var types=mock(ActivityTypeMapper.class);
        var type=new ActivityType();type.setStatus(1);
        when(types.selectById(1L)).thenReturn(type);
        var orgs=mock(ActivityOrganizationService.class);
        when(orgs.plan(3L,List.of(2L),7L,true)).thenReturn(new ActivityOrganizationService.Plan(3L,List.of(2L),7L));
        var activities=new ActivityServiceImpl(mapper,types,null,null,null,null,null,null,null,null,null,null,orgs,bookings);
        doAnswer(i->{
            Activity activity=i.getArgument(0);
            assertEquals(forced,activity.isForceParticipation());
            assertEquals(ActivityStatus.DRAFT,activity.getStatus());
            assertEquals(7L,activity.getCreatorId());
            assertEquals("Campus · Hall",activity.getLocation());
            activity.setId(99L);return 1;
        }).when(mapper).insert(any());
        var convert=new ApprovalService(db,apps,permissions,json,events,activities,bookings,mock(com.xingong.activitymanage.system.service.SpecialGrantService.class),parallel);
        var f=mock(ApplicationForm.class);
        when(f.activityTypeId()).thenReturn(1L);
        when(f.forceParticipation()).thenReturn(forced);
        when(f.venues()).thenReturn(List.of(new com.xingong.activitymanage.activity.venue.VenueModels.Need(1L,2L,10,10,"")));
        when(bookings.prepare(h,f)).thenReturn("Campus · Hall");
        when(f.hostOrganizationId()).thenReturn(3L);
        when(f.undertakingOrganizationIds()).thenReturn(List.of(2L));
        when(f.startTime()).thenReturn(LocalDateTime.now().plusDays(2));
        when(f.endTime()).thenReturn(LocalDateTime.now().plusDays(3));
        when(db.linkActivity(5L,99L)).thenReturn(1);
        assertEquals(99L,convert.convert(h,f));
        h.activityId=99L;
        assertThrows(BusinessException.class,()->convert.convert(h,f));
        verify(mapper,times(1)).insert(any());
        verify(orgs).save(eq(99L),any());
        verify(bookings).link(5L,99L,1);
    }
}
