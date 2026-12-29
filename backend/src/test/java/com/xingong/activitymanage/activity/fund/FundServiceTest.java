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

class FundServiceTest {
    @Test void precisionAndFloor(){
        assertEquals(new BigDecimal("1.01"),new ApplicationForm.Budget("a",new BigDecimal("1.5"),"份",new BigDecimal("0.67"),null,null).getAmount());
        for(String value:List.of("-1","0.001","10000000000000000"))
            assertThrows(BusinessException.class,()->money(new BigDecimal(value),false));
        assertThrows(BusinessException.class,()->floor(BigDecimal.ONE,BigDecimal.ZERO,BigDecimal.TEN));
    }
    @Test void notificationFailure(){
        var notices=mock(com.xingong.activitymanage.notice.service.NoticeService.class);
        doThrow(new IllegalStateException("模拟通知失败")).when(notices).sendNow(1L,"FUND_APPROVAL_PENDING","a","b","ACTIVITY_FUND",1L);
        assertDoesNotThrow(()->new FundNotification(notices).deliver(new FundNotification.Message(1L,List.of(1L),"FUND_APPROVAL_PENDING","a","b")));
    }

    private final String prefix="ft"+UUID.randomUUID().toString().substring(0,8)+"_";
    private final List<String> tables=new ArrayList<>();
    private final List<String> views=new ArrayList<>();
    private JdbcTemplate real;
    private TransactionTemplate tx;
    private FundService service;
    private final ThreadLocal<Long> actor=ThreadLocal.withInitial(()->1L);
    private final ThreadLocal<Long> organization=ThreadLocal.withInitial(()->2L);

