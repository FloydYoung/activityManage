package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.system.file.FileAccessService;
import com.xingong.activitymanage.system.file.FileAccessException;
import com.xingong.activitymanage.system.mapper.SysFileMapper;
import com.xingong.activitymanage.system.entity.SysFile;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.nio.file.Files;
import java.nio.file.Path;
import com.xingong.activitymanage.activity.entity.ActivityType;
import com.xingong.activitymanage.activity.mapper.*;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.config.JacksonConfig;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.xingong.activitymanage.activity.application.ApplicationMapper.*;

class ApplicationServiceTest {
    private final ApplicationMapper db=mock(ApplicationMapper.class);
    private final OrganizationPermissionService permissions=mock(OrganizationPermissionService.class);
    private final ActivityOrganizationMapper grants=mock(ActivityOrganizationMapper.class);
    private final ActivityTypeMapper types=mock(ActivityTypeMapper.class);
    private final ApplicationFiles storage=mock(ApplicationFiles.class);
    private final Header h=new Header();
    private ApplicationService service;
    private final com.xingong.activitymanage.activity.fund.FundService funds=mock(com.xingong.activitymanage.activity.fund.FundService.class);
    private final ApprovalService approvals=mock(ApprovalService.class);
    private ApplicationForm form;
    private ObjectMapper json;
    private final String input="""
        {"title":"AI draft","hostOrganizationId":1,"activityTypeId":3,"undertakingOrganizationIds":[2],
        "participants":10,"location":"hall","theme":"a","purpose":"b","background":"c","significance":"d",
        "format":"e","content":"f","implementationPlan":"g","expectedOutcomes":"h","emergencyPlan":"i",
        "preparationStart":"2027-01-01 00:00:00","preparationEnd":"2027-01-02 00:00:00",
        "startTime":"2027-01-03 00:00:00","endTime":"2027-01-04 00:00:00","completionTime":"2027-01-05 00:00:00",
        "schedules":[{"name":"run","execution":true,"start":"2027-01-03 00:00:00","end":"2027-01-04 00:00:00","work":"run"}],
        "tasks":[{"team":"A","name":"T","duties":"D","deadline":"2027-01-02 00:00:00","ownerId":9}],
        "budgets":[{"item":"A","quantity":"1.50","unit":"kg","unitPrice":"2.01","purpose":"test","amount":999},
        {"item":"B","quantity":"2","unit":"kg","unitPrice":"0.10","purpose":"test"}],
        "applicationStatus":"PENDING_APPROVAL","totalBudget":9999}
        """;

