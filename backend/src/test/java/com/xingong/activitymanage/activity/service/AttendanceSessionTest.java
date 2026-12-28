package com.xingong.activitymanage.activity.service;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttendanceSessionTest {
    @Test void effectiveAfterCorrection() {
        var a=new Activity();
        a.setStatus(4);
        assertTrue(AttendanceSessionService.effective(a,true,true,false));
        a.setAttendanceMode("CHECK_IN_OUT");
        for(boolean left:new boolean[]{false,true,false})
            assertEquals(left,AttendanceSessionService.effective(a,true,true,left));
        assertFalse(AttendanceSessionService.effective(a,false,true,true));
        a.setStatus(5);
        assertFalse(AttendanceSessionService.effective(a,true,true,true));
        assertEquals("88.89",QualityController.rate(80,90).toString());
        assertEquals("90.00",QualityController.rate(90,100).toString());
        assertEquals("80.00",QualityController.rate(80,100).toString());
    }

    @Test void legacyAndDual() {
        var a=new Activity();
        var now=LocalDateTime.now();
        a.setEndTime(now.plusMinutes(5));
        assertEquals("已完成参与",AttendanceSessionService.participation(a,true,false,now));
        a.setAttendanceMode("CHECK_IN_OUT");
        assertEquals("等待签退",AttendanceSessionService.participation(a,true,false,now));
        assertEquals("未签退",AttendanceSessionService.participation(a,true,false,now.plusHours(1)));
        assertEquals("已签退",AttendanceSessionService.participation(a,true,true,now));
        assertThrows(BusinessException.class,()->AttendanceSessionService.validate(true,false,false));
        assertThrows(BusinessException.class,()->AttendanceSessionService.validate(true,true,true));
    }

    @Test @SuppressWarnings("unchecked") void scanGuards() {
        var redis=mock(StringRedisTemplate.class);
        ValueOperations<String,String> ops=mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        var db=mock(JdbcTemplate.class);
        var mapper=mock(ActivityMapper.class);
        var service=new AttendanceSessionService(db,mapper,null,redis);
        var a=new Activity();
        var now=LocalDateTime.now();
        a.setStartTime(now.minusMinutes(5));
        a.setEndTime(now.plusHours(1));
        a.setStatus(3);
        a.setActivityName("测试");
        when(mapper.selectByIdForUpdate(1L)).thenReturn(a);
        String token="A".repeat(43);
        when(ops.get(anyString())).thenReturn(null,"1:2:CHECK_IN");
        assertTrue(assertThrows(BusinessException.class,()->service.scan(token)).getMessage().contains("过期"));
        assertTrue(assertThrows(BusinessException.class,()->service.scan(token,7L)).getMessage().contains("不一致"));
        verifyNoInteractions(mapper);
        var kind=AttendanceSessionService.Kind.CHECK_IN;
        var closed=new AttendanceSessionService.Session(2,kind,4,now.minusMinutes(1),now.plusMinutes(5),now,"CLOSED");
        var open=new AttendanceSessionService.Session(2,kind,4,now.minusMinutes(1),now.plusMinutes(5),null,"OPEN");
        doReturn(List.of(closed),List.of(open)).when(db).query(anyString(),any(RowMapper.class),eq(1L));
        assertTrue(assertThrows(BusinessException.class,()->service.scan(token)).getMessage().contains("关闭"));
        try(var auth=mockStatic(SecurityUtils.class)) {
            auth.when(SecurityUtils::getUserId).thenReturn(3L);
            when(db.queryForList(anyString(),eq(Long.class),eq(3L),eq(1L))).thenReturn(List.of(),List.of(8L));
            assertTrue(assertThrows(BusinessException.class,()->service.scan(token)).getMessage().contains("报名"));
            when(db.queryForList(anyString(),eq(8L))).thenReturn(List.of(),List.of(Map.of()));
            assertEquals(true,service.scan(token).get("completed"));
            assertTrue(assertThrows(BusinessException.class,()->service.scan(token)).getMessage().contains("已签到"));
            verify(db,times(1)).update(startsWith("insert into attendance("),any(),eq(3L),eq(2L),eq(8L));
        }
    }
}
