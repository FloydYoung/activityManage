package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.SysRole;
import com.xingong.activitymanage.system.vo.UserRoleVO;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.*;
import com.xingong.activitymanage.common.security.SecurityUtils;
import com.xingong.activitymanage.common.exception.BusinessException;

/**
 * 系统角色 Mapper
 */
@Mapper
public interface SysRoleMapper extends AssignmentAudit {
    @Select("""
        SELECT r.base_id id,r.role_code roleCode,r.role_name roleName,r.description,
               (SELECT COUNT(*) FROM global_builtin_assignment ur WHERE ur.role_id=r.id) users
        FROM builtin_global_role r WHERE r.role_code IN ('ADMIN','ACTIVITY_OWNER','STUDENT') ORDER BY r.id
        """)
    List<Map<String,Object>> systemCatalog();

    @Select("""
        SELECT r.base_id id,r.role_code roleCode,COUNT(DISTINCT u.id) users
        FROM builtin_org_role r LEFT JOIN org_builtin_assignment g ON g.role_id=r.id AND g.status=1
            AND (g.expires_at IS NULL OR g.expires_at>NOW())
        LEFT JOIN sys_user_organization m ON m.user_id=g.user_id AND m.organization_id=g.organization_id AND m.status=1
        LEFT JOIN organization o ON o.id=m.organization_id AND o.status=1
        LEFT JOIN sys_user u ON u.id=m.user_id AND u.status=1 AND o.id IS NOT NULL
        WHERE r.role_code IN ('ADMIN','FINANCE_APPROVER','FINANCE_MANAGER')
        GROUP BY r.id,r.base_id,r.role_code ORDER BY r.id
        """)
    List<Map<String,Object>> organizationCatalog();

    @Select("""
        SELECT h.created,h.operation,COALESCE(h.role_code,r.role_code) roleCode,COALESCE(h.snapshot->>'$.actor',u.real_name,u.username,h.operator_id) operatorName
        FROM role_assignment_history h LEFT JOIN builtin_global_role r ON r.id=h.directory_id
        LEFT JOIN sys_user u ON u.id=h.operator_id WHERE h.kind='GLOBAL' AND h.user_id=#{id} ORDER BY h.created DESC,h.id DESC
        """)
    List<Map<String,Object>> history(Long id);

    @Select("""
        SELECT u.id FROM builtin_global_role r JOIN global_builtin_assignment ur ON ur.role_id=r.id JOIN sys_user u ON u.id=ur.user_id
        WHERE r.role_code='ADMIN' AND u.status=1 AND NOT EXISTS (
          SELECT 1 FROM global_builtin_assignment s JOIN builtin_global_role sr ON sr.id=s.role_id WHERE s.user_id=u.id AND sr.role_code='STUDENT')
        ORDER BY u.id FOR UPDATE
        """)
    List<Long> lockAdministrators();

    default void protectAdministrator(Long userId) {
        var admins=lockAdministrators();
        if (admins.size()==1 && admins.contains(userId)) throw new BusinessException("必须保留最后一个有效平台管理员");
    }

    @Select("""
        SELECT EXISTS(SELECT 1 FROM activity WHERE creator_id=#{id} AND status NOT IN (5,6))
        OR EXISTS(SELECT 1 FROM activity_application WHERE creator_id=#{id} AND activity_id IS NULL
            AND application_status IN ('PENDING_APPROVAL','APPROVED'))
        """)
    boolean hasOwnerWork(Long id);

    default void log(Long user,Long role,Long actor,String action,String remark) {
        boolean grant="GRANT".equals(action);
        append(new Event(null,user,null,actor,action,grant?null:role,null,grant?role:null,null,
                null,null,null,null,remark));
    }

    @Select("""
        SELECT EXISTS(SELECT 1 FROM custom_assignment WHERE user_id=#{user} OR operator_id=#{user})
            OR EXISTS(SELECT 1 FROM role_assignment_history WHERE kind IN ('CUSTOM_GLOBAL','CUSTOM_ORG') AND operator_id=#{user})
        """)
    boolean hasAssignmentHistory(Long user);

    @Delete("DELETE FROM role_assignment WHERE kind='GLOBAL' AND user_id=#{user} AND directory_id=(SELECT id FROM builtin_global_role WHERE base_id=#{role})")
    int removeRole(Long user,Long role);

    default void addLogged(Long user, Long role) {
        addLogged(user,role,null);
    }

    default void addLogged(Long user, Long role,String remark) {
        insertUserRole(user,role);
        log(user,role,SecurityUtils.getUserId(),"GRANT",remark);
    }

    default void removeLogged(Long user,Long role) {
        log(user,role,SecurityUtils.getUserId(),"REVOKE",null);
        if(removeRole(user,role)!=1) throw new BusinessException("授权已变化，请刷新");
    }

    default void removeAllLogged(Long user) {
        for(var role:selectRolesByUserId(user)) removeLogged(user,role.getId());
    }


    /**
     * 根据用户ID查询角色列表
     */
    List<SysRole> selectRolesByUserId(Long userId);

    /**
     * 查询全部角色
     */
    List<SysRole> selectAll();

    /**
     * 批量查询多个用户的角色（用于装配用户列表）
     */
    List<UserRoleVO> selectRoleRefsByUserIds(@Param("userIds") List<Long> userIds);

    /**
     * 新增用户角色关联
     */
    int insertUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);

    /**
     * 删除某用户的全部角色关联
     */
    int deleteUserRoleByUserId(Long userId);
}
