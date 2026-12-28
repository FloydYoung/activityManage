package com.xingong.activitymanage.ai.controller;

import com.xingong.activitymanage.common.annotation.RequiresPermission;
import com.xingong.activitymanage.common.security.DynamicAccess;
import com.xingong.activitymanage.activity.dto.ActivityFeedbackAnalysisRequest;
import com.xingong.activitymanage.ai.dto.AiActivityPlanRequest;
import com.xingong.activitymanage.ai.dto.AiStructuredRequest;
import com.xingong.activitymanage.ai.dto.AiTextRequest;
import com.xingong.activitymanage.ai.dto.ActivityInterestTagRequest;
import com.xingong.activitymanage.ai.service.ActivityFeedbackAnalysisService;
import com.xingong.activitymanage.ai.service.ActivityInterestTagService;
import com.xingong.activitymanage.ai.service.AiServiceClient;
import com.xingong.activitymanage.ai.vo.ActivityFeedbackAnalysisResultVO;
import com.xingong.activitymanage.ai.vo.ActivityInterestTagResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityPlanResultVO;
import com.xingong.activitymanage.ai.vo.AiStructuredResultVO;
import com.xingong.activitymanage.ai.vo.AiTextResultVO;
import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.result.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 服务网关接口。
 *
 * <p>前端只调用 Spring Boot，不直接访问 Python AI 服务；AI 服务地址与 Token
 * 均不出现在响应或前端代码中。连通性测试接口仅 ADMIN；活动策划助手面向
 * ADMIN 与 ACTIVITY_OWNER，学生不可调用。</p>
 */
@RestController
@RequestMapping("/api/ai")
public class AiGatewayController {

    private final AiServiceClient aiServiceClient;
    private final ActivityInterestTagService activityInterestTagService;
    private final ActivityFeedbackAnalysisService activityFeedbackAnalysisService;

    public AiGatewayController(AiServiceClient aiServiceClient,
                               ActivityInterestTagService activityInterestTagService,
                               ActivityFeedbackAnalysisService activityFeedbackAnalysisService) {
        this.aiServiceClient = aiServiceClient;
        this.activityInterestTagService = activityInterestTagService;
        this.activityFeedbackAnalysisService = activityFeedbackAnalysisService;
    }

    @PostMapping("/test-generation")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<AiTextResultVO> testGeneration(@Valid @RequestBody AiTextRequest request) {
        return Result.success(aiServiceClient.generateText(request.getPrompt()));
    }

    @PostMapping("/test-structured-generation")
    @RequiresRole(Constants.ROLE_ADMIN)
    public Result<AiStructuredResultVO> testStructuredGeneration(
            @Valid @RequestBody AiStructuredRequest request) {
        return Result.success(aiServiceClient.generateStructured(request.getTopic()));
    }

    /**
     * AI 活动策划助手：只生成建议，不自动创建、审核或发布活动。
     * 活动负责人是策划的直接使用者，因此与 ADMIN 共用此接口；学生不开放。
     */
    @PostMapping("/activity-plan")
    @RequiresPermission("planner:view")
    @RequiresRole({Constants.ROLE_ACTIVITY_OWNER})
    public Result<AiActivityPlanResultVO> generateActivityPlan(
            @Valid @RequestBody AiActivityPlanRequest request) {
        return Result.success(aiServiceClient.generateActivityPlan(request));
    }

    /**
     * AI 活动兴趣标签建议：只返回候选标签，不创建公共标签或活动关联。
     * 活动负责人与管理员可用，学生不可用。
     */
    @PostMapping("/activity-interest-tags")
    @RequiresPermission("planner:view")
    @RequiresRole(value=Constants.ROLE_ACTIVITY_OWNER,activityAdmin=true)
    public Result<ActivityInterestTagResultVO> generateActivityInterestTags(
            @Valid @RequestBody ActivityInterestTagRequest request) {
        return Result.success(activityInterestTagService.generate(request));
    }

    /**
     * AI 活动反馈分析：管理员可分析全部活动，负责人仅可分析本人活动。
     * 评价数据由后端查询并匿名化，客户端只传活动 ID。
     */
    @PostMapping("/activity-feedback-analysis")
    @RequiresPermission("feedback:analyze")
    @RequiresRole(value=Constants.ROLE_ACTIVITY_OWNER,activityAdmin=true)
    public Result<ActivityFeedbackAnalysisResultVO> analyzeActivityFeedback(
            @Valid @RequestBody ActivityFeedbackAnalysisRequest request) {
        return Result.success(activityFeedbackAnalysisService.analyze(request.getActivityId()));
    }
}
