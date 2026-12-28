package com.xingong.activitymanage.activity.service.impl;

import com.xingong.activitymanage.activity.constant.ActivityStatus;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.*;
import com.xingong.activitymanage.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ForcedParticipationTest {
    @Mock RegistrationMapper registration;
    @Mock ActivityMapper activities;
    @InjectMocks RegistrationServiceImpl service;

    private Activity pending() {
        var a=new Activity();
        a.setId(11L);
        a.setForceParticipation(true);
        a.setStatus(ActivityStatus.PENDING);
        return a;
    }

    @Test void secondAmendmentPassSkipsExistingRegistrations() {
        var a=pending();
        a.setStatus(ActivityStatus.PUBLISHED);
        a.setMaxParticipants(2);
        var batch=List.of(4L,7L);
        when(registration.lockCandidates(11L,0)).thenReturn(batch);
        when(registration.eligibleBatch(11L,batch)).thenReturn(batch,List.of());
        when(registration.insertForced(11L,batch,1)).thenReturn(2);
        service.enrollAmendment(a);
        service.enrollAmendment(a);
        verify(registration,times(1)).insertForced(11L,batch,1);
    }

    @Test void capacityAndBatch() {
        var a=pending();
        var students=List.of(4L,7L);
        when(registration.lockCandidates(11L,0)).thenReturn(students);
        when(registration.eligibleBatch(11L,students)).thenReturn(students);
        a.setMaxParticipants(1);
        assertTrue(assertThrows(BusinessException.class,()->service.enrollOnPublication(a)).getMessage().contains("2"));
        verify(registration,never()).insertForced(any(),any(),anyInt());
        a.setMaxParticipants(0);
        when(registration.insertForced(11L,students,1)).thenReturn(2);
        service.enrollOnPublication(a);
        a.setStatus(ActivityStatus.PUBLISHED);
        assertThrows(BusinessException.class,()->service.enrollOnPublication(a));
        verify(registration).insertForced(11L,students,1);
    }

    @Test void onlySuccessfulAuditEnrolsOnce() {
        var a=pending();
        a.setMaxParticipants(2);
        var bookings=mock(com.xingong.activitymanage.activity.venue.VenueBookingService.class);
        var notices=mock(com.xingong.activitymanage.notice.service.NoticeService.class);
        var enrollment=mock(com.xingong.activitymanage.activity.service.RegistrationService.class);
        a.setCreatorId(7L);
        var organizations=mock(com.xingong.activitymanage.activity.service.ActivityOrganizationService.class);
        when(organizations.isOrganizationAdmin(a)).thenReturn(true);
        var lifecycle=new ActivityServiceImpl(activities,null,null,null,null,null,registration,
                enrollment,null,null,notices,null,organizations,bookings);
        var decision=new com.xingong.activitymanage.activity.dto.ActivityAuditDTO();
        decision.setApproved(true);
        when(activities.selectByIdForUpdate(11L)).thenReturn(a);
        when(activities.updateStatus(11L,ActivityStatus.PUBLISHED)).thenReturn(1);
        lifecycle.audit(11L,decision);
        a.setStatus(ActivityStatus.PUBLISHED);
        assertThrows(BusinessException.class,()->lifecycle.audit(11L,decision));
        var order=inOrder(enrollment,activities);
        order.verify(enrollment).enrollOnPublication(a);
        order.verify(activities).updateStatus(11L,ActivityStatus.PUBLISHED);
        verifyNoMoreInteractions(enrollment);
    }

    @Test void noSelfRegistrationOrCancellation() {
        var a=pending();
        a.setStatus(ActivityStatus.PUBLISHED);
        when(activities.selectByIdForUpdate(11L)).thenReturn(a);
        assertThrows(BusinessException.class,()->service.register(11L));
        assertThrows(BusinessException.class,()->service.cancel(11L));
        verifyNoInteractions(registration);
    }
}
