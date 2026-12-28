package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.service.RoleService;
import com.xingong.activitymanage.system.vo.RoleVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.web.bind.annotation.*;
import com.xingong.activitymanage.system.service.RoleDirectory;

/**
 * 角色查询接口
 */
@RestController
@RequestMapping("/api/system/role")
public class RoleController {

    private final RoleService roleService;

    private final RoleDirectory directory;
    public RoleController(RoleService roleService,RoleDirectory directory) {
        this.directory=directory;
        this.roleService = roleService;
    }

    @GetMapping("/catalog")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> catalog(@org.springframework.web.bind.annotation.RequestParam(defaultValue="false") boolean organization) {
        return Result.success(directory.list(organization));
    }

    @GetMapping("/history/{userId}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> history(@org.springframework.web.bind.annotation.PathVariable Long userId) {
        return Result.success(roleService.history(userId));
    }

    @GetMapping("/list")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<RoleVO>> list() {
        return Result.success(roleService.listAll());
    }
    @GetMapping("/catalog/{id}/users")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> users(@PathVariable long id){return Result.success(directory.users(id));}

    @GetMapping("/catalog/{id}/changes")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> changes(@PathVariable long id){return Result.success(directory.history(id));}

    @PostMapping("/catalog")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> create(@RequestBody RoleDirectory.Form form) throws Exception {
        return Result.success(directory.save(null,form,false));
    }

    @PutMapping("/catalog/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> edit(@PathVariable long id,@RequestBody RoleDirectory.Form form) throws Exception {
        return Result.success(directory.save(id,form,false));
    }

    @DeleteMapping("/catalog/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> delete(@PathVariable long id,@RequestBody RoleDirectory.Form form) throws Exception {
        return Result.success(directory.save(id,form,true));
    }

    @GetMapping("/permissions")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> dictionary(){return Result.success(directory.permissions(null));}

    @GetMapping("/catalog/{id}/permissions")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> permissions(@PathVariable long id){return Result.success(directory.permissions(id));}

    @PutMapping("/catalog/{id}/permissions")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> configure(@PathVariable long id,@RequestBody RoleDirectory.PermissionForm form) throws Exception {
        return Result.success(directory.configure(id,form));
    }

    @GetMapping("/catalog/{id}/permissions/history")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<?> permissionChanges(@PathVariable long id,@RequestParam(defaultValue="1") int page){
        return Result.success(directory.permissionChanges(id,page));
    }
}