    @BeforeEach
    void setup() throws Exception {
        var builder=new Jackson2ObjectMapperBuilder();
        new JacksonConfig().jacksonLocalDateTimeCustomizer().customize(builder);
        json=builder.build();
        form=json.readValue(input,ApplicationForm.class);
        var principal=new LoginUser();
        principal.setUserId(7L);
        principal.setRoles(List.of("ACTIVITY_OWNER"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,null,List.of()));
        when(permissions.current()).thenReturn(new OrganizationContext(List.of(),1L,1L,List.of("ACTIVITY_OWNER"),Set.of(),Scope.SELF));
        principal.setOrganizationContext(permissions.current());
        when(permissions.hasCurrentRole("ACTIVITY_OWNER")).thenReturn(true);
        when(permissions.dataRange()).thenReturn(new OrganizationPermissionService.DataRange(Scope.SELF,7L,1L,Set.of()));
        when(grants.lockEnabled(Set.of(1L,2L))).thenReturn(List.of(
                new ActivityOrganizationMapper.Option(1L,"A","a","COLLEGE"),
                new ActivityOrganizationMapper.Option(2L,"B","b","DEPARTMENT")));
        when(grants.lockOwnerGrants(7L,Set.of(1L,2L))).thenReturn(List.of(1L));
        when(grants.lockOwnerGrants(7L,Set.of(1L))).thenReturn(List.of(1L));
        when(grants.lockOwnerGrants(9L,Set.of(1L,2L))).thenReturn(List.of(2L));
        var type=new ActivityType();
        type.setStatus(1);
        when(types.selectById(3L)).thenReturn(type);
        h.id=4L; h.creatorId=7L; h.hostOrganizationId=1L; h.revision=1; h.applicationStatus="DRAFT";
        h.totalBudget=new BigDecimal("3.22");
        when(db.lock(4L)).thenReturn(4L);
        when(db.find(4L)).thenReturn(h);
        when(db.person(9L)).thenReturn("person");
        when(db.organization(2L)).thenReturn("B");
        when(db.files(4L)).thenReturn(List.of(new Attachment(8L,"a.pdf","策划书")));
        when(db.snapshot(4L,1)).thenReturn(json.writeValueAsString(new ApplicationService.Snapshot(form,List.of(),List.of(),Map.of(),"A")));
        when(approvals.withdrawable(h)).thenReturn(true);
        service=new ApplicationService(db,permissions,new ActivityOrganizationService(grants,permissions),grants,types,storage,json,approvals,funds,mock(ParallelApproval.class));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void aiPrefillCreatesOnlyDraftAndIgnoresClientTotals() {
        doAnswer(call->{((Header)call.getArgument(0)).id=4L;return null;}).when(db).create(any(),any());
        assertEquals(4L,service.save(null,0,form));
        var saved=ArgumentCaptor.forClass(Header.class);
        verify(db).create(saved.capture(),eq(form));
        assertEquals("DRAFT",saved.getValue().applicationStatus);
        assertEquals(new BigDecimal("3.22"),saved.getValue().totalBudget);
        verify(db,never()).advance(any(),any());
    }

    @Test void revokedHostGrantBlocksCreate() {
        when(grants.lockOwnerGrants(7L,Set.of(1L))).thenReturn(List.of());
        assertThrows(BusinessException.class,()->service.save(null,0,form));
    }

    @Test void disabledOrMissingOrganization() {
        when(grants.lockEnabled(any())).thenReturn(List.of());
        assertThrows(BusinessException.class,()->service.save(null,0,form));
    }

    @Test void studentWithoutAuthorizedOwnerIdentityCannotLeadTask() {
        when(grants.lockOwnerGrants(9L,Set.of(1L,2L))).thenReturn(List.of());
        assertThrows(BusinessException.class,()->service.save(null,0,form));
    }

    @Test void editsCreateNewVersionsAndRejectStaleUpdate() throws Exception {
        assertEquals(false,form.forceParticipation());
        var draft=json.valueToTree(form);
        ((com.fasterxml.jackson.databind.node.ObjectNode)draft).put("forceParticipation",true);
        form=json.treeToValue(draft,ApplicationForm.class);
        assertEquals(true,form.forceParticipation());
        form.participationScopes().add(new ApplicationForm.Target("COLLEGE",1L,null,"fake"));
        when(db.targets(1L,false)).thenReturn(List.of(new ApplicationForm.Target("COLLEGE",1L,null,"A")));
        assertEquals(false,json.readValue("{\"forceParticipation\":true}",
                com.xingong.activitymanage.activity.dto.ActivityCreateDTO.class).isForceParticipation());
        service.save(4L,1,form);
        var snapshot=ArgumentCaptor.forClass(String.class);
        verify(db).log(eq(h),eq(7L),eq("EDIT"),snapshot.capture());
        assertEquals("A",form.participationScopes().get(0).name());
        verify(db).saveScopes(4L,form.participationScopes());
        assertEquals(form,json.readValue(snapshot.getValue(),ApplicationService.Snapshot.class).form());
        assertThrows(BusinessException.class,()->service.save(4L,1,form));
    }

    @Test void minuteInputAndSnapshotKeepAuditPrecision() throws Exception {
        var plan=json.readValue(input.replace("2027-01-03 00:00:00","2027-01-03 00:00:37"),ApplicationForm.class);
        assertEquals(0,plan.startTime().getSecond());
        assertEquals("2027-01-03 00:00",json.valueToTree(plan).get("startTime").asText());
        assertEquals("2027-01-03 00:00:37",json.valueToTree(Map.of("createTime",
                plan.startTime().plusSeconds(37))).get("createTime").asText());
    }

    @Test void noFundingOnlyStartsAdministrativeRoute() throws Exception {
        var node=(com.fasterxml.jackson.databind.node.ObjectNode)json.valueToTree(form);
        node.putArray("budgets");
        node.put("needsFunding",false);
        var free=json.treeToValue(node,ApplicationForm.class);
        h.totalBudget=BigDecimal.ZERO;
        when(db.snapshot(4L,1)).thenReturn(json.writeValueAsString(new ApplicationService.Snapshot(free,List.of(),List.of(),Map.of(),"A")));
        service.submit(4L,1);
        verify(approvals).start(h,free);
        verifyNoInteractions(funds);
    }

    @Test void submitLocksOriginalAndLeavesActivityUnlinked() {
        service.submit(4L,1);
        verify(funds).initial(eq(h),eq(form),anyList(),eq(false));
        verify(db).advance(4L,"PENDING_APPROVAL");
        assertThrows(BusinessException.class,()->service.save(4L,2,form));
        verify(db,never()).edit(any(),any());
    }

    @Test void incompleteSubmissionRejected() throws Exception {
        when(db.files(4L)).thenReturn(List.of());
        assertThrows(BusinessException.class,()->service.submit(4L,1));
        for(String replaced:List.of(input.replace("\"purpose\":\"b\"","\"purpose\":\"\""),
                input.replace("2027-01-03 00:00:00\",\"end\"","2027-01-02 00:00:00\",\"end\""))) {
            var bad=json.readValue(replaced,ApplicationForm.class);
            assertThrows(BusinessException.class,()->bad.validate(true));
        }
    }

    @Test void invalidBudgetRejected() {
        for(String value:List.of("-1","0","0.001","999999999"))
            assertThrows(BusinessException.class,()->new ApplicationForm.Budget("a",new BigDecimal(value),"b",BigDecimal.ONE,"c","").getAmount());
        assertThrows(BusinessException.class,()->new ApplicationForm.Budget("a",BigDecimal.ONE,"b",new BigDecimal("-1"),"c","").getAmount());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"REJECTED","RETURNED"})
    void resubmissionPreservesSubmittedVersionAndCreatesNewFlow(String previous) throws Exception {
        h.applicationStatus=previous;
        when(db.organization(1L)).thenReturn("College");
        service.save(4L,1,form);
        assertEquals(2,h.revision);
        var edit=ArgumentCaptor.forClass(String.class);
        verify(db).log(eq(h),eq(7L),eq("EDIT"),edit.capture());
        when(db.snapshot(4L,2)).thenReturn(edit.getValue());
        service.submit(4L,2);
        assertEquals(3,h.revision);
        verify(approvals).start(h,form);
        var submitted=ArgumentCaptor.forClass(String.class);
        verify(db).log(eq(h),eq(7L),eq("SUBMIT"),submitted.capture());
        var data=json.readValue(submitted.getValue(),ApplicationService.Snapshot.class);
        assertEquals(form,data.form());
        assertEquals("College",data.hostName());
        assertEquals(List.of("B"),data.undertakingNames());
        assertEquals("person",data.people().get(9L));
        assertEquals(8L,data.attachments().get(0).fileId());
        assertThrows(BusinessException.class,()->service.submit(4L,2));
        verify(approvals,times(1)).start(any(),any());
    }

