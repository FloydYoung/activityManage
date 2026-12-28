package com.xingong.activitymanage.activity.venue;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class VenueCompletion {
    private final JdbcTemplate sql;
    private final VenueBookingService bookings;

    public VenueCompletion(JdbcTemplate sql,VenueBookingService bookings) {
        this.sql=sql;
        this.bookings=bookings;
    }

    @Scheduled(initialDelay=60000,fixedDelay=60000)
    public void complete() {
        for(Long id:sql.queryForList("SELECT id FROM venue_booking WHERE booking_status='CONFIRMED' AND cleanup_end_time<=NOW() ORDER BY id LIMIT 200",Long.class)) {
            try { bookings.expire(id); }
            catch(RuntimeException ex) { org.slf4j.LoggerFactory.getLogger(getClass()).warn("场地预约到期处理失败 {}",id,ex); }
        }
    }
}
