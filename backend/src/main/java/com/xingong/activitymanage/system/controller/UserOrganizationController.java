package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.UserOrganizationDTO;
import com.xingong.activitymanage.system.dto.UserOrganizationRoleDTO;
import com.xingong.activitymanage.system.service.UserOrganizationService;
import com.xingong.activitymanage.system.vo.UserOrganizationOverviewVO;
import com.xingong.activitymanage.system.vo.UserOrganizationRoleVO;
import com.xingong.activitymanage.system.vo.UserOrganizationVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/system/user-organizations")
public class UserOrganizationController {
    private final UserOrganizationService service;

    public UserOrganizationController(UserOrganizationService service) {
        this.service = service;
    }

    public record StatusRequest(@NotNull @Min(0) @Max(1) Integer status) {}

    @GetMapping("/users/{userId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<UserOrganizationOverviewVO> overview(@PathVariable Long userId) {
        return Result.success(service.overview(userId));
    }

    @GetMapping("/users/{userId}/roles")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<UserOrganizationRoleVO>> userRoles(@PathVariable Long userId) {
        return Result.success(service.userRoles(userId));
    }

    @GetMapping("/organizations/{orgId}/users")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<UserOrganizationVO>> users(@PathVariable Long orgId) {
        return Result.success(service.users(orgId));
    }

    @GetMapping("/organizations/{orgId}/roles")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<UserOrganizationRoleVO>> roles(@PathVariable Long orgId) {
        return Result.success(service.roles(orgId));
    }

    @PostMapping("/users/{userId}/memberships")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> add(@PathVariable Long userId,
            @Valid @RequestBody UserOrganizationDTO dto) {
        service.add(userId, dto.organizationId());
        return Result.success();
    }

    @PutMapping("/users/{userId}/memberships/{orgId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> move(@PathVariable Long userId,
            @PathVariable Long orgId,
            @Valid @RequestBody UserOrganizationDTO dto) {
        service.move(userId, orgId, dto.organizationId());
        return Result.success();
    }

    @PutMapping("/users/{userId}/memberships/{orgId}/primary")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> setPrimary(@PathVariable Long userId,
            @PathVariable Long orgId) {
        service.setPrimary(userId, orgId);
        return Result.success();
    }

    @PutMapping("/users/{userId}/memberships/{orgId}/status")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> setStatus(@PathVariable Long userId,
            @PathVariable Long orgId,
            @Valid @RequestBody StatusRequest dto) {
        service.setStatus(userId, orgId, dto.status());
        return Result.success();
    }

    @DeleteMapping("/users/{userId}/memberships/{orgId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> remove(@PathVariable Long userId,
            @PathVariable Long orgId) {
        service.remove(userId, orgId);
        return Result.success();
    }

    @PostMapping("/users/{userId}/memberships/{orgId}/roles")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> grant(@PathVariable Long userId,
            @PathVariable Long orgId,
            @Valid @RequestBody UserOrganizationRoleDTO dto) {
        service.grant(userId, orgId, dto.roleId(), dto.expiresAt());
        return Result.success();
    }

    @PutMapping("/users/{userId}/memberships/{orgId}/roles/{grantId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> changeRole(@PathVariable Long userId,
            @PathVariable Long orgId,
            @PathVariable Long grantId,
            @Valid @RequestBody UserOrganizationRoleDTO dto) {
        service.changeRole(userId, orgId, grantId, dto.roleId(), dto.expiresAt(), dto.updateExpiry());
        return Result.success();
    }

    @PutMapping("/users/{userId}/memberships/{orgId}/roles/{grantId}/status")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> setRoleStatus(@PathVariable Long userId,
            @PathVariable Long orgId,
            @PathVariable Long grantId,
            @Valid @RequestBody StatusRequest dto) {
        service.setRoleStatus(userId, orgId, grantId, dto.status());
        return Result.success();
    }

    @DeleteMapping("/users/{userId}/memberships/{orgId}/roles/{grantId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> revoke(@PathVariable Long userId,
            @PathVariable Long orgId,
            @PathVariable Long grantId) {
        service.revoke(userId, orgId, grantId);
        return Result.success();
    }
}
