package com.xingong.activitymanage.system.mapper;

import com.xingong.activitymanage.system.entity.UserOrganization;
import com.xingong.activitymanage.system.vo.UserOrganizationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface UserOrganizationMapper {
    @org.apache.ibatis.annotations.Select("""
        SELECT EXISTS(SELECT 1 FROM custom_assignment WHERE membership_id=#{membership}
            AND revoked_at IS NULL AND (ends_at IS NULL OR ends_at>NOW()))
        """)
    boolean hasCustomAssignments(Long membership);
    Long lockUser(Long userId);
    boolean isStudent(Long userId);
    Integer lockOrgStatus(Long organizationId);
    List<UserOrganization> lockMemberships(Long userId);
    List<UserOrganizationVO> byUser(Long userId);
    List<UserOrganizationVO> byOrganization(Long organizationId);
    void insert(UserOrganization member);
    int update(UserOrganization member);
    void clearPrimary(Long userId);
    int remove(@Param("userId") Long userId, @Param("organizationId") Long organizationId);
}
