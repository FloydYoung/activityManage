package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UserOrganizationDTO(@NotNull @Positive Long organizationId) {}
