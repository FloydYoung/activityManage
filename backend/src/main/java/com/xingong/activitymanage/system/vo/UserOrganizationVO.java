package com.xingong.activitymanage.system.vo;

public record UserOrganizationVO(Long userId, String username, String realName,
                                 Long organizationId, String orgName, String orgCode, String orgType,
                                 Integer organizationStatus, Integer isPrimary, Integer status,
                                 String source) {}
