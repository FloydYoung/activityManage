package com.xingong.activitymanage.system.service.impl;

import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.system.mapper.*;
import com.xingong.activitymanage.system.service.UserOrganizationService;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.sql.DriverManager;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;

/** 可选的 MySQL 定向测试。所有写操作均使用同一连接下的会话临时表，断开后自动释放。 */
@EnabledIfEnvironmentVariable(named = "USER_ORG_TEST_URL", matches = "jdbc:mysql:.*")
class UserOrganizationMysqlTest {
    @Test
    void isolatedMembershipAndGrantTransactions() throws Exception {
        try (var connection = DriverManager.getConnection(System.getenv("USER_ORG_TEST_URL"),
                System.getenv("DB_USERNAME"), System.getenv("DB_PASSWORD"))) {
            var ds = new SingleConnectionDataSource(connection, true);
            var jdbc = new JdbcTemplate(ds);
            var factory = new SqlSessionFactoryBean();
            factory.setDataSource(ds);
            var config = new Configuration();
            config.setMapUnderscoreToCamelCase(true);
            // MySQL 视图不解析临时表，测试连接内展开同一投影，避免读到真实授权。
            config.setDatabaseId("temporary");
            factory.setConfiguration(config);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath:mapper/system/*.xml"));
            var sql = new SqlSessionTemplate(factory.getObject());
            var members = sql.getMapper(UserOrganizationMapper.class);
            var roles = sql.getMapper(SysRoleMapper.class);
            var grants = sql.getMapper(UserOrganizationRoleMapper.class);
            // MySQL 临时表在同一语句内不能多次打开，先验证含 UNION 的只读查询。
            assertTrue(members.byOrganization(-701L).isEmpty());
            for (String table : List.of("sys_user_organization", "role_assignment",
                    "sys_user", "organization")) {
                jdbc.execute("CREATE TEMPORARY TABLE fixture_" + table + " LIKE " + table);
                jdbc.execute("CREATE TEMPORARY TABLE " + table + " LIKE fixture_" + table);
            }
            jdbc.update("INSERT INTO sys_user(id,username,real_name,password) VALUES (-701,'fixture','fixture','')");
            jdbc.update("INSERT INTO organization(id,org_code,org_name,org_type,parent_id,status) VALUES "
                    + "(1,'S','S','SCHOOL',NULL,1),(2,'A','A','COLLEGE',1,1),"
                    + "(3,'B','B','COLLEGE',1,1),(4,'C','C','COLLEGE',1,0)");
            Long admin = jdbc.queryForObject("SELECT base_id FROM builtin_org_role WHERE role_code='ADMIN'", Long.class);
            Long owner = jdbc.queryForObject("SELECT id FROM builtin_global_role WHERE role_code='ACTIVITY_OWNER'", Long.class);
            Long user = -701L;
            jdbc.update("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',?,?)", user, owner);

            var wrapped = mock(UserOrganizationMapper.class, delegatesTo(members));
            var target = new UserOrganizationServiceImpl(wrapped, grants, roles,
                    sql.getMapper(SysUserMapper.class), sql.getMapper(StudentMapper.class));
            var proxy = new ProxyFactory(target);
            var tx = new TransactionInterceptor();
            tx.setTransactionManager(new DataSourceTransactionManager(ds));
            tx.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
            proxy.addAdvice(tx);
            var service = (UserOrganizationService) proxy.getProxy();

            service.add(user, 2L);
            service.add(user, 3L);
            assertThrows(BusinessException.class, () -> service.add(user, 4L));
            assertThrows(DuplicateKeyException.class, () -> jdbc.update(
                    "UPDATE sys_user_organization SET is_primary=1 WHERE user_id=? AND organization_id=3", user));
            // 让切换的第二步失败，验证第一步清除原主要组织已被真正回滚。
            doThrow(new IllegalStateException("forced rollback")).when(wrapped).update(any());
            assertThrows(IllegalStateException.class, () -> service.setPrimary(user, 3L));
            verify(wrapped).clearPrimary(user);
            assertEquals(1, members.byUser(user).get(0).isPrimary());
            assertEquals(2L, members.byUser(user).get(0).organizationId());
            reset(wrapped);
            service.setPrimary(user, 3L);
            assertEquals(3L, service.overview(user).memberships().get(0).organizationId());
            service.grant(user, 2L, admin);
            service.grant(user, 3L, admin);
            assertEquals(2, service.userRoles(user).size());
            assertEquals(owner, roles.selectRolesByUserId(user).get(0).getId());
            assertEquals(1, roles.selectRolesByUserId(user).size());
            Long key = service.roles(2L).get(0).id();
            assertThrows(BusinessException.class, () -> service.revoke(user, 3L, key));
            assertThrows(BusinessException.class, () -> service.remove(user, 2L));
            service.changeRole(user, 2L, key, owner);
            assertEquals(owner, service.roles(2L).get(0).roleId());
            service.setRoleStatus(user, 2L, key, 0);
            service.setStatus(user, 2L, 0);
            assertThrows(BusinessException.class, () -> service.setRoleStatus(user, 2L, key, 1));
            service.setStatus(user, 2L, 1);
            service.setRoleStatus(user, 2L, key, 1);
            service.revoke(user, 2L, key);
            service.move(user, 2L, 1L);
            service.remove(user, 1L);
            assertEquals(1, members.byUser(user).size());
        }
    }
}
