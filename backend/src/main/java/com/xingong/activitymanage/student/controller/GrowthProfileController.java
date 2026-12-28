package com.xingong.activitymanage.student.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.student.service.GrowthProfileService;
import com.xingong.activitymanage.student.vo.GrowthProfileVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生校园综合发展画像接口。
 *
 * <p>只能查询当前登录学生；学生身份从 JWT 获取，接口不接收 studentId。</p>
 */
@RestController
@RequestMapping("/api/student/growth")
public class GrowthProfileController {

    private final GrowthProfileService growthProfileService;

    public GrowthProfileController(GrowthProfileService growthProfileService) {
        this.growthProfileService = growthProfileService;
    }

    /** 查询当前学生的成长画像；year 省略时使用当前自然年 */
    @GetMapping("/profile")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<GrowthProfileVO> getProfile(@RequestParam(required = false) Integer year) {
        return Result.success(growthProfileService.getProfile(year));
    }
}
