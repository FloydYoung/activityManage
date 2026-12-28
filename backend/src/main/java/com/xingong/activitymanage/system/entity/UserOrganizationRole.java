package com.xingong.activitymanage.system.entity;

import java.time.LocalDateTime;

public record UserOrganizationRole(Long id, Long userId, Long organizationId, Long roleId,
                                   Integer status, LocalDateTime createTime, LocalDateTime updateTime, LocalDateTime expiresAt) {
    @org.apache.ibatis.annotations.AutomapConstructor
    public UserOrganizationRole {}

    public UserOrganizationRole(Long id, Long userId, Long organizationId, Long roleId,
                                Integer status, LocalDateTime createTime, LocalDateTime updateTime) {
        this(id,userId,organizationId,roleId,status,createTime,updateTime,null);
    }
}