    private void table(String name,String ddl){
        real.execute("CREATE TABLE "+prefix+name+" "+ddl);
        tables.add(prefix+name);
    }
    private ExpenseService expense;
    private void act(long user,String op,long doc,int revision,String body){
        as(user,2,()->{
            var mapper=new ObjectMapper().enable(com.fasterxml.jackson.core.JsonParser.Feature.ALLOW_SINGLE_QUOTES)
                    .enable(com.fasterxml.jackson.core.JsonParser.Feature.ALLOW_UNQUOTED_FIELD_NAMES);
            var data=mapper.createObjectNode().put("op",op).put("version",5).put("doc",doc).put("revision",revision);
            data.set("form",mapper.readTree(body));
            expense.act(1,data,Set.of("CLAIM","INVOICE").contains(op)?mock(MultipartFile.class):null);
            return null;
        });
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
    private void fixture(){
        for(String name:List.of("activity_fund_application","workflow_rule","workflow_instance","workflow_record",
                "workflow_node","workflow_fund_detail","activity_fund_disbursement","activity_expense","activity_supplier","activity_invoice_link","activity_expense_payment")) table(name,"LIKE activity_manage."+name);
        for(String name:List.of("wf_finance_rule","wf_fund_flow","wf_fund_step","wf_expense_step")){
            String projection=real.queryForObject("SELECT view_definition FROM information_schema.views WHERE table_schema='activity_manage' AND table_name=?",String.class,name);
            real.execute("CREATE VIEW "+prefix+name+" AS "+projection.replace("`activity_manage`.`workflow_","`"+prefix+"workflow_"));
            views.add(prefix+name);
        }
        table("activity","(id bigint,activity_name varchar(30),type_id bigint,status int,creator_id bigint)");
        table("activity_type","(id bigint,type_name varchar(30))");
        table("activity_application","(id bigint,activity_id bigint,revision int,total_budget decimal(18,2),application_status varchar(30))");
        table("activity_application_budget","(id bigint,application_id bigint,budget_item varchar(30),quantity int,unit varchar(20),unit_price decimal(18,2),amount decimal(18,2),purpose text,remark text)");
        table("wf_admin_flow","(application_id bigint,application_version int,approval_status varchar(30))");
        table("activity_organization","(activity_id bigint,organization_id bigint,organization_role varchar(20))");
        table("organization","(id bigint,parent_id bigint,org_name varchar(30),org_type varchar(30),status int)");
        table("sys_user","(id bigint,status int,real_name varchar(30))");
        table("builtin_org_role","(id bigint,role_code varchar(30))");
        table("sys_user_organization","(user_id bigint,organization_id bigint,status int)");
        table("org_builtin_assignment","(user_id bigint,organization_id bigint,status int,role_id bigint)");
        table("sys_file","(id bigint,original_name varchar(50))");
        for(String values:List.of("activity VALUES(1,'test',1,1,1)","activity_type VALUES(1,'type')",
                "activity_application VALUES(1,1,1,90,'PENDING_APPROVAL')","wf_admin_flow VALUES(1,1,'APPROVED')",
                "activity_application_budget VALUES(1,1,'book',1,'u',90,90,'','')","activity_organization VALUES(1,2,'HOST')",
                "organization VALUES(1,null,'S','SCHOOL',1),(2,1,'C','COLLEGE',1),(3,1,'B','COLLEGE',1)",
                "sys_user VALUES(1,1,'owner'),(2,1,'college'),(3,1,'school'),(4,1,'manager')",
                "builtin_org_role VALUES(1,'FINANCE_APPROVER'),(2,'FINANCE_MANAGER')",
                "sys_user_organization VALUES(1,2,1),(2,2,1),(3,1,1),(4,2,1),(4,3,1)",
                "org_builtin_assignment VALUES(1,2,1,1),(2,2,1,1),(3,1,1,1),(4,2,1,2),(4,3,1,2)"))
            real.update("INSERT INTO "+prefix+values);
    }
    private <T> T as(long user,long org,Callable<T> action){
        actor.set(user);organization.set(org);
        try(var auth=mockStatic(SecurityUtils.class)){
            var principal = new com.xingong.activitymanage.common.security.LoginUser();
            principal.activeWorkspace = user==1 ? "OWNER" : user==9 ? "SYSTEM" : "FINANCE";
            auth.when(SecurityUtils::getLoginUser).thenReturn(principal);
            auth.when(SecurityUtils::getUserId).thenReturn(user);
            auth.when(()->SecurityUtils.hasRole("ADMIN")).thenReturn(user==9);
            auth.when(()->SecurityUtils.hasRole("ACTIVITY_OWNER")).thenReturn(user==1);
            return tx.execute(status->{
                try{return action.call();}catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}
            });
        }
    }
    private long submit(int version,String kind,String amount){
        var form=new Form(1L,version,kind,"ADVANCE","purpose","reason",List.of(
                new ApplicationForm.Budget("book",BigDecimal.ONE,"unit",new BigDecimal(amount),null,null)));
        return as(1,2,()->service.submit(form,null));
    }
    private void decide(long user,int version,long node,String action,String value,String reason){
        as(user,user==3?1:2,()->{ service.decide(1,new Decision(version,node,action,new BigDecimal(value),reason));return null;});
    }
    private void pay(int version,String amount,String voucher){
        as(4,2,()->{service.pay(1,new Payment(version,new BigDecimal(amount),java.time.LocalDate.now(),"登记","test",voucher,"test"));return null;});
    }

