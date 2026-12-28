package com.xingong.activitymanage.activity.fund;

import com.xingong.activitymanage.activity.application.*;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.service.ActivityOrganizationService;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;
import static com.xingong.activitymanage.activity.fund.FundModels.*;

import com.xingong.activitymanage.activity.entity.Activity;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExecutionTest {
    @Test void claimRequiresLatestAcceptance(){
        assertFalse(ExpenseService.block(3,false,true,true).isEmpty());
        assertFalse(ExpenseService.block(4,false,false,false).isEmpty());
        assertFalse(ExpenseService.block(4,false,true,false).isEmpty());
        assertTrue(ExpenseService.block(4,false,true,true).isEmpty());
        assertFalse(ExpenseService.block(4,true,true,true).isEmpty());
        assertFalse(ExpenseService.block(6,false,true,true).isEmpty());
    }
    @Test void proofAndLock(){
        assertThrows(BusinessException.class,()->ExecutionService.requireEvidence(List.of(),List.of(),null));
        assertDoesNotThrow(()->ExecutionService.requireEvidence(List.of(),List.of(1),null));
        assertThrows(BusinessException.class,()->ExecutionService.summaryAllowed(4,true,"PASSED",true));
    }
    @Test void summaryGates(){
        assertThrows(BusinessException.class,()->ExecutionService.summaryAllowed(3,true,"OPEN",false));
        assertThrows(BusinessException.class,()->ExecutionService.summaryAllowed(4,false,"OPEN",false));
        assertThrows(BusinessException.class,()->ExecutionService.summaryAllowed(4,true,"PENDING",false));
        assertDoesNotThrow(()->ExecutionService.summaryAllowed(4,true,"RECTIFY",true));
    }
    private final String prefix="ft"+UUID.randomUUID().toString().substring(0,8)+"_";
    private final List<String> tables=new ArrayList<>();
    private JdbcTemplate real;
    private TransactionTemplate tx;
    private ExecutionService service;
    private final ThreadLocal<Long> actor=ThreadLocal.withInitial(()->1L);
    private final ThreadLocal<Long> organization=ThreadLocal.withInitial(()->2L);

    private void table(String name,String ddl){
        real.execute("CREATE TABLE "+prefix+name+" "+ddl);
        tables.add(prefix+name);
    }
    private void race(Runnable task)throws Exception{
        var pool=Executors.newFixedThreadPool(2);
        var gate=new CyclicBarrier(2);
        Callable<Integer> run=()->{
            gate.await(10,TimeUnit.SECONDS);
            try{ task.run();return 1;}catch(BusinessException e){return 0;}
        };
        try{
            var a=pool.submit(run);var b=pool.submit(run);
            assertEquals(1,a.get()+b.get());
        }finally{pool.shutdownNow();}
    }
    private <T> T as(long user,long org,Callable<T> action){
        actor.set(user);organization.set(org);
        try(var auth=mockStatic(SecurityUtils.class)){
            auth.when(SecurityUtils::getUserId).thenReturn(user);
            var login=new com.xingong.activitymanage.common.security.LoginUser();
            login.activeWorkspace=user==9?"DEPARTMENT":user==8?"SCHOOL":user==1?"OWNER":null;
            auth.when(SecurityUtils::getLoginUser).thenReturn(login);
            auth.when(()->SecurityUtils.hasRole("STUDENT")).thenReturn(user==3);
            auth.when(()->SecurityUtils.hasRole("ACTIVITY_OWNER")).thenReturn(user==1);
            return tx.execute(status->{
                try{return action.call();}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}
            });
        }
    }

    private void send(long user,int version,String action){
        as(user,3,()->{
            var data=new ObjectMapper().createObjectNode().put("action",action).put("revision",version);
            var form=data.putObject("form").put("start","2022-01-01T10:00").put("end","2022-01-01T11:00")
                    .put("count",3).put("assignee",1).put("deadline","2099-01-01T00:00");
            for(String key:"completion organization outcomes effect improvement location leader content difference problem solution rectification opinion".split(" "))form.put(key,"test");
            service.act(1,data,null);return null;
        });
    }
    @Test @EnabledIfEnvironmentVariable(named="FUND_TEST_PASSWORD",matches=".+")
    void mysqlAcceptance() throws Exception {
        var ds=new DriverManagerDataSource("jdbc:mysql://localhost:3306/activity_manage_test?useSSL=false&serverTimezone=Asia/Shanghai",
                System.getenv().getOrDefault("FUND_TEST_USER","root"),System.getenv("FUND_TEST_PASSWORD"));
        real=new JdbcTemplate(ds);
        tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        tx.setIsolationLevel(Isolation.READ_COMMITTED.value());
        try{

            for(String name:("activity activity_type sys_user sys_user_organization organization activity_organization activity_execution_record activity_archive activity_acceptance_rule activity_feedback_snapshot activity_application activity_result sys_file registration attendance evaluation activity_change_log activity_audit activity_fund_application activity_expense activity_expense_payment venue_booking activity_application_history").split(" "))table(name,"LIKE activity_manage."+name);
            real.update("INSERT INTO "+prefix+"activity(id,activity_name,type_id,start_time,end_time,signup_end_time,max_participants,creator_id,status) VALUES(1,'test',1,NOW()-INTERVAL 2 DAY,NOW()-INTERVAL 1 DAY,NOW()-INTERVAL 3 DAY,10,1,4)");
            real.update("INSERT INTO "+prefix+"sys_user(id,username,password,real_name,status) VALUES(1,'a','-','a',1),(9,'b','-','b',1)");
            table("builtin_org_role","(id bigint,role_code varchar(50),role_name varchar(50))");
            real.update("INSERT INTO "+prefix+"builtin_org_role(id,role_code,role_name) VALUES(1,'ADMIN','test')");
            real.update("INSERT INTO "+prefix+"organization(id,org_code,org_name,org_type,parent_id) VALUES(1,'s','S','SCHOOL',NULL),(2,'c','C','COLLEGE',1),(3,'d','D','DEPARTMENT',2)");
            real.update("INSERT INTO "+prefix+"activity_organization(activity_id,organization_id,organization_role) VALUES(1,3,'HOST')");
            real.update("INSERT INTO "+prefix+"sys_user_organization(user_id,organization_id) VALUES(9,3)");
            table("org_builtin_assignment","(user_id bigint,organization_id bigint,role_id bigint,status int default 1,expires_at datetime)");
            real.update("INSERT INTO "+prefix+"org_builtin_assignment(user_id,organization_id,role_id) VALUES(9,3,1)");
            real.update("INSERT INTO "+prefix+"sys_file(id,original_name,storage_name,storage_path,uploader_id) VALUES(1,'a.jpg','a.jpg','test',1)");
            real.update("INSERT INTO "+prefix+"activity_result(activity_id,file_id) VALUES(1,1)");
            var db=mock(JdbcTemplate.class,inv->{
                var args=inv.getRawArguments().clone();
                if(args.length>0 && args[0] instanceof String sql)
                    args[0]=sql.replaceAll("(?i)(FROM|JOIN|UPDATE|INTO) +([a-z_]+)","$1 "+prefix+"$2");
                try{return inv.getMethod().invoke(real,args);}
                catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
            });

            var perms=mock(OrganizationPermissionService.class);
            when(perms.hasCurrentRole("ADMIN")).thenAnswer(v->actor.get()==9L || actor.get()==8L);
            when(perms.canManageOrganization(3L)).thenAnswer(v->organization.get()==3L || actor.get()==8L);
            when(perms.current()).thenAnswer(v->new OrganizationContext(List.of(),null,organization.get(),List.of("ADMIN"),Set.of(),OrganizationContext.Scope.CURRENT_ORGANIZATION));
            var mapper=mock(ActivityMapper.class);
            var owners=mock(ActivityOrganizationService.class);
            var a=new Activity();a.setId(1L);a.setCreatorId(1L);a.setStatus(4);a.setTypeId(1L);
            when(mapper.selectById(1L)).thenReturn(a);
            when(mapper.selectByIdForUpdate(1L)).thenAnswer(v->{real.queryForList("SELECT id FROM "+prefix+"activity FOR UPDATE");return a;});
            when(owners.isAuthorizedOwner(a)).thenReturn(true);
            service=new ExecutionService(db,perms,mapper,owners,null,null,null,new ObjectMapper().findAndRegisterModules(),
                    mock(com.xingong.activitymanage.notice.service.NoticeService.class),mock(com.xingong.activitymanage.system.service.SpecialGrantService.class));
            assertThrows(BusinessException.class,()->as(9,1,()->{service.requireArchive(a);return null;}));
            send(1,0,"SUMMARY");
            assertThrows(BusinessException.class,()->send(1,1,"PASS"));
            assertThrows(BusinessException.class,()->as(3,1,()->service.detail(1)));
            assertThrows(BusinessException.class,()->as(9,2,()->service.detail(1)));
            send(9,1,"RETURN");
            assertThrows(BusinessException.class,()->service.protectSubmittedResult(1,1));
            send(1,2,"RESUBMIT");
            assertEquals("test",real.queryForObject("SELECT payload->>'$.form.opinion' FROM "+prefix+"activity_execution_record WHERE revision=2",String.class));
            race(()->send(9,3,"PASS"));
            assertThrows(BusinessException.class,()->send(1,4,"RESUBMIT"));
            assertEquals(0,real.queryForObject("SELECT COUNT(*) FROM "+prefix+"activity_archive",Integer.class));
            assertEquals("PASSED",real.queryForObject("SELECT stage FROM "+prefix+"activity_execution_record WHERE revision=4",String.class));
            assertEquals(0,real.queryForObject("SELECT COUNT(*) FROM "+prefix+"activity_expense",Integer.class));
            as(8,1,()->{service.requireArchive(a);service.freeze(1);return null;});
            assertNotNull(as(8,1,()->service.detail(1)).get("archive"));
            assertEquals(4,real.queryForObject("SELECT COUNT(*) FROM "+prefix+"activity_execution_record",Integer.class));
            assertThrows(BusinessException.class,()->service.requireMutable(1));
        }finally{for(String name:tables)real.execute("DROP TABLE "+name);}
    }
}
