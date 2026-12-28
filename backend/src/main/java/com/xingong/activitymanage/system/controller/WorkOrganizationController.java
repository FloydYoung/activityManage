package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.UserOrganizationDTO;
import com.xingong.activitymanage.system.service.AuthService;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import com.xingong.activitymanage.system.vo.OrganizationContext.ScopeOrganization;
import com.xingong.activitymanage.system.vo.UserInfoVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class WorkOrganizationController {
    private final AuthService auth;
    private final OrganizationPermissionService permissions;

    public WorkOrganizationController(AuthService auth, OrganizationPermissionService permissions) {
        this.auth = auth;
        this.permissions = permissions;
    }

    @PutMapping("/workspace/{workspace}")
    public Result<UserInfoVO> switchWorkspace(@PathVariable String workspace) {
        return Result.success(auth.switchWorkspace(workspace));
    }

    @PutMapping("/current-organization")
    public Result<UserInfoVO> switchOrganization(@Valid @RequestBody UserOrganizationDTO dto) {
        return Result.success(auth.switchOrganization(dto.organizationId()));
    }

    /** 只读查看本次认证允许管理的组织，不接受客户端指定范围。 */
    @GetMapping("/organization-scope")
    public Result<List<ScopeOrganization>> scope() {
        return Result.success(permissions.manageableOrganizations());
    }
}
