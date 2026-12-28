package com.xingong.activitymanage.system.service;

import com.xingong.activitymanage.system.vo.UserOrganizationOverviewVO;
import com.xingong.activitymanage.system.vo.UserOrganizationRoleVO;
import com.xingong.activitymanage.system.vo.UserOrganizationVO;
import java.util.List;

public interface UserOrganizationService {
    UserOrganizationOverviewVO overview(Long userId);
    List<UserOrganizationRoleVO> userRoles(Long userId);
    List<UserOrganizationVO> users(Long orgId);
    List<UserOrganizationRoleVO> roles(Long orgId);
    void add(Long userId, Long orgId);
    void move(Long userId, Long orgId, Long targetId);
    void setPrimary(Long userId, Long orgId);
    void setStatus(Long userId, Long orgId, int status);
    void remove(Long userId, Long orgId);
    void grant(Long userId, Long orgId, Long roleId);
    void grant(Long userId, Long orgId, Long roleId, java.time.LocalDateTime expiresAt, String remark);
    void changeRole(Long userId, Long orgId, Long grantId, Long roleId);
    void grant(Long userId, Long orgId, Long roleId, java.time.LocalDateTime expiresAt);
    void changeRole(Long userId, Long orgId, Long grantId, Long roleId, java.time.LocalDateTime expiresAt, boolean updateExpiry);
    void setRoleStatus(Long userId, Long orgId, Long grantId, int status);
    void revoke(Long userId, Long orgId, Long grantId);
}
