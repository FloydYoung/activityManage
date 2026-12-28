package com.xingong.activitymanage.ai.dto;

import java.math.BigDecimal;

/**
 * 发送给 AI 的匿名评分档位统计。
 */
public class AiFeedbackRatingDistribution {

    private int rating;
    private long count;
    private BigDecimal percentage;

    public AiFeedbackRatingDistribution() {
    }

    public AiFeedbackRatingDistribution(int rating, long count, BigDecimal percentage) {
        this.rating = rating;
        this.count = count;
        this.percentage = percentage;
    }

    public int getRating() {
        return rating;
    }

    public void setRating(int rating) {
        this.rating = rating;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }

    public BigDecimal getPercentage() {
        return percentage;
    }

    public void setPercentage(BigDecimal percentage) {
        this.percentage = percentage;
    }
}
