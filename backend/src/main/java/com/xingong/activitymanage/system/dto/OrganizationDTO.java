package com.xingong.activitymanage.system.dto;

import jakarta.validation.constraints.*;

public record OrganizationDTO(
        Long parentId,
        @NotBlank @Size(max = 64) String orgCode,
        @NotBlank @Size(max = 100) String orgName,
        @NotBlank @Pattern(regexp = "SCHOOL|COLLEGE|DEPARTMENT|FUNCTIONAL_DEPARTMENT") String orgType,
        Integer sortOrder,
        @Min(0) @Max(1) Integer status,
        @Size(max = 500) String remark
) {}
