package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.RegistrationQuery;
import com.xingong.activitymanage.activity.service.RegistrationService;
import com.xingong.activitymanage.activity.vo.ConflictCheckVO;
import com.xingong.activitymanage.activity.vo.MyRegistrationVO;
import com.xingong.activitymanage.activity.vo.RegistrationVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 活动报名接口
 */
@RestController
@RequestMapping("/api/activity/{activityId}/registration")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    /** 学生报名 */
    @PostMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> register(@PathVariable Long activityId) {
        registrationService.register(activityId);
        return Result.success();
    }

    /** 取消报名 */
    @DeleteMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> cancel(@PathVariable Long activityId) {
        registrationService.cancel(activityId);
        return Result.success();
    }

    /** 查询当前学生的报名状态 */
    @GetMapping("/my")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<MyRegistrationVO> getMy(@PathVariable Long activityId) {
        return Result.success(registrationService.getMy(activityId));
    }

    /** 报名前时间冲突预检（课表课程 + 已报名活动，当前学生） */
    @GetMapping("/conflict")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<ConflictCheckVO> checkConflict(@PathVariable Long activityId) {
        return Result.success(registrationService.checkConflict(activityId));
    }

    /** 报名名单分页查询（管理员/活动负责人） */
    @GetMapping("/page")
    @RequiresRole({Constants.ROLE_ADMIN, Constants.ROLE_ACTIVITY_OWNER})
    public Result<PageResult<RegistrationVO>> page(@PathVariable Long activityId, RegistrationQuery query) {
        query.setActivityId(activityId);
        return Result.success(registrationService.page(query));
    }
}
