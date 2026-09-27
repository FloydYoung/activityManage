package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.ActivityAuditDTO;
import com.xingong.activitymanage.activity.dto.ActivityCancelDTO;
import com.xingong.activitymanage.activity.dto.ActivityConditionDTO;
import com.xingong.activitymanage.activity.dto.ActivityCreateDTO;
import com.xingong.activitymanage.activity.dto.ActivityQuery;
import com.xingong.activitymanage.activity.dto.ActivityUpdateDTO;
import com.xingong.activitymanage.activity.service.ActivityService;
import com.xingong.activitymanage.activity.vo.ActivityConditionOptionVO;
import com.xingong.activitymanage.activity.vo.ActivityConditionVO;
import com.xingong.activitymanage.activity.vo.ActivityDetailVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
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
 * 活动基础管理接口
 */
@RestController
@RequestMapping("/api/activity")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @PostMapping
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Long> create(@Valid @RequestBody ActivityCreateDTO dto) {
        return Result.success("新增成功", activityService.create(dto));
    }

    @PutMapping("/{id}")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> update(@PathVariable Long id, @RequestBody ActivityUpdateDTO dto) {
        activityService.update(id, dto);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> delete(@PathVariable Long id) {
        activityService.delete(id);
        return Result.success();
    }

    @GetMapping("/page")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT})
    public Result<PageResult<ActivityVO>> page(ActivityQuery query) {
        return Result.success(activityService.page(query));
    }

    @GetMapping("/{id}")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT})
    public Result<ActivityDetailVO> getDetail(@PathVariable Long id) {
        return Result.success(activityService.getDetail(id));
    }

    @GetMapping("/{id}/conditions")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER, Constants.ROLE_STUDENT})
    public Result<ActivityConditionVO> getConditions(@PathVariable Long id) {
        return Result.success(activityService.getConditions(id));
    }

    /**
     * 条件配置页所需的专业/年级/班级/技能字典。
     * 组织管理接口仍是 ADMIN-only，此处仅下发配置条件所需的选项数据，
     * 使负责人能够打开自己的活动条件配置页。
     */
    @GetMapping("/condition/options")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<ActivityConditionOptionVO> conditionOptions() {
        return Result.success(activityService.getConditionOptions());
    }

    @PutMapping("/{id}/conditions")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> saveConditions(@PathVariable Long id, @RequestBody ActivityConditionDTO dto) {
        activityService.saveConditions(id, dto);
        return Result.success();
    }

    @PostMapping("/{id}/submit")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> submit(@PathVariable Long id) {
        activityService.submit(id);
        return Result.success();
    }

    @PostMapping("/{id}/audit")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<Void> audit(@PathVariable Long id, @Valid @RequestBody ActivityAuditDTO dto) {
        activityService.audit(id, dto);
        return Result.success();
    }

    @PostMapping("/{id}/cancel")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<Void> cancel(@PathVariable Long id, @Valid @RequestBody ActivityCancelDTO dto) {
        activityService.cancel(id, dto);
        return Result.success();
    }
}
