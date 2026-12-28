package com.xingong.activitymanage.activity.vo;

import java.math.BigDecimal;

/**
 * AI 反馈分析使用的评分档位统计。
 */
public class EvaluationRatingDistributionVO {

    private int rating;
    private long count;
    /** 占有效评价总数的百分比，保留 1 位小数 */
    private BigDecimal percentage;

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
