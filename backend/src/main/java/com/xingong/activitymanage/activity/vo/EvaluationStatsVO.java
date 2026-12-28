package com.xingong.activitymanage.activity.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 活动评价统计响应对象。
 *
 * <p>当前 evaluation 表只有单一综合评分 rating（1~5），没有分项维度，
 * 因此这里只提供综合平均分与 1~5 分分布，不构造不存在的评价维度。</p>
 */
public class EvaluationStatsVO {

    /** 已提交评价人数（只统计有效报名对应的评价） */
    private long total;
    /** 综合平均分，保留 1 位小数（四舍五入）；无评价时为 null */
    private BigDecimal averageRating;
    /** 1~5 分固定五项分布（无评价的分数项计数为 0） */
    private List<EvaluationRatingCountVO> distribution;

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public BigDecimal getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(BigDecimal averageRating) {
        this.averageRating = averageRating;
    }

    public List<EvaluationRatingCountVO> getDistribution() {
        return distribution;
    }

    public void setDistribution(List<EvaluationRatingCountVO> distribution) {
        this.distribution = distribution;
    }
}
