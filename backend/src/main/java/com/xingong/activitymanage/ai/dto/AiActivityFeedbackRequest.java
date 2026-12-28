package com.xingong.activitymanage.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/**
 * Spring Boot -> AI 服务的活动反馈分析请求（已匿名化）。
 */
public class AiActivityFeedbackRequest {

    private String activityName;
    private String activityType;
    private long totalEvaluations;
    private BigDecimal averageRating;
    private long textEvaluationCount;
    private List<AiFeedbackRatingDistribution> ratingDistribution;
    private List<String> feedbackTexts;

    @JsonProperty("activity_name")
    public String getActivityName() {
        return activityName;
    }

    public void setActivityName(String activityName) {
        this.activityName = activityName;
    }

    @JsonProperty("activity_type")
    public String getActivityType() {
        return activityType;
    }

    public void setActivityType(String activityType) {
        this.activityType = activityType;
    }

    @JsonProperty("total_evaluations")
    public long getTotalEvaluations() {
        return totalEvaluations;
    }

    public void setTotalEvaluations(long totalEvaluations) {
        this.totalEvaluations = totalEvaluations;
    }

    @JsonProperty("average_rating")
    public BigDecimal getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(BigDecimal averageRating) {
        this.averageRating = averageRating;
    }

    @JsonProperty("text_evaluation_count")
    public long getTextEvaluationCount() {
        return textEvaluationCount;
    }

    public void setTextEvaluationCount(long textEvaluationCount) {
        this.textEvaluationCount = textEvaluationCount;
    }

    @JsonProperty("rating_distribution")
    public List<AiFeedbackRatingDistribution> getRatingDistribution() {
        return ratingDistribution;
    }

    public void setRatingDistribution(List<AiFeedbackRatingDistribution> ratingDistribution) {
        this.ratingDistribution = ratingDistribution;
    }

    @JsonProperty("feedback_texts")
    public List<String> getFeedbackTexts() {
        return feedbackTexts;
    }

    public void setFeedbackTexts(List<String> feedbackTexts) {
        this.feedbackTexts = feedbackTexts;
    }
}
