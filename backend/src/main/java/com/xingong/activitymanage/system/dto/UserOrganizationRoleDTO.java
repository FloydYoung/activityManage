package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UserOrganizationRoleDTO(@NotNull @Positive Long roleId,
        java.time.LocalDateTime expiresAt, boolean updateExpiry) {}
