package com.xingong.activitymanage.activity.controller;

import com.xingong.activitymanage.activity.dto.EvaluationCreateDTO;
import com.xingong.activitymanage.activity.dto.EvaluationQuery;
import com.xingong.activitymanage.activity.service.EvaluationService;
import com.xingong.activitymanage.activity.vo.EvaluationStatsVO;
import com.xingong.activitymanage.activity.vo.EvaluationVO;
import com.xingong.activitymanage.activity.vo.MyEvaluationVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.PageResult;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 活动评价接口
 */
@RestController
@RequestMapping("/api/activity/{activityId}/evaluation")
public class EvaluationController {

    private final EvaluationService evaluationService;

    public EvaluationController(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    /** 学生提交评价 */
    @PostMapping
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<Void> create(@PathVariable Long activityId, @Valid @RequestBody EvaluationCreateDTO dto) {
        evaluationService.create(activityId, dto);
        return Result.success();
    }

    /** 查询本人评价 */
    @GetMapping("/my")
    @RequiresRole(Constants.ROLE_STUDENT)
    public Result<MyEvaluationVO> getMy(@PathVariable Long activityId) {
        return Result.success(evaluationService.getMy(activityId));
    }

    /** 评价统计（管理员/活动负责人）：评价人数、综合平均分、1~5 分分布 */
    @GetMapping("/stats")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<EvaluationStatsVO> stats(@PathVariable Long activityId) {
        return Result.success(evaluationService.stats(activityId));
    }

    /** 评价列表分页查询（管理员/活动负责人） */
    @GetMapping("/page")
    @RequiresRole(value={Constants.ROLE_ACTIVITY_OWNER},activityAdmin=true)
    public Result<PageResult<EvaluationVO>> page(@PathVariable Long activityId, EvaluationQuery query) {
        query.setActivityId(activityId);
        return Result.success(evaluationService.page(query));
    }
}
