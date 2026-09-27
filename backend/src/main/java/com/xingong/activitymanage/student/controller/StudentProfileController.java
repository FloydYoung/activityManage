package com.xingong.activitymanage.student.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.student.service.StudentProfileService;
import com.xingong.activitymanage.student.vo.StudentProfileVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生画像接口（实时聚合，只能查看本人画像）
 */
@RestController
@RequestMapping("/api/student/profile")
public class StudentProfileController {

    private final StudentProfileService studentProfileService;

    public StudentProfileController(StudentProfileService studentProfileService) {
        this.studentProfileService = studentProfileService;
    }

    /** 查询本人画像；身份取自 JWT */
    @GetMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<StudentProfileVO> getMyProfile() {
        return Result.success(studentProfileService.getMyProfile());
    }
}
