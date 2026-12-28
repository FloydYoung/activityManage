package com.xingong.activitymanage.activity.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI 活动反馈分析的真实统计指标，由后端基于有效评价计算。
 */
public class ActivityFeedbackStatisticsVO {

    /** 有效评价人数（等于有效评价条数） */
    private long totalEvaluations;
    /** 平均评分，保留 1 位小数；无评价时为 null */
    private BigDecimal averageRating;
    /** 1~5 分固定档位分布 */
    private List<EvaluationRatingDistributionVO> distribution;
    /** 有文字内容的评价数量 */
    private long textEvaluationCount;
    /** 本次实际发送给 AI 的文字评价数量 */
    private long analyzedTextCount;

    public long getTotalEvaluations() {
        return totalEvaluations;
    }

    public void setTotalEvaluations(long totalEvaluations) {
        this.totalEvaluations = totalEvaluations;
    }

    public BigDecimal getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(BigDecimal averageRating) {
        this.averageRating = averageRating;
    }

    public List<EvaluationRatingDistributionVO> getDistribution() {
        return distribution;
    }

    public void setDistribution(List<EvaluationRatingDistributionVO> distribution) {
        this.distribution = distribution;
    }

    public long getTextEvaluationCount() {
        return textEvaluationCount;
    }

    public void setTextEvaluationCount(long textEvaluationCount) {
        this.textEvaluationCount = textEvaluationCount;
    }

    public long getAnalyzedTextCount() {
        return analyzedTextCount;
    }

    public void setAnalyzedTextCount(long analyzedTextCount) {
        this.analyzedTextCount = analyzedTextCount;
    }
}
