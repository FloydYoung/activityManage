package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.service.*;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.security.*;
import com.xingong.activitymanage.system.mapper.OrganizationPermissionMapper;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DynamicScopeChecks {
    static void verify(JdbcTemplate db,SqlSessionTemplate session,long uid,long school,long dept,long g,long o,LoginUser admin) throws Exception {
        var named=new NamedParameterJdbcTemplate(db);
        var mapper=session.getMapper(OrganizationPermissionMapper.class);
        var dyn=new DynamicPermissionService(named,mapper);
        var org=new OrganizationPermissionService(mapper);
        var ctx=SecurityContextHolder.getContext();
        var old=ctx.getAuthentication();
        var user=new LoginUser();
        user.setRoles(List.of());user.setUserId(uid);
        var sp=db.getDataSource().getConnection();
        try {
            var save=sp.setSavepoint();
            ctx.setAuthentication(new UsernamePasswordAuthenticationToken(user,null,List.of()));
            db.update("INSERT INTO directory_permission SELECT ?,code FROM function_permission WHERE scope IN ('BOTH','ORGANIZATION') AND configurable=1",o);
            db.update("INSERT INTO directory_permission VALUES (?,'activity:view'),(?,'activity:update')",g,g);
            user.dynamic=dyn.select(dyn.load(user),school);
            user.setCurrentOrganizationId(school);
            WorkspacePolicy.apply(user,org.resolve(user),DynamicAccess.ORG,true);
            assertTrue(user.effectiveRoles().isEmpty());
            assertTrue(user.dynamic.all("activity:view","quality:view"));
            assertFalse(user.dynamic.any("finance:approve","activity:audit","system:user:view"));
            var query=new ScopedActivityQueries(named);
            var api=new ScopedBusinessController(named,query);
            assertTrue(query.page(new ActivityQuery()).getTotal()>0);
            long id=db.queryForObject("SELECT MIN(activity_id) FROM activity_organization WHERE organization_role='HOST' AND organization_id<>?",Long.class,dept);
            query.detail(id);
            // 只读范围为学校及下级，另一个同组织角色仅能编辑本人活动。
            long narrow=db.queryForObject("SELECT MAX(id) FROM role_directory",Long.class)+1;
            db.update("""
                INSERT INTO role_directory(id,scope,code,name,types,max_data_scope)
                SELECT ?,scope,CONCAT('N',code),CONCAT('N',name),types,'SELF' FROM role_directory WHERE id=?
                """,narrow,o);
            db.update("""
                INSERT INTO role_assignment(kind,directory_id,user_id,organization_id,membership_id,data_scope,starts_at,operator_id)
                SELECT 'CUSTOM_ORG',?,user_id,organization_id,membership_id,'SELF',starts_at,operator_id FROM custom_assignment
                WHERE directory_id=? AND organization_id=?
                """,narrow,o,school);
            db.update("INSERT INTO directory_permission VALUES (?,'activity:view'),(?,'activity:update')",narrow,narrow);
            db.update("DELETE FROM directory_permission WHERE directory_id=? AND permission_code='activity:update'",o);
            user.dynamic=dyn.select(dyn.load(user),school);
            assertTrue(user.dynamic.has("activity:update"));
            assertThrows(BusinessException.class,()->query.require("activity:update",id));
            query.detail(id);
            db.update("UPDATE role_directory SET enabled=0 WHERE id=?",narrow);
            db.update("INSERT INTO directory_permission VALUES (?,'activity:update')",o);
            api.statistics();api.organizations();api.home();api.applications(1,null,"");api.history(1);
            api.feedback(id);api.lifecycle(id);api.attendance(id,1);api.registration(id,1);api.operations(id);
            api.execution(id);api.amendments(id);api.venues();api.calendar(1);api.bookings(1);
            var quality=new QualityController(named,org).query(null,null,null,null,id,null,1);
            assertFalse(quality.getData().toString().contains("approved="));
            db.update("DELETE FROM directory_permission WHERE directory_id=? AND permission_code='activity:view'",o);
            user.dynamic=dyn.load(user);
            assertFalse(user.dynamic.has("activity:update"));
            db.update("INSERT INTO directory_permission VALUES (?,'activity:view')",o);
            user.dynamic=dyn.select(dyn.load(user),dept);
            user.setCurrentOrganizationId(dept);
            WorkspacePolicy.apply(user,org.resolve(user),DynamicAccess.ORG,true);
            assertThrows(BusinessException.class,()->query.detail(id));
            WorkspacePolicy.apply(user,org.resolve(user),DynamicAccess.GLOBAL,true);
            assertFalse(user.dynamic.has("statistics:view"));
            assertTrue(user.dynamic.has("activity:update"));
            db.update("UPDATE role_directory SET enabled=0 WHERE id=?",g);
            assertFalse(dyn.load(user).assigned(null));
            db.update("UPDATE custom_assignment SET starts_at=NOW()-INTERVAL 2 DAY,ends_at=NOW() WHERE directory_id=? AND organization_id=?",o,dept);
            assertFalse(dyn.load(user).assigned(dept));
            db.update("UPDATE custom_assignment SET revoked_at=NOW() WHERE directory_id=? AND organization_id=?",o,school);
            assertFalse(dyn.load(user).assigned(school));
            sp.rollback(save);
        }finally{ctx.setAuthentication(old);}
    }
}
