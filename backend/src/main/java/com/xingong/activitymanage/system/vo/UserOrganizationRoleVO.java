package com.xingong.activitymanage.system.vo;

public record UserOrganizationRoleVO(Long id, Long userId, String username, String realName,
                                     Long organizationId, String orgName, String orgCode, Long roleId,
                                     String roleCode, String roleName, Integer status, java.time.LocalDateTime expiresAt, String validity) {}
