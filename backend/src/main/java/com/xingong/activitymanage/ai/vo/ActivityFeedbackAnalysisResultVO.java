package com.xingong.activitymanage.ai.vo;

import com.xingong.activitymanage.activity.vo.ActivityFeedbackStatisticsVO;

import java.time.LocalDateTime;

/**
 * 活动反馈分析接口响应。
 */
public class ActivityFeedbackAnalysisResultVO {

    private Long activityId;
    private String activityName;
    private String activityTypeName;
    private LocalDateTime activityStartTime;

    private ActivityFeedbackStatisticsVO statistics;
    private AiActivityFeedbackAnalysisVO analysis;

    /** 本次参与分析的有效评价数量，与 statistics.totalEvaluations 一致 */
    private long analyzedEvaluationCount;
    private LocalDateTime analyzedAt;
    private String model;
    private int durationMs;

    public Long getActivityId() {
        return activityId;
    }

    public void setActivityId(Long activityId) {
        this.activityId = activityId;
    }

    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    public String getActivityTypeName() {
        return activityTypeName;
    }

    public void setActivityTypeName(String activityTypeName) {
        this.activityTypeName = activityTypeName;
    }

    public LocalDateTime getActivityStartTime() {
        return activityStartTime;
    }

    public void setActivityStartTime(LocalDateTime activityStartTime) {
        this.activityStartTime = activityStartTime;
    }

    public ActivityFeedbackStatisticsVO getStatistics() {
        return statistics;
    }

    public void setStatistics(ActivityFeedbackStatisticsVO statistics) {
        this.statistics = statistics;
    }

    public AiActivityFeedbackAnalysisVO getAnalysis() {
        return analysis;
    }

    public void setAnalysis(AiActivityFeedbackAnalysisVO analysis) {
        this.analysis = analysis;
    }

    public long getAnalyzedEvaluationCount() {
        return analyzedEvaluationCount;
    }

    public void setAnalyzedEvaluationCount(long analyzedEvaluationCount) {
        this.analyzedEvaluationCount = analyzedEvaluationCount;
    }

    public LocalDateTime getAnalyzedAt() {
        return analyzedAt;
    }

    public void setAnalyzedAt(LocalDateTime analyzedAt) {
        this.analyzedAt = analyzedAt;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(int durationMs) {
        this.durationMs = durationMs;
    }
}
