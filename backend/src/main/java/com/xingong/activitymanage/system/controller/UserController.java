package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.AssignRoleDTO;
import com.xingong.activitymanage.system.dto.ResetPasswordDTO;
import com.xingong.activitymanage.system.dto.UserCreateDTO;
import com.xingong.activitymanage.system.dto.UserQuery;
import com.xingong.activitymanage.system.dto.UserStatusDTO;
import com.xingong.activitymanage.system.dto.UserUpdateDTO;
import com.xingong.activitymanage.system.service.UserService;
import com.xingong.activitymanage.system.vo.RoleVO;
import com.xingong.activitymanage.system.vo.UserVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 系统用户管理接口
 */
@RestController
@RequestMapping("/api/system/user")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/page")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<PageResult<UserVO>> page(UserQuery query) {
        return Result.success(userService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<UserVO> getById(@PathVariable Long id) {
        return Result.success(userService.getById(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> create(@Valid @RequestBody UserCreateDTO dto) {
        return Result.success("新增成功", userService.create(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody UserUpdateDTO dto) {
        userService.update(id, dto);
        return Result.success();
    }

    @PutMapping("/{id}/status")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody UserStatusDTO dto) {
        userService.updateStatus(id, dto);
        return Result.success();
    }

    @PutMapping("/{id}/password")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordDTO dto) {
        userService.resetPassword(id, dto);
        return Result.success();
    }

    @GetMapping("/{id}/roles")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<RoleVO>> getRoles(@PathVariable Long id) {
        return Result.success(userService.getRoles(id));
    }

    @PutMapping("/{id}/roles")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody AssignRoleDTO dto) {
        userService.assignRoles(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.success();
    }
}
