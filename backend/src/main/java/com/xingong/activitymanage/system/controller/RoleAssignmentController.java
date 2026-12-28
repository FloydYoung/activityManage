package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.RoleAssignmentQuery;
import com.xingong.activitymanage.system.dto.RoleAssignmentRequest;
import com.xingong.activitymanage.system.service.RoleAssignmentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/system/role-assignments")
public class RoleAssignmentController {
    private final RoleAssignmentService service;

    public RoleAssignmentController(RoleAssignmentService service) {
        this.service=service;
    }

    @GetMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> list(@ModelAttribute RoleAssignmentQuery q) {
        return Result.success(service.page(q,RoleAssignmentService.Page.ASSIGNMENTS));
    }

    @GetMapping("/users")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> users(@ModelAttribute RoleAssignmentQuery q) {
        return Result.success(service.page(q,RoleAssignmentService.Page.USERS));
    }

    @GetMapping("/history")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> history(@ModelAttribute RoleAssignmentQuery q) {
        return Result.success(service.page(q,RoleAssignmentService.Page.HISTORY));
    }

    @GetMapping("/impact/{directoryId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> impact(@PathVariable long directoryId) {
        return Result.success(service.impact(directoryId));
    }

    @GetMapping("/mine")
    public Result<?> mine(@ModelAttribute RoleAssignmentQuery q) {
        return Result.success(service.mine(q));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> grant(@Valid @RequestBody RoleAssignmentRequest request) {
        return Result.success(service.grant(request));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> change(@PathVariable long id,@Valid @RequestBody RoleAssignmentRequest.Change request) {
        return Result.success(service.change(id,request));
    }
}