    @Test void withdrawalRestoresEditableVersion() {
        h.applicationStatus="PENDING_APPROVAL";
        service.withdraw(4L,1);
        verify(db).advance(4L,"WITHDRAWN");
        service.save(4L,2,form);
        verify(db).advance(4L,"DRAFT");
    }

    @Test void anotherOwnerCannotWithdrawOrReadFile() {
        h.creatorId=99L; h.applicationStatus="PENDING_APPROVAL";
        assertThrows(BusinessException.class,()->service.withdraw(4L,1));
        assertThrows(BusinessException.class,()->service.download(4L,8L));
        verifyNoInteractions(storage);
    }

    @Test void organizationManagerLimitedToAuthorizedHosts() {
        when(permissions.dataRange()).thenReturn(new OrganizationPermissionService.DataRange(Scope.CURRENT_ORGANIZATION,7L,2L,Set.of(2L)));
        service.list("",false,1);
        verify(db).list(null,Set.of(2L),"",0);
        assertThrows(BusinessException.class,()->service.detail(4L));
        h.hostOrganizationId=2L; h.creatorId=99L;
        service.detail(4L);
        assertThrows(BusinessException.class,()->service.save(4L,1,form));
        h.applicationStatus="PENDING_APPROVAL";
        when(permissions.canManageOrganization(2L)).thenReturn(true);
        service.withdraw(4L,1);
    }

    @Test void privateStorageChecksTypeAndPathAndCleansRollback(@org.junit.jupiter.api.io.TempDir Path root) {
        SysFileMapper files=mock(SysFileMapper.class);
        var access=new FileAccessService(files,null,null,"test",60,"unused","unused");
        var privateFiles=new ApplicationFiles(root.toString(),files,access);
        var fake=new MockMultipartFile("file","a.pdf","application/pdf",new byte[]{1,2});
        assertThrows(BusinessException.class,()->privateFiles.save("策划书",fake));
        var pdf=new MockMultipartFile("file","plan.pdf","application/pdf","%PDF-1.4\n%%EOF".getBytes());
        var row=ArgumentCaptor.forClass(SysFile.class);
        doAnswer(call->{call.<SysFile>getArgument(0).setId(8L);return 1;}).when(files).insert(row.capture());
        TransactionSynchronizationManager.initSynchronization();
        Path path;
        try {
            assertEquals(8L,privateFiles.save("策划书",pdf));
            assertNull(row.getValue().getUrl());
            when(files.selectById(8L)).thenReturn(row.getValue());
            path=privateFiles.load(8L).path();
            assertTrue(Files.isRegularFile(path));
            assertThrows(FileAccessException.class,()->access.loadAuthorized(8L,null,null));
            row.getValue().setStoragePath(root.resolve("outside").toString());
            assertThrows(FileAccessException.class,()->privateFiles.load(8L));
        } finally {
            TransactionSynchronizationManager.getSynchronizations().forEach(s->s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            TransactionSynchronizationManager.clearSynchronization();
        }
        assertFalse(Files.exists(path));
    }

    @Test void onlyAttachedFilesAreAccessible() {
        assertThrows(BusinessException.class,()->service.download(4L,9L));
        service.download(4L,8L);
        verify(storage).load(8L);
        verify(storage,never()).load(9L);
    }
}
