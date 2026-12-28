package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.UserOrganizationRole;
import com.xingong.activitymanage.system.vo.UserOrganizationRoleVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface UserOrganizationRoleMapper extends AssignmentAudit {
    List<UserOrganizationRoleVO> byUser(Long userId);
    List<UserOrganizationRoleVO> byOrganization(Long organizationId);
    List<UserOrganizationRole> lockGrants(@Param("userId") Long userId, @Param("organizationId") Long orgId);
    default void recordChange(Long org, Long user, Long actor, Long before, Integer oldStatus, Long after, Integer newStatus,
                      java.time.LocalDateTime oldExpiry, java.time.LocalDateTime newExpiry, String remark) {
        String action=after==null?"REVOKE":before==null?"GRANT":
            !java.util.Objects.equals(oldStatus,newStatus)?(newStatus==1?"RESTORE":"DISABLE"):"EDIT";
        append(new Event(null,user,org,actor,action,before,oldStatus,after,newStatus,
                oldExpiry,newExpiry,null,null,remark));
    }
    void insert(UserOrganizationRole grant);
    int update(UserOrganizationRole grant);
    int revoke(UserOrganizationRole grant);
}
