package com.xingong.activitymanage.activity.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.sql.ResultSet;
import java.time.*;
import java.util.*;
import static com.xingong.activitymanage.activity.service.PreparationService.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PreparationServiceTest {
    private final Activity activity=new Activity();
    private final ActivityMapper activities=mock(ActivityMapper.class);
    private final ActivityOrganizationService access=mock(ActivityOrganizationService.class);
    private final LoginUser user=new LoginUser();
    private final Fields task=new Fields("设备检查",State.TODO,"小组",LocalDate.now(),"待核对");
    private int revision;
    private String payload;
    private LocalDateTime confirmed;
    // 内存替身，仅允许清单读写，不连接业务库。
    private final JdbcTemplate jdbc=new JdbcTemplate(){
        @Override public int update(String sql,Object... args){
            assertTrue(sql.startsWith("INSERT INTO activity_preparation(") || sql.startsWith("UPDATE activity_preparation "));
            payload=(String)args[revision==0?1:0];
            confirmed=Boolean.TRUE.equals(args[1])?LocalDateTime.now():null;
            revision++;
            return 1;
        }
        @Override public <T> List<T> query(String sql,RowMapper<T> mapper,Object... args){
            assertTrue(sql.contains("FROM activity_preparation"));
            if(revision==0) return List.of();
            try{
                var rs=mock(ResultSet.class);
                when(rs.getInt("revision")).thenReturn(revision);
                when(rs.getString("items")).thenReturn(payload);
                when(rs.getObject("confirmed_at",LocalDateTime.class)).thenReturn(confirmed);
                return List.of(mapper.mapRow(rs,0));
            }catch(Exception ex){throw new AssertionError(ex);}
        }
    };
    private final PreparationService service=new PreparationService(activities,access,jdbc,new ObjectMapper().findAndRegisterModules());

    @BeforeEach void setup(){
        user.setUserId(7L); user.setRoles(List.of("ACTIVITY_OWNER")); user.activeWorkspace="OWNER";
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user,null,List.of()));
        activity.setId(5L); activity.setStatus(2); activity.setCreatorId(7L);
        activity.setStartTime(LocalDateTime.now().plusDays(1));
        when(activities.selectById(5L)).thenReturn(activity);
        when(activities.selectByIdForUpdate(5L)).thenReturn(activity);
        when(access.isAuthorizedOwner(activity)).thenReturn(true);
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}

    @Test void editConfirmReopenAndDelete(){
        var list=service.change(5,new Command(0,Action.ADD,null,task));
        var id=list.items().get(0).id();
        assertThrows(BusinessException.class,()->service.change(5,new Command(1,Action.CONFIRM,null,null)));
        assertThrows(BusinessException.class,()->service.change(5,new Command(0,Action.REMOVE,id,null)));
        var done=new Fields(task.title(),State.DONE,task.assignee(),task.due(),"完成");
        assertEquals(100,service.change(5,new Command(1,Action.EDIT,id,done)).progress().percent());
        service.change(5,new Command(2,Action.CONFIRM,null,null));
        assertNotNull(service.get(5).progress().confirmedAt());
        assertThrows(BusinessException.class,()->service.change(5,new Command(3,Action.REMOVE,id,null)));
        service.change(5,new Command(3,Action.REOPEN,null,null));
        assertNull(service.summary(activity).confirmedAt());
        assertTrue(service.change(5,new Command(4,Action.REMOVE,id,null)).items().isEmpty());
        verify(activities,never()).updateStatus(any(),any());
    }

    @Test void unauthorizedAndReadOnly(){
        when(access.isAuthorizedOwner(activity)).thenReturn(false);
        for(String workspace:List.of("OWNER","FINANCE","STUDENT")){
            user.activeWorkspace=workspace;
            if(workspace.equals("STUDENT"))user.setRoles(List.of("STUDENT"));
            assertThrows(BusinessException.class,()->service.get(5));
            assertThrows(BusinessException.class,()->service.change(5,new Command(0,Action.ADD,null,task)));
        }
        user.setRoles(List.of()); user.activeWorkspace="COLLEGE";
        when(access.isOrganizationAdmin(activity)).thenReturn(true);
        assertFalse(service.get(5).writable());
        assertThrows(BusinessException.class,()->service.change(5,new Command(0,Action.ADD,null,task)));
        assertEquals(0,revision);
    }

    @Test void historyIsNotBackfilled(){
        activity.setStartTime(LocalDateTime.now().minusMinutes(1));
        for(int status:List.of(0,1,2,3,4,5,6)){
            activity.setStatus(status);
            assertThrows(BusinessException.class,()->service.change(5,new Command(0,Action.ADD,null,task)));
            if(status>=2)assertFalse(service.summary(activity).recorded());
        }
        assertEquals(0,revision);
    }
}
