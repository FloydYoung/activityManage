package com.xingong.activitymanage.system.dto;

import java.time.LocalDateTime;
import java.util.List;
import jakarta.validation.constraints.*;

public record RoleAssignmentRequest(
        @NotNull @Pattern(regexp="GLOBAL|ORGANIZATION") String scope,
        @NotEmpty @Size(max=100) List<@NotNull @Positive Long> userIds,
        @NotEmpty @Size(max=100) List<@NotNull @Positive Long> directoryIds,
        @Positive Long organizationId, String dataScope,
        LocalDateTime startsAt, LocalDateTime endsAt, @Size(max=200) String remark) {

    public record Change(@NotNull @Positive Integer version,
                         @NotNull @Pattern(regexp="EDIT|DISABLE|RESTORE|REVOKE") String operation,
                         String dataScope, LocalDateTime startsAt, LocalDateTime endsAt, @Size(max=200) String remark) {}
}
