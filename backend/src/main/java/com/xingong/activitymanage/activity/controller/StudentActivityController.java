package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.StudentActivityQuery;
import com.xingong.activitymanage.activity.service.StudentActivityService;
import com.xingong.activitymanage.activity.vo.StudentActivityVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生历史活动记录接口
 */
@RestController
@RequestMapping("/api/student/activity")
public class StudentActivityController {

    private final StudentActivityService studentActivityService;

    public StudentActivityController(StudentActivityService studentActivityService) {
        this.studentActivityService = studentActivityService;
    }

    /** 查询当前学生的历史活动记录 */
    @GetMapping("/page")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<PageResult<StudentActivityVO>> page(StudentActivityQuery query) {
        return Result.success(studentActivityService.page(query));
    }
}
