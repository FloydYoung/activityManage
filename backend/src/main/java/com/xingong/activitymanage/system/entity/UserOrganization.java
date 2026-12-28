package com.xingong.activitymanage.system.entity;

import java.time.LocalDateTime;

public record UserOrganization(Long id, Long userId, Long organizationId, Integer isPrimary,
                               Integer status, LocalDateTime createTime, LocalDateTime updateTime) {}
