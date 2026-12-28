package com.xingong.activitymanage.system.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.system.dto.OrganizationDTO;
import com.xingong.activitymanage.system.service.OrganizationService;
import com.xingong.activitymanage.system.vo.OrganizationVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/organization")
public class OrganizationController {
    private final OrganizationService service;

    public OrganizationController(OrganizationService service) {
        this.service = service;
    }

    @GetMapping("/tree")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<List<OrganizationVO>> tree() {
        return Result.success(service.tree());
    }

    @GetMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<OrganizationVO> detail(@PathVariable Long id) {
        return Result.success(service.detail(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> add(@Valid @RequestBody OrganizationDTO dto) {
        return Result.success("新增成功", service.add(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody OrganizationDTO dto) {
        service.update(id, dto);
        return Result.success();
    }

    public record StatusRequest(@NotNull @Min(0) @Max(1) Integer status) {}

    @PutMapping("/{id}/status")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> status(@PathVariable Long id, @Valid @RequestBody StatusRequest dto) {
        service.changeStatus(id, dto.status());
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return Result.success();
    }
}
