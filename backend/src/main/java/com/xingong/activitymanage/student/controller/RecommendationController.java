package com.xingong.activitymanage.student.controller;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.dto.PageQuery;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import com.xingong.activitymanage.student.service.RecommendationService;
import com.xingong.activitymanage.student.vo.RecommendationVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个性化推荐接口（仅学生本人）
 */
@RestController
@RequestMapping("/api/student/activity")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    /** 推荐活动分页（按评分降序，附带可读推荐理由） */
    @GetMapping("/recommend")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<PageResult<RecommendationVO>> recommend(PageQuery query) {
        return Result.success(recommendationService.recommend(query));
    }
}
