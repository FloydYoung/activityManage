package com.xingong.activitymanage.ai.service;

import com.xingong.activitymanage.activity.entity.Evaluation;
import com.xingong.activitymanage.activity.mapper.ActivityMapper;
import com.xingong.activitymanage.activity.mapper.EvaluationMapper;
import com.xingong.activitymanage.activity.vo.ActivityFeedbackStatisticsVO;
import com.xingong.activitymanage.activity.vo.ActivityVO;
import com.xingong.activitymanage.activity.vo.EvaluationRatingDistributionVO;
import com.xingong.activitymanage.ai.dto.AiActivityFeedbackRequest;
import com.xingong.activitymanage.ai.dto.AiFeedbackRatingDistribution;
import com.xingong.activitymanage.ai.vo.ActivityFeedbackAnalysisResultVO;
import com.xingong.activitymanage.ai.vo.AiActivityFeedbackResultVO;
import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.exception.BusinessException;
import com.xingong.activitymanage.common.result.ResultCode;
import com.xingong.activitymanage.common.security.SecurityUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * AI 活动反馈分析：后端汇总有效评价、匿名化文字，再调用现有 AI 服务。
 *
 * <p>不写数据库、不缓存分析结果；每次请求以当前有效评价为准。</p>
 */
@Service
public class ActivityFeedbackAnalysisService {

    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)\\d{17}[\\dXx](?!\\d)");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern ACCOUNT_WITH_LABEL = Pattern.compile(
            "(?:学号|手机号|电话|账号|QQ|微信)[：:\\s]*[A-Za-z0-9_-]{3,}");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<!\\d)\\d{8,15}(?!\\d)");

    private final ActivityMapper activityMapper;
    private final EvaluationMapper evaluationMapper;
    private final AiServiceClient aiServiceClient;

    public ActivityFeedbackAnalysisService(ActivityMapper activityMapper,
                                           EvaluationMapper evaluationMapper,
                                           AiServiceClient aiServiceClient) {
        this.activityMapper = activityMapper;
        this.evaluationMapper = evaluationMapper;
        this.aiServiceClient = aiServiceClient;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.fund.ExecutionService execution;

    public ActivityFeedbackAnalysisResultVO analyze(Long activityId) {
        ActivityVO activity = activityMapper.selectActivityVOById(activityId);
        if (activity == null) {
            throw new BusinessException("活动不存在");
        }
        requireManagePermission(activity);

        List<Evaluation> evaluations = evaluationMapper.selectValidEvaluationsForAnalysis(activityId);
        if (evaluations == null || evaluations.isEmpty()) {
            throw new BusinessException("该活动暂无有效评价，无法进行 AI 反馈分析");
        }

        ActivityFeedbackStatisticsVO statistics = buildStatistics(evaluations);
        if (statistics.getTotalEvaluations() == 0) {
            throw new BusinessException("该活动暂无有效评分评价，无法进行 AI 反馈分析");
        }
        List<String> feedbackTexts = new ArrayList<>();
        for (Evaluation evaluation : evaluations) {
            String content = evaluation.getContent();
            if (content == null || content.isBlank()) {
                continue;
            }
            String anonymous = anonymizeText(content);
            if (!anonymous.isBlank()) {
                feedbackTexts.add(anonymous);
            }
        }
        statistics.setAnalyzedTextCount(feedbackTexts.size());

        AiActivityFeedbackRequest request = new AiActivityFeedbackRequest();
        request.setActivityName(activity.getActivityName());
        request.setActivityType(activity.getTypeName());
        request.setTotalEvaluations(statistics.getTotalEvaluations());
        request.setAverageRating(statistics.getAverageRating());
        request.setTextEvaluationCount(statistics.getTextEvaluationCount());
        request.setRatingDistribution(toAiDistribution(statistics.getDistribution()));
        request.setFeedbackTexts(feedbackTexts);

        AiActivityFeedbackResultVO aiResult = aiServiceClient.analyzeActivityFeedback(request);

        ActivityFeedbackAnalysisResultVO result = new ActivityFeedbackAnalysisResultVO();
        result.setActivityId(activity.getId());
        result.setActivityName(activity.getActivityName());
        result.setActivityTypeName(activity.getTypeName());
        result.setActivityStartTime(activity.getStartTime());
        result.setStatistics(statistics);
        result.setAnalysis(aiResult.getContent());
        result.setAnalyzedEvaluationCount(statistics.getTotalEvaluations());
        result.setAnalyzedAt(LocalDateTime.now());
        result.setModel(aiResult.getModel());
        result.setDurationMs(aiResult.getDurationMs());
        if (statistics.getTextEvaluationCount() == 0) {
            String extra = "本次仅有评分数据，缺少文字评价，优缺点与内容反馈无法从学生文字意见中验证。";
            String limitations = result.getAnalysis().getLimitations();
            result.getAnalysis().setLimitations(
                    limitations == null || limitations.isBlank() ? extra : limitations + "；" + extra);
        }
        execution.remember(activityId,result);
        return result;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.service.ActivityOrganizationService organizations;

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.activity.service.ScopedActivityQueries scoped;

    private void requireManagePermission(ActivityVO activity) {
        var user=com.xingong.activitymanage.common.security.SecurityUtils.getLoginUser();
        if(user!=null && com.xingong.activitymanage.common.security.DynamicAccess.custom(user.activeWorkspace)){
            scoped.require("feedback:analyze",activity.getId());
            return;
        }
        organizations.read(activity);
        if (!Boolean.TRUE.equals(activity.getManagementAllowed()))
            throw new BusinessException(403, "无权分析该活动反馈");
    }

    private ActivityFeedbackStatisticsVO buildStatistics(List<Evaluation> evaluations) {
        long[] counts = new long[6];
        long total = 0;
        long weightedSum = 0;
        long textCount = 0;
        for (Evaluation evaluation : evaluations) {
            Integer rating = evaluation.getRating();
            if (rating == null || rating < 1 || rating > 5) {
                continue;
            }
            counts[rating]++;
            total++;
            weightedSum += rating;
            if (evaluation.getContent() != null && !evaluation.getContent().isBlank()) {
                textCount++;
            }
        }

        List<EvaluationRatingDistributionVO> distribution = new ArrayList<>(5);
        for (int rating = 1; rating <= 5; rating++) {
            EvaluationRatingDistributionVO item = new EvaluationRatingDistributionVO();
            item.setRating(rating);
            item.setCount(counts[rating]);
            item.setPercentage(total == 0 ? BigDecimal.ZERO
                    : BigDecimal.valueOf(counts[rating] * 100L)
                            .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));
            distribution.add(item);
        }

        ActivityFeedbackStatisticsVO statistics = new ActivityFeedbackStatisticsVO();
        statistics.setTotalEvaluations(total);
        statistics.setAverageRating(total == 0 ? null
                : BigDecimal.valueOf(weightedSum)
                        .divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP));
        statistics.setDistribution(distribution);
        statistics.setTextEvaluationCount(textCount);
        return statistics;
    }

    private List<AiFeedbackRatingDistribution> toAiDistribution(
            List<EvaluationRatingDistributionVO> distribution) {
        if (distribution == null) {
            return Collections.emptyList();
        }
        List<AiFeedbackRatingDistribution> result = new ArrayList<>(distribution.size());
        for (EvaluationRatingDistributionVO item : distribution) {
            result.add(new AiFeedbackRatingDistribution(
                    item.getRating(), item.getCount(), item.getPercentage()));
        }
        return result;
    }

    /**
     * 尽可能移除手机号、证件号、邮箱、账号及长数字。
     * 不查询学生资料，因此从数据源上就不会发送姓名/学号/账号等字段。
     */
    static String anonymizeText(String text) {
        if (text == null) {
            return "";
        }
        String value = text.trim();
        value = EMAIL.matcher(value).replaceAll("[邮箱已脱敏]");
        value = ID_CARD.matcher(value).replaceAll("[证件号已脱敏]");
        value = PHONE.matcher(value).replaceAll("[手机号已脱敏]");
        value = ACCOUNT_WITH_LABEL.matcher(value).replaceAll("[账号已脱敏]");
        value = LONG_NUMBER.matcher(value).replaceAll("[编号已脱敏]");
        return value.trim();
    }
}
