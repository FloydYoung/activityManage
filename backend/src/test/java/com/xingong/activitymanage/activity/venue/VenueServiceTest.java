package com.xingong.activitymanage.activity.venue;

import com.xingong.activitymanage.activity.application.ApplicationForm;
import com.xingong.activitymanage.activity.application.ApplicationMapper.Header;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext.Scope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.*;
import java.util.*;
import static com.xingong.activitymanage.activity.venue.VenueModels.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VenueServiceTest {
    final LocalDateTime start=LocalDateTime.of(2038,5,10,9,0);
    final Window w=Window.of(start,start.plusHours(2),60,60);
    final VenueCatalog catalog=mock(VenueCatalog.class);
    final JdbcTemplate sql=mock(JdbcTemplate.class);
    final OrganizationPermissionService permissions=mock(OrganizationPermissionService.class);
    final VenueBookingService service=new VenueBookingService(sql,catalog,null,null,permissions);

    Room room(String state) {
        return new Room(1L,2L,3L,"a","hall","","",50,"north","","",LocalTime.of(8,0),LocalTime.of(12,0),state);
    }

    @Test void capacityAndStatus() {
        assertNull(VenueCatalog.invalid(room("ENABLED"),w,50));
        assertNotNull(VenueCatalog.invalid(room("ENABLED"),w,51));
        assertNotNull(VenueCatalog.invalid(room("MAINTENANCE"),w,20));
        assertNotNull(VenueCatalog.invalid(room("DISABLED"),w,20));
    }

    @Test void setupAndCleanupMustFitIncludingOvernight() {
        assertEquals(start.minusHours(1),w.setup());
        assertEquals(start.plusHours(3),w.cleanup());
        assertFalse(w.within(LocalTime.of(8,1),LocalTime.of(13,0)));
        assertFalse(w.within(LocalTime.of(7,0),LocalTime.of(11,59)));
        var night=Window.of(start.plusHours(14),start.plusHours(16),30,30);
        assertTrue(night.within(LocalTime.of(22,0),LocalTime.of(2,0)));
        assertFalse(night.within(LocalTime.of(8,0),LocalTime.of(23,59)));
        assertTrue(night.within(LocalTime.MIN,LocalTime.MIN));
        assertThrows(BusinessException.class,()->Window.of(start,start,-1,0));
    }

    @ParameterizedTest
    @CsvSource({"8,12,true","7,9,true","11,13,true","7,13,true","9,10,true","7,8,false","12,13,false","11,26,true"})
    void occupancy(int from,int to,boolean conflict) {
        var day=start.toLocalDate().atStartOfDay();
        var old=Window.of(day.plusHours(from),day.plusHours(to),0,0);
        assertEquals(conflict,old.setup().isBefore(w.cleanup()) && old.cleanup().isAfter(w.setup()));
    }

    @Test void multiVenueChecksBeforeAnyWrites() {
        ApplicationForm f=mock(ApplicationForm.class);
        when(f.venues()).thenReturn(List.of(new Need(2L,1L,60,60,""),new Need(1L,1L,60,60,"")));
        when(f.startTime()).thenReturn(w.start());
        when(f.endTime()).thenReturn(w.end());
        when(f.participants()).thenReturn(20);
        when(catalog.require(2L,1L,w,20,0)).thenReturn("Hall");
        when(catalog.require(1L,1L,w,20,0)).thenThrow(new BusinessException("conflict"));
        assertThrows(BusinessException.class,()->service.confirm(new Header(),f));
        var order=inOrder(catalog);
        order.verify(catalog).lock(List.of(2L,1L));
        order.verify(catalog).require(2L,1L,w,20,0);
        order.verify(catalog).require(1L,1L,w,20,0);
        verifyNoInteractions(sql);
    }

    @Test void alwaysLocksDistinctRoomsInAscendingOrder() {
        var jdbc=mock(JdbcTemplate.class);
        String query="SELECT id FROM venue WHERE id=? FOR UPDATE";
        when(jdbc.queryForList(eq(query),anyLong())).thenReturn(List.of(Map.of("id",1L)));
        new VenueCatalog(jdbc).lock(List.of(3L,1L,3L,2L));
        var order=inOrder(jdbc);
        order.verify(jdbc).queryForList(query,1L);
        order.verify(jdbc).queryForList(query,2L);
        order.verify(jdbc).queryForList(query,3L);
        order.verifyNoMoreInteractions();
    }

    @Test void locationComesFromLockedReservations() {
        assertEquals("A；B",VenueBookingService.location(List.of("A","B")));
        assertThrows(BusinessException.class,()->VenueBookingService.location(List.of("a".repeat(201))));
        assertFalse(VenueBookingService.covers(w,start.minusMinutes(10),w.end()));
    }

    @Test void cannotAccessAnotherOrganizersHistory() {
        when(permissions.dataRange()).thenReturn(new OrganizationPermissionService.DataRange(Scope.CURRENT_ORGANIZATION,8L,1L,Set.of(1L)));
        when(sql.query(anyString(),org.mockito.ArgumentMatchers.<RowMapper<Booking>>any(),eq(5L))).thenReturn(
                List.of(new Booking(5L,1,3,null,2,9,20,1,"CONFIRMED",w)));
        assertThrows(BusinessException.class,()->service.history(5));
    }
}
