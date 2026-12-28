package com.xingong.activitymanage.system.service;

import java.time.LocalDateTime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.common.security.WorkspacePolicy;
import com.xingong.activitymanage.system.dto.*;
import com.xingong.activitymanage.system.mapper.*;
import com.xingong.activitymanage.system.vo.OrganizationContext;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import java.sql.DriverManager;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** 需指定开发环境 URL，使用已有模拟职员。仅执行事务内 DML，始终回滚。 */
@EnabledIfEnvironmentVariable(named="ROLE_ASSIGNMENT_TEST_URL",matches="jdbc:mysql:.*")
class RoleAssignmentMysqlTest {
    static final String ORG="ORGANIZATION", GLOBAL="GLOBAL", SELF="SELF", TREE="ORGANIZATION_AND_DESCENDANTS";

    @Test void rollbackAssignments() throws Exception {
        try (var connection=DriverManager.getConnection(System.getenv("ROLE_ASSIGNMENT_TEST_URL"),
                System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD"))) {
            var ds=new SingleConnectionDataSource(connection,true);
            var db=new JdbcTemplate(ds);
            var factory=new SqlSessionFactoryBean();
            factory.setDataSource(ds);
            var conf=new Configuration();
            conf.setLocalCacheScope(org.apache.ibatis.session.LocalCacheScope.STATEMENT);
            conf.setMapUnderscoreToCamelCase(true);
            factory.setConfiguration(conf);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver().getResources("classpath:mapper/system/*.xml"));
            var sql=new SqlSessionTemplate(factory.getObject());
            var json=new ObjectMapper().findAndRegisterModules().disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            var directory=new RoleDirectory(db,json);
            var mapper=sql.getMapper(RoleAssignmentMapper.class);
            var service=new RoleAssignmentService(directory,null,null,sql.getMapper(UserOrganizationMapper.class),mapper,db,json);
            Long uid=db.queryForObject("SELECT id FROM sys_user WHERE username='demo_school_admin02'",Long.class);
            Long admin=db.queryForObject("SELECT user_id FROM global_builtin_assignment g JOIN builtin_global_role r ON r.id=g.role_id WHERE r.role_code='ADMIN' LIMIT 1",Long.class);
            Long school=org(db,uid,"SCHOOL"), dept=org(db,uid,"DEPARTMENT");
            var login=new LoginUser();
            login.setUserId(admin);
            login.activeWorkspace="SYSTEM";
            login.setRoles(List.of("ADMIN"));
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login,null,List.of()));
            String key="TEST_"+UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
            new TransactionTemplate(new DataSourceTransactionManager(ds)).executeWithoutResult(tx->{
                tx.setRollbackOnly();
                try {
                    long g=directory.save(null,role(GLOBAL,key,1,null),false);
                    long o=directory.save(null,role(ORG,key,1,null),false);
                    var global=request(g,uid,null,null);
                    assertEquals(1,service.grant(global));
                    assertThrows(BusinessException.class,()->service.grant(global));
                    assertThrows(BusinessException.class,()->service.grant(request(o,uid,null,null)));
                    assertThrows(BusinessException.class,()->service.grant(request(g,uid,school,SELF)));
                    assertThrows(BusinessException.class,()->service.grant(request(o,uid,school,GLOBAL)));
                    assertThrows(BusinessException.class,()->service.grant(request(o,uid,dept,TREE)));
                    assertEquals(1,service.grant(request(o,uid,school,TREE)));
                    assertEquals(1,service.grant(request(o,uid,dept,SELF)));
                    DynamicScopeChecks.verify(db,sql,uid,school,dept,g,o,login);
                    var q=new RoleAssignmentQuery(null,null,uid,null,null,null,"CUSTOM","ACTIVE",null,null,null,null,null,null,1,10,null,null,null,null,null);
                    assertEquals(3L,service.page(q,RoleAssignmentService.Page.ASSIGNMENTS).get("total"));
                    assertEquals(1L,service.page(q,RoleAssignmentService.Page.USERS).get("total"));
                    assertEquals(3L,service.page(q,RoleAssignmentService.Page.HISTORY).get("total"));
                    assertEquals(1L,mapper.impact(o).get("users"));
                    assertEquals(2L,mapper.impact(o).get("grantsCount"));
                    assertEquals(1L,directory.list(true).stream().filter(r->r.get("id").equals(o)).findFirst().orElseThrow().get("users"));
                    assertThrows(BusinessException.class,()->directory.save(o,role(ORG,key,1,1),true));
                    assertThrows(BusinessException.class,()->directory.save(o,new RoleDirectory.Form(ORG,key,key,"","SCHOOL",0,1,1,null,null,SELF),false));
                    var mixed = new RoleAssignmentRequest(ORG,List.of(uid),List.of(o,g),school,SELF,null,null,"");
                    assertThrows(BusinessException.class,()->service.grant(mixed));
                    assertThrows(BusinessException.class,()->service.grant(request(o,uid,99999999L,SELF)));
                    assertThrows(BusinessException.class,()->service.grant(request(g,admin,null,null)));
                    long id=db.queryForObject("SELECT id FROM custom_assignment WHERE directory_id=?",Long.class,g);
                    assertTrue(service.change(id,change(1,"DISABLE")));
                    assertThrows(BusinessException.class,()->service.change(id,change(1,"RESTORE")));
                    assertTrue(service.change(id,change(2,"RESTORE")));
                    assertTrue(service.change(id,change(3,"REVOKE")));
                    assertThrows(BusinessException.class,()->service.change(id,change(4,"RESTORE")));
                    assertEquals(1,mapper.effectiveCustom(uid,dept).size());
                    db.update("UPDATE custom_assignment SET starts_at=NOW()-INTERVAL 1 DAY,ends_at=NOW() WHERE directory_id=? AND organization_id=?",o,dept);
                    assertTrue(mapper.effectiveCustom(uid,dept).isEmpty());
                    assertEquals(1,mapper.effectiveCustom(uid,school).size());
                    directory.save(o,role(ORG,key,0,1),false);
                    assertTrue(mapper.effectiveCustom(uid,school).isEmpty());
                    assertThrows(BusinessException.class,()->service.grant(request(o,uid,dept,SELF)));
                    directory.save(o,role(ORG,key,1,2),false);
                    assertTrue(mapper.effectiveCustom(uid,dept).isEmpty());
                    assertEquals(1,mapper.effectiveCustom(uid,school).size());
                    var now=db.queryForObject("SELECT NOW()",LocalDateTime.class).withSecond(0).withNano(0);
                    var future=new RoleAssignmentRequest(GLOBAL,List.of(uid),List.of(g),null,null,now.plusDays(2),now.plusDays(3),"待生效");
                    service.grant(future);
                    assertEquals(1L,mapper.impact(g).get("pendingCount"));
                    long pending=db.queryForObject("SELECT MAX(id) FROM custom_assignment WHERE directory_id=?",Long.class,g);
                    assertThrows(BusinessException.class,()->service.grant(global));
                    assertTrue(service.change(pending,new RoleAssignmentRequest.Change(1,"EDIT",null,now,now.plusDays(1),"调整有效期")));
                    assertFalse(service.change(pending,new RoleAssignmentRequest.Change(2,"EDIT",null,now,now.plusDays(1),"调整有效期")));
                    assertEquals("EXPIRING",mapper.effectiveCustom(uid,null).get(0).get("status"));
                    assertThrows(BusinessException.class,()->service.grant(new RoleAssignmentRequest(GLOBAL,List.of(uid),List.of(g),null,null,now.minusDays(2),now.minusDays(1),"")));
                    assertEquals(8L,service.page(q,RoleAssignmentService.Page.HISTORY).get("total"));
                    login.activeWorkspace="SCHOOL";
                    assertThrows(BusinessException.class,()->service.grant(global));
                    login.setUserId(uid);
                    login.activeWorkspace="SYSTEM";
                    assertThrows(BusinessException.class,()->service.grant(global));
                    login.setRoles(List.of());
                    WorkspacePolicy.apply(login,new OrganizationContext(List.of(),null,null,List.of(),Set.of(),OrganizationContext.Scope.SELF),null,false);
                    assertTrue(login.workspaces.isEmpty());
                    assertTrue(login.effectiveRoles().isEmpty());
                } catch (Exception e) {throw new AssertionError(e);}
            });
            assertEquals(0,db.queryForObject("SELECT COUNT(*) FROM role_directory WHERE code=?",Integer.class,key));
        } finally { SecurityContextHolder.clearContext(); }
    }

    private static Long org(JdbcTemplate db,long uid,String type) {
        return db.queryForObject("SELECT o.id FROM organization o JOIN sys_user_organization m ON m.organization_id=o.id WHERE m.user_id=? AND o.org_type=? AND m.status=1 LIMIT 1",Long.class,uid,type);
    }

    private static RoleDirectory.Form role(String scope,String key,int enabled,Integer version) {
        return new RoleDirectory.Form(scope,key,key,"",scope.equals(ORG)?"SCHOOL,DEPARTMENT":"",0,enabled,version,null,null,scope.equals(ORG)?TREE:SELF);
    }

    private static RoleAssignmentRequest request(long id,long uid,Long org,String range) {
        return new RoleAssignmentRequest(org==null?GLOBAL:ORG,List.of(uid),List.of(id),org,range,null,null,"事务回滚验证");
    }

    private static RoleAssignmentRequest.Change change(int version,String op) {
        return new RoleAssignmentRequest.Change(version,op,null,null,null,null);
    }
}
