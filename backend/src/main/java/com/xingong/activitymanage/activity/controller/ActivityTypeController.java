package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.ActivityTypeDTO;
import com.xingong.activitymanage.activity.dto.ActivityTypeQuery;
import com.xingong.activitymanage.activity.service.ActivityTypeService;
import com.xingong.activitymanage.activity.vo.ActivityTypeVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 活动类型管理接口
 */
@RestController
@RequestMapping("/api/activity/type")
public class ActivityTypeController {

    private final ActivityTypeService activityTypeService;

    public ActivityTypeController(ActivityTypeService activityTypeService) {
        this.activityTypeService = activityTypeService;
    }

    @GetMapping("/page")
    @RequiresRole(value = {Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    public Result<PageResult<ActivityTypeVO>> page(ActivityTypeQuery query) {
        return Result.success(activityTypeService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresRole(value = {Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT}, activityAdmin = true)
    public Result<ActivityTypeVO> getById(@PathVariable Long id) {
        return Result.success(activityTypeService.getById(id));
    }

    @PostMapping
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Long> add(@Valid @RequestBody ActivityTypeDTO dto) {
        return Result.success("新增成功", activityTypeService.add(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ActivityTypeDTO dto) {
        activityTypeService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> delete(@PathVariable Long id) {
        activityTypeService.delete(id);
        return Result.success();
    }
}
