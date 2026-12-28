package com.xingong.activitymanage.activity.application;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record ApprovalRule(Long id,@NotBlank @Size(max=100) String name,
        @NotNull @Pattern(regexp="SCHOOL|COLLEGE|DEPARTMENT|FUNCTIONAL_DEPARTMENT") String type,
        Long organizationId,
        Long activityTypeId,
        @JsonFormat(shape=JsonFormat.Shape.STRING) @NotNull @PositiveOrZero @Digits(integer=16,fraction=2) BigDecimal min,
        @JsonFormat(shape=JsonFormat.Shape.STRING) @Positive @Digits(integer=16,fraction=2) BigDecimal max,
        int priority,boolean enabled,boolean allowWithdraw,boolean allowGlobal,
        @NotEmpty @Size(max=20) List<@NotNull @Valid Step> steps) {
    public record Step(@NotBlank @Size(max=100) String name,
            @NotNull @Pattern(regexp="SCHOOL|COLLEGE|DEPARTMENT|FUNCTIONAL_DEPARTMENT") String type, Long organizationId) {}
}