    @Test @EnabledIfEnvironmentVariable(named="FUND_TEST_PASSWORD",matches=".+")
    void mysqlFlowAndConcurrentPayments() throws Exception {
        var ds=new DriverManagerDataSource("jdbc:mysql://localhost:3306/activity_manage_test?useSSL=false&serverTimezone=Asia/Shanghai",
                System.getenv().getOrDefault("FUND_TEST_USER","root"),System.getenv("FUND_TEST_PASSWORD"));
        real=new JdbcTemplate(ds);
        tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        tx.setIsolationLevel(Isolation.READ_COMMITTED.value());
        try{
            fixture();
            // 只改写表名，所有 SQL、事务和行锁均由真实 MySQL 执行。
            var db=mock(JdbcTemplate.class,inv->{
                var args=inv.getRawArguments().clone();
                if(args.length>0 && args[0] instanceof String sql)
                    args[0]=sql.replaceAll("(?i)(FROM|JOIN|UPDATE|INTO) +([a-z_]+)","$1 "+prefix+"$2");
                try{return inv.getMethod().invoke(real,args);}
                catch(java.lang.reflect.InvocationTargetException e){throw e.getCause();}
            });
            var perms=mock(OrganizationPermissionService.class);
            when(perms.hasCurrentRole(anyString())).thenReturn(true);
            when(perms.current()).thenAnswer(v->new OrganizationContext(List.of(),null,organization.get(),List.of(),Set.of(),OrganizationContext.Scope.SELF));
            var activities=mock(ActivityMapper.class);
            when(activities.selectByIdForUpdate(1L)).thenReturn(new Activity());
            when(activities.selectById(1L)).thenReturn(new Activity());
            var owners=mock(ActivityOrganizationService.class);
            when(owners.isAuthorizedOwner(any())).thenReturn(true);
            service=new FundService(db,perms,activities,owners,null,new ObjectMapper(),event->{});
            var steps=List.of(new ApprovalRule.Step("college","COLLEGE",null),new ApprovalRule.Step("school","SCHOOL",null));
            as(9,2,()->{ service.save(new ApprovalRule(null,"rule","COLLEGE",null,null,BigDecimal.ZERO,null,1,true,false,false,steps));return null;});
            assertThrows(BusinessException.class,()->submit(0,"INITIAL","100"));
            real.update("UPDATE "+prefix+"activity_application SET application_status='APPROVED'");
            var source=as(1,2,service::sources).get(0);
            assertEquals("90.00",((Map<?,?>)((List<?>)source.get("items")).get(0)).get("unitPrice"));
            assertEquals(1L,submit(0,"INITIAL","100"));
            var detail=as(2,2,()->service.detail(1));
            assertEquals(true,detail.get("can_decide"));
            var snapshot=((Map<?,?>)((List<?>)detail.get("versions")).get(0)).get("form_snapshot");
            assertInstanceOf(String.class,snapshot);
            assertEquals("100",new ObjectMapper().readTree((String)snapshot).at("/items/0/unitPrice").asText());
            real.update("UPDATE "+prefix+"org_builtin_assignment SET status=0 WHERE user_id=2");
            assertThrows(BusinessException.class,()->decide(2,1,1,"APPROVE","100",""));
            real.update("UPDATE "+prefix+"org_builtin_assignment SET status=1 WHERE user_id=2");
            assertEquals("90.00",as(1,2,()->service.detail(1)).get("original_amount"));
            assertThrows(BusinessException.class,()->as(4,3,()->service.detail(1)));
            assertThrows(BusinessException.class,()->decide(9,1,1,"APPROVE","100",""));
            assertThrows(BusinessException.class,()->decide(1,1,1,"APPROVE","100",""));
            assertThrows(BusinessException.class,()->decide(2,1,1,"APPROVE","101","x"));
            assertThrows(BusinessException.class,()->decide(2,1,1,"APPROVE","99",""));
            decide(2,1,1,"RETURN","0","fix");
            submit(1,"INITIAL","100");
            decide(2,2,3,"REJECT","0","no");
            submit(2,"INITIAL","120");
            as(9,2,()->{service.save(new ApprovalRule(1L,"new","COLLEGE",null,null,BigDecimal.ZERO,null,1,true,false,false,steps.subList(0,1)));return null;});
            decide(2,3,5,"APPROVE","110","cut");
            assertThrows(BusinessException.class,()->decide(2,3,5,"APPROVE","110",""));
            assertThrows(BusinessException.class,()->pay(3,"1","early"));
            decide(3,3,6,"APPROVE","100","cut");
            assertEquals("100.00",as(4,2,()->service.detail(1)).get("approved_amount"));
            var pool=Executors.newFixedThreadPool(2);
            try{
                var barrier=new CyclicBarrier(2);
                Callable<Integer> job=()->{
                    barrier.await(10,TimeUnit.SECONDS);
                    try{pay(3,"60",UUID.randomUUID().toString());return 1;}
                    catch(BusinessException ex){assertTrue(ex.getMessage().contains("超过剩余"));return 0;}
                };
                var first=pool.submit(job);var second=pool.submit(job);
                assertEquals(1,first.get()+second.get());
            } finally {pool.shutdownNow();}
            pay(3,"20","batch");
            assertThrows(BusinessException.class,()->pay(3,"10","batch"));
            assertEquals("80.00",as(4,2,()->service.detail(1)).get("paid_amount"));
            assertThrows(BusinessException.class,()->submit(3,"DECREASE","21"));
            submit(3,"INCREASE","25");
            decide(2,4,7,"APPROVE","125","");
            assertEquals("125.00",as(4,2,()->service.detail(1)).get("approved_amount"));
            assertFalse(((List<?>)as(4,2,service::dashboard).get("stats")).isEmpty());
            submit(4,"DECREASE","45");
            assertThrows(BusinessException.class,()->decide(2,5,8,"APPROVE","79","cut"));
            decide(2,5,8,"APPROVE","80","");
            assertEquals("0.00",as(4,2,()->service.detail(1)).get("remaining_payable"));
            assertThrows(BusinessException.class,()->pay(5,"0.01","extra"));
            assertEquals(90,real.queryForObject("SELECT amount FROM "+prefix+"activity_application_budget",Integer.class));
            var files=mock(ApplicationFiles.class);
            when(files.save(anyString(),any())).thenReturn(1L);
            expense=new ExpenseService(service,db,files,activities,new ObjectMapper());
            act(1,"SUPPLIER",0,0,"{name:'s',contact:'c',phone:'1',tax:'t',address:'a',type:'b'}");
            String buy="{title:'buy',reason:'r',supplierId:1,items:[{name:'a',spec:'b',quantity:2,unit:'u',price:40,purpose:'x'}]}";
            assertThrows(BusinessException.class,()->act(1,"PURCHASE",0,0,buy.replace("40","41")));
            act(1,"PURCHASE",0,0,buy);
            assertThrows(BusinessException.class,()->act(1,"APPROVE",1,1,"{amount:80,opinion:'yes'}"));
            act(2,"APPROVE",1,1,"{amount:80,opinion:'yes'}");
            act(1,"START",1,2,"{}");
            act(1,"COMPLETE",1,3,"{items:[{price:35}]}");
            String invoice="{type:'普通',code:'1234567890',number:'12345678',date:'2024-01-01',seller:'s',sellerTax:'s',buyer:'b',buyerTax:'b',amount:70,tax:0}";
            act(1,"INVOICE",0,0,invoice);
            assertThrows(BusinessException.class,()->act(1,"INVOICE",0,0,invoice));
            String claim="{title:'claim',reason:'r',items:[{invoice:2,purchase:1,line:1,amount:60,purpose:'x'}]}";
            race(()->act(1,"CLAIM",0,0,claim));
            long firstClaim=real.queryForObject("SELECT MAX(id) FROM "+prefix+"activity_expense",Long.class);
            act(2,"RETURN",firstClaim,1,"{opinion:'fix'}");
            act(1,"CLAIM",firstClaim,0,claim);
            long cid=real.queryForObject("SELECT MAX(id) FROM "+prefix+"activity_expense",Long.class);
            act(2,"APPROVE",cid,1,"{amount:55,opinion:'cut'}");
            String paid="{amount:40,method:'m',date:'2024-01-01',voucher:'";
            race(()->act(4,"PAY",cid,2,paid+UUID.randomUUID()+"'}"));
            assertThrows(BusinessException.class,()->act(4,"PAY",cid,3,paid+"x'}"));
            act(4,"PAY",cid,3,paid.replace("40","15")+"y'}");
            var summary=(Map<?,?>)as(4,2,()->expense.read(1)).get("summary");
            assertEquals("55.00",summary.get("settled"));
            assertEquals("70.00",summary.get("purchased"));
            assertThrows(BusinessException.class,()->act(4,"CLOSE",0,0,"{}"));
            real.update("UPDATE "+prefix+"activity SET status=4");
            act(4,"CLOSE",0,0,"{}");
            assertThrows(BusinessException.class,()->submit(5,"INCREASE","1"));
        } finally {for(String view:views) real.execute("DROP VIEW "+view);for(String t:tables) real.execute("DROP TABLE "+t);}
    }
}
